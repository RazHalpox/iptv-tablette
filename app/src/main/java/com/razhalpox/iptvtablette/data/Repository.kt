package com.razhalpox.iptvtablette.data

import android.content.Context
import android.net.Uri
import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.lang.ref.SoftReference
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** Travail de fond, pendant qu'on utilise l'appli : ces deux fils passent après tout le reste. */
val Behind: CoroutineDispatcher by lazy {
    Executors.newFixedThreadPool(2) { r ->
        Thread({
            // Juste au-dessus de la priorité « arrière-plan » d'Android, qui peut n'accorder qu'un seul cœur du processeur
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE)
            r.run()
        }, "fond")
    }.asCoroutineDispatcher()
}

class Catalog(
    val liveCategories: List<Category>,
    val channels: List<Channel>,
    val movieCategories: List<Category>,
    val movies: List<Movie>,
    val seriesCategories: List<Category>,
    val series: List<Series>,
    val m3uEpgUrl: String,
) {
    val isEmpty get() = channels.isEmpty() && movies.isEmpty() && series.isEmpty()
}

class Repository(context: Context) {
    private val dir = File(context.filesDir, "cache").apply { mkdirs() }

    var catalogMaxAgeMs = 12 * 60 * 60 * 1000L
    var epgMaxAgeMs = 12 * 60 * 60 * 1000L
    var epgPastDays = 3

    // ---------- Préparation de la configuration ----------

    fun normalize(c: PlaylistConfig): PlaylistConfig {
        // Un lien M3U « get.php?username=...&password=... » est en fait un compte Xtream :
        // on le convertit pour profiter des films, séries et du guide TV.
        if (!c.isXtream && "get.php" in c.m3uUrl) {
            try {
                val uri = Uri.parse(c.m3uUrl.trim())
                val u = uri.getQueryParameter("username")
                val p = uri.getQueryParameter("password")
                if (!u.isNullOrBlank() && !p.isNullOrBlank()) {
                    return c.copy(type = "xtream", server = cleanServer(c.m3uUrl), user = u, pass = p)
                }
            } catch (e: Exception) {
                // lien inhabituel : on le garde tel quel en M3U
            }
        }
        return if (c.isXtream) c.copy(server = cleanServer(c.server), user = c.user.trim(), pass = c.pass.trim())
        else c.copy(m3uUrl = cleanScheme(c.m3uUrl))
    }

    private val schemeRx = Regex("^(https?)\\s*[:;.]?\\s*[/\\\\]+", RegexOption.IGNORE_CASE)

    /** « http:/ », « http// », « HTTP:// », espaces au milieu… : fautes courantes au clavier d'une télécommande. */
    private fun cleanScheme(s: String): String {
        val u = s.filterNot { it.isWhitespace() }
        return schemeRx.find(u)?.let { m -> m.groupValues[1].lowercase() + "://" + u.substring(m.range.last + 1) } ?: u
    }

    private fun cleanServer(s: String): String {
        var u = cleanScheme(s)
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "http://$u"
        u = u.substringBefore("/player_api.php").substringBefore("/get.php").substringBefore("/xmltv.php")
        return u.trimEnd('/')
    }

    /** Identité envoyée au fournisseur. */
    private fun ua(c: PlaylistConfig) = c.userAgent.ifBlank { DEFAULT_USER_AGENT }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun api(c: PlaylistConfig) = "${c.server}/player_api.php?username=${enc(c.user)}&password=${enc(c.pass)}"

    // ---------- Compte ----------

    suspend fun checkAccount(c: PlaylistConfig): AccountInfo {
        val text = Net.getText(api(c), ua(c))
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IOException("Ce serveur ne répond pas comme un serveur Xtream. Vérifie l'adresse.")
        }
        val ui = root.optJSONObject("user_info") ?: throw IOException("Réponse du serveur incomplète.")
        val auth = ui.str("auth")
        if (auth == "0" || auth == "false") throw IOException("Identifiant ou mot de passe refusé.")
        val si = root.optJSONObject("server_info")
        return AccountInfo(
            status = ui.str("status"),
            expiration = (ui.str("exp_date").toLongOrNull() ?: 0L) * 1000L,
            maxConnections = ui.str("max_connections"),
            activeConnections = ui.str("active_cons"),
            serverTimezone = si?.str("timezone") ?: "",
        )
    }

    // ---------- Catalogue ----------

    /** Listes du fournisseur, telles que téléchargées. */
    private fun sources(c: PlaylistConfig): List<File> =
        if (c.isXtream) listOf("live_cat", "live", "vod_cat", "vod", "ser_cat", "ser").map { File(dir, "${c.cacheId()}_$it.json") }
        else listOf(File(dir, "m3u_${c.cacheId()}.m3u"))

    /** Les mêmes, déjà décodées. */
    private fun storeFile(c: PlaylistConfig) = File(dir, "${c.cacheId()}_catalog.bin")

    /** L'accueil de cette playlist, tel qu'il était affiché. */
    fun homeFile(c: PlaylistConfig) = File(dir, "${c.cacheId()}_accueil.bin")

    /** Date des listes enregistrées : elle change chaque fois que la playlist est mise à jour. */
    fun catalogTime(c: PlaylistConfig): Long = sources(c).maxOf { it.lastModified() }

    /** Des listes plus récentes que la copie décodée ont été téléchargées (appli fermée au mauvais moment). */
    fun outdated(c: PlaylistConfig): Boolean = storeFile(c).lastModified() < catalogTime(c)

    /** Présent pendant une mise à jour en arrière-plan. */
    private fun updateMark(c: PlaylistConfig) = File(dir, "${c.cacheId()}_maj")

    fun markUpdate(c: PlaylistConfig, running: Boolean) {
        try {
            if (running) updateMark(c).createNewFile() else updateMark(c).delete()
        } catch (_: IOException) {
        }
    }

    /**
     * La nouvelle version peut-elle se préparer pendant que l'ancienne est à l'écran ? Elles sont alors toutes les deux en
     * mémoire : avec une playlist géante, un petit boîtier n'y arriverait pas et l'appli se fermerait.
     * Mesuré : jusqu'à 4,7 fois la taille des fichiers enregistrés ; et il faut garder de quoi lire une vidéo pendant ce temps.
     * [crashed] : l'appli vient de se fermer toute seule ; si c'était pendant une mise à jour, on ne prend pas le risque.
     */
    fun roomForBoth(c: PlaylistConfig, crashed: Boolean): Boolean =
        !(crashed && updateMark(c).exists()) &&
            (storeFile(c).length() + epgFile(c).length()) * 5 + 150_000_000L < Runtime.getRuntime().maxMemory()

    /** [outdated] : des listes plus récentes ont été téléchargées, il reste à les décoder (appli fermée au mauvais moment). */
    class Stored(val catalog: Catalog, val outdated: Boolean)

    /**
     * La playlist enregistrée, même ancienne : elle s'affiche tout de suite, la mise à jour se fait derrière.
     * Null si elle n'a jamais été chargée en entier.
     */
    suspend fun storedCatalog(c: PlaylistConfig): Stored? {
        val store = storeFile(c)
        readStore(store)?.let { return Stored(it, outdated(c)) }
        if (sources(c).any { it.length() == 0L }) return null
        return Stored(withContext(Dispatchers.Default) { decode(c) }, false)
    }

    private suspend fun readStore(store: File): Catalog? {
        val time = store.lastModified()
        lastRead?.get()?.let { if (it.file == store && it.time == time) return it.catalog }
        return CatalogStore.read(store)?.also { lastRead = SoftReference(LastRead(store, time, it)) }
    }

    private fun fresh(f: File, maxAge: Long) = f.length() > 0 && System.currentTimeMillis() - f.lastModified() < maxAge

    private suspend fun cached(
        name: String, url: String, userAgent: String, force: Boolean,
        maxAge: Long = catalogMaxAgeMs,
    ): File {
        val f = File(dir, name)
        if (!force && fresh(f, maxAge)) return f
        try {
            Net.download(url, userAgent, f)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // chargement annulé : on n'utilise pas l'ancienne liste à sa place
        } catch (e: Exception) {
            // Pas de réseau : on garde l'ancienne liste si on en a une
            if (!f.exists() || f.length() == 0L) throw e
        }
        return f
    }

    /**
     * [shown] : la playlist qu'on utilise pendant ce temps. Le travail se fait alors avec le seul temps que l'affichage laisse
     * libre, et les listes qui n'ont pas changé sont gardées telles quelles : tout ce qui en découle reste valable.
     */
    suspend fun loadCatalog(c: PlaylistConfig, force: Boolean, shown: Catalog? = null, progress: (String) -> Unit): Catalog {
        val ua = ua(c)
        val files = sources(c).map { it.name }
        if (c.isXtream) {
            val base = api(c)
            progress("Chargement des chaînes…")
            cached(files[0], "$base&action=get_live_categories", ua, force)
            cached(files[1], "$base&action=get_live_streams", ua, force)
            progress("Chargement des films…")
            cached(files[2], "$base&action=get_vod_categories", ua, force)
            cached(files[3], "$base&action=get_vod_streams", ua, force)
            progress("Chargement des séries…")
            cached(files[4], "$base&action=get_series_categories", ua, force)
            cached(files[5], "$base&action=get_series", ua, force)
        } else {
            progress("Téléchargement de la playlist…")
            cached(files[0], c.m3uUrl, ua, force)
        }
        progress("Préparation…")
        return withContext(if (shown != null) Behind else Dispatchers.Default) {
            // Listes inchangées depuis la dernière fois : on relit directement le catalogue déjà décodé
            val new = (if (outdated(c)) null else readStore(storeFile(c))) ?: decode(c)
            if (shown == null || new === shown) new else Catalog(
                new.liveCategories, if (new.channels == shown.channels) shown.channels else new.channels,
                new.movieCategories, if (new.movies == shown.movies) shown.movies else new.movies,
                new.seriesCategories, if (new.series == shown.series) shown.series else new.series, new.m3uEpgUrl,
            ).also { remember(c, it) }
        }
    }

    /** Décode les listes téléchargées et en garde une copie compacte pour les prochains lancements. */
    private suspend fun decode(c: PlaylistConfig): Catalog {
        val decoded = if (c.isXtream) decodeXtream(sources(c)) else decodeM3u(sources(c).first())
        Chrono.mark("listes du fournisseur décodées")
        val store = storeFile(c)
        // Abonnement expiré, serveur en panne… : une réponse vide n'efface pas la playlist enregistrée
        if (decoded.isEmpty && readStore(store)?.isEmpty == false) throw IOException("Le fournisseur a envoyé une playlist vide.")
        CatalogStore.write(store, decoded)
        remember(c, decoded)
        return decoded
    }

    /** C'est ce que contient la copie enregistrée : inutile de la relire. */
    private fun remember(c: PlaylistConfig, catalog: Catalog) {
        val store = storeFile(c)
        lastRead = SoftReference(LastRead(store, store.lastModified(), catalog))
    }

    private fun decodeM3u(f: File): Catalog {
        val r = M3uParser.parse(f)
        return Catalog(r.liveCategories, r.channels, r.movieCategories, r.movies, emptyList(), emptyList(), r.epgUrl)
    }

    private suspend fun decodeXtream(files: List<File>): Catalog = coroutineScope {
        val catKeys = setOf("category_id", "category_name")
        fun cats(f: File): List<Category> {
            val out = ArrayList<Category>()
            JsonStream.readList(f, catKeys) { m ->
                val cid = m["category_id"] ?: return@readList
                out.add(Category(cid, m["category_name"] ?: cid))
            }
            return out
        }

        // Les trois grandes listes sont décodées en même temps (un cœur du processeur chacune)
        val channels = async {
            val out = ArrayList<Channel>()
            JsonStream.readList(
                files[1],
                setOf("num", "name", "stream_id", "stream_icon", "epg_channel_id", "category_id", "tv_archive", "tv_archive_duration")
            ) { m ->
                val sid = m["stream_id"] ?: return@readList
                out.add(
                    Channel(
                        key = "live:x:$sid", streamId = sid,
                        num = m["num"]?.toIntOrNull() ?: (out.size + 1),
                        name = m["name"]?.trim() ?: "Chaîne $sid",
                        logo = m["stream_icon"]?.ifBlank { null },
                        categoryId = m["category_id"] ?: "",
                        epgId = (m["epg_channel_id"] ?: "").trim(),
                        url = "",
                        hasArchive = m["tv_archive"] == "1",
                        archiveDays = m["tv_archive_duration"]?.toIntOrNull() ?: 0,
                    )
                )
            }
            out
        }
        val movies = async {
            val out = ArrayList<Movie>()
            JsonStream.readList(
                files[3],
                setOf("name", "stream_id", "stream_icon", "rating", "category_id", "container_extension", "added", "tmdb", "tmdb_id", "year")
            ) { m ->
                val sid = m["stream_id"] ?: return@readList
                out.add(
                    Movie(
                        key = "movie:x:$sid", streamId = sid, name = m["name"]?.trim() ?: "Film $sid",
                        poster = m["stream_icon"]?.ifBlank { null }, categoryId = m["category_id"] ?: "",
                        rating = m["rating"] ?: "", ext = m["container_extension"] ?: "mp4", url = "",
                        added = m["added"]?.toLongOrNull() ?: 0L,
                        tmdbId = (m["tmdb"] ?: m["tmdb_id"])?.trim()?.toIntOrNull() ?: 0,
                        year = yearNum(m["year"]) ?: yearNum(m["name"]) ?: 0,
                    )
                )
            }
            out
        }
        val series = async {
            val out = ArrayList<Series>()
            JsonStream.readList(
                files[5],
                setOf("name", "series_id", "cover", "rating", "category_id", "plot", "tmdb", "tmdb_id", "last_modified", "releaseDate", "release_date", "year")
            ) { m ->
                val sid = m["series_id"] ?: return@readList
                out.add(
                    Series(
                        key = "series:x:$sid", seriesId = sid, name = m["name"]?.trim() ?: "Série $sid",
                        cover = m["cover"]?.ifBlank { null }, categoryId = m["category_id"] ?: "",
                        rating = m["rating"] ?: "", plot = m["plot"] ?: "",
                        tmdbId = (m["tmdb"] ?: m["tmdb_id"])?.trim()?.toIntOrNull() ?: 0,
                        added = m["last_modified"]?.trim()?.toLongOrNull() ?: 0L,
                        year = yearNum(m["releaseDate"]) ?: yearNum(m["release_date"]) ?: yearNum(m["year"]) ?: yearNum(m["name"]) ?: 0,
                    )
                )
            }
            out
        }
        Catalog(cats(files[0]), channels.await(), cats(files[2]), movies.await(), cats(files[4]), series.await(), "")
    }

    private val yearRx = Regex("""(?<!\d)(19[2-9]\d|20[0-4]\d)(?!\d)""")
    /** Année trouvée dans un champ (« 2024-05-01 », « 2024 », « Titre (2024) »), null sinon. */
    private fun yearNum(s: String?): Int? = s?.let { yearRx.find(it)?.value?.toIntOrNull() }

    // ---------- Adresses de lecture ----------

    /** Identifiant ou mot de passe placé dans une adresse : seuls les caractères qui la couperaient en deux sont codés. */
    private fun part(s: String): String = buildString {
        for (ch in s) when (ch) {
            '%' -> append("%25")
            '#' -> append("%23")
            '?' -> append("%3F")
            '/' -> append("%2F")
            ' ' -> append("%20")
            else -> append(ch)
        }
    }

    private fun account(c: PlaylistConfig) = "${part(c.user)}/${part(c.pass)}"

    fun liveUrl(c: PlaylistConfig, ch: Channel, format: String): String =
        ch.url.ifEmpty { "${c.server}/live/${account(c)}/${ch.streamId}.$format" }

    /** Chaîne Xtream dont on ne connaît que le numéro (enregistrements). */
    fun liveUrl(c: PlaylistConfig, streamId: String, format: String): String = "${c.server}/live/${account(c)}/$streamId.$format"

    fun movieUrl(c: PlaylistConfig, m: Movie): String =
        m.url.ifEmpty { "${c.server}/movie/${account(c)}/${m.streamId}.${m.ext.ifBlank { "mp4" }}" }

    fun episodeUrl(c: PlaylistConfig, e: Episode): String =
        "${c.server}/series/${account(c)}/${e.id}.${e.ext.ifBlank { "mp4" }}"

    /**
     * Adresse d'un film ou d'un épisode déjà commencé, refaite avec les identifiants actuels : celle enregistrée au
     * moment du visionnage ne marchait plus après un changement de mot de passe ou d'adresse de serveur.
     */
    fun currentVodUrl(c: PlaylistConfig, saved: String): String {
        if (!c.isXtream) return saved
        val kind = when {
            "/movie/" in saved -> "movie"
            "/series/" in saved -> "series"
            else -> return saved
        }
        return "${c.server}/$kind/${account(c)}/${saved.substringAfterLast('/')}"
    }

    /** Replay de [ch], de [from] à [to]. Le serveur attend l'heure de départ dans son fuseau, à la minute, et une durée en minutes. */
    fun catchupUrl(c: PlaylistConfig, ch: Channel, from: Long, to: Long, serverTz: String): String {
        val zone = try {
            if (serverTz.isBlank()) ZoneId.systemDefault() else ZoneId.of(serverTz)
        } catch (e: Exception) {
            ZoneId.systemDefault()
        }
        val start = Instant.ofEpochMilli(from).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm"))
        val minutes = ((to - from + 59_999L) / 60_000L).coerceAtLeast(1)
        return "${c.server}/timeshift/${account(c)}/$minutes/$start/${ch.streamId}.ts"
    }

    // ---------- Fiches détaillées ----------

    suspend fun movieInfo(c: PlaylistConfig, m: Movie): MovieInfo {
        if (!c.isXtream) return MovieInfo(poster = m.poster)
        val root = JSONObject(Net.getText("${api(c)}&action=get_vod_info&vod_id=${m.streamId}", ua(c)))
        val i = root.optJSONObject("info") ?: return MovieInfo(poster = m.poster)
        return MovieInfo(
            plot = i.str("plot").ifBlank { i.str("description") },
            genre = i.str("genre"),
            director = i.str("director"),
            cast = i.str("cast").ifBlank { i.str("actors") },
            releaseDate = i.str("releasedate").ifBlank { i.str("release_date") },
            duration = usefulDuration(i.str("duration")),
            rating = i.str("rating"),
            poster = i.str("movie_image").ifBlank { i.str("cover_big") }.ifBlank { m.poster ?: "" }.ifBlank { null },
            backdrop = firstImage(i.opt("backdrop_path")),
        )
    }

    /** Durée lisible : « 01:52:00 » → « 1 h 52 », « 00:23:40 » → « 24 min » ; vide si le fournisseur envoie zéro. */
    private fun usefulDuration(s: String): String {
        val p = s.trim().split(':').map { it.trim().toIntOrNull() ?: return s.trim() }
        val sec = when (p.size) {
            3 -> p[0] * 3600 + p[1] * 60 + p[2]
            2 -> p[0] * 60 + p[1]
            else -> return if (p.firstOrNull() == 0) "" else s.trim()
        }
        if (sec <= 0) return ""
        val min = ((sec + 30) / 60).coerceAtLeast(1)
        return if (min >= 60) "${min / 60} h ${(min % 60).toString().padStart(2, '0')}" else "$min min"
    }

    suspend fun seriesInfo(c: PlaylistConfig, s: Series): SeriesInfo {
        val root = JSONObject(Net.getText("${api(c)}&action=get_series_info&series_id=${s.seriesId}", ua(c)))
        val i = root.optJSONObject("info") ?: JSONObject()
        val seasons = sortedMapOf<Int, MutableList<Episode>>()

        fun addEpisodes(arr: JSONArray, seasonHint: Int) {
            for (k in 0 until arr.length()) {
                val e = arr.optJSONObject(k) ?: continue
                val info = e.optJSONObject("info")
                val season = e.str("season").toIntOrNull() ?: seasonHint
                val ep = Episode(
                    id = e.str("id"),
                    season = season,
                    number = e.str("episode_num").toIntOrNull() ?: (k + 1),
                    title = e.str("title"),
                    ext = e.str("container_extension"),
                    plot = info?.str("plot") ?: "",
                    image = info?.str("movie_image")?.ifBlank { null },
                    duration = usefulDuration(info?.str("duration") ?: ""),
                )
                if (ep.id.isNotBlank()) seasons.getOrPut(season) { mutableListOf() }.add(ep)
            }
        }

        when (val eps = root.opt("episodes")) {
            is JSONObject -> eps.keys().forEach { key ->
                eps.optJSONArray(key)?.let { addEpisodes(it, key.toIntOrNull() ?: 1) }
            }
            is JSONArray -> for (k in 0 until eps.length()) {
                eps.optJSONArray(k)?.let { addEpisodes(it, k + 1) }
            }
        }
        // Dans l'ordre, et sans doublon (certains fournisseurs envoient deux fois le même épisode)
        seasons.keys.toList().forEach { k -> seasons[k] = seasons.getValue(k).distinctBy { it.id }.sortedBy { it.number }.toMutableList() }

        return SeriesInfo(
            plot = i.str("plot").ifBlank { s.plot },
            genre = i.str("genre"),
            cast = i.str("cast"),
            releaseDate = i.str("releaseDate").ifBlank { i.str("releasedate") },
            rating = i.str("rating").ifBlank { s.rating },
            cover = i.str("cover").ifBlank { s.cover ?: "" }.ifBlank { null },
            backdrop = firstImage(i.opt("backdrop_path")),
            seasons = seasons,
        )
    }

    /**
     * Programmes passés et à venir d'une chaîne, fournis par le serveur Xtream pour le replay
     * (couvre toute la durée d'archive, souvent 7 jours, contrairement au guide XMLTV).
     */
    suspend fun channelArchive(c: PlaylistConfig, ch: Channel): List<Programme> {
        if (!c.isXtream) return emptyList()
        val text = Net.getText("${api(c)}&action=get_simple_data_table&stream_id=${ch.streamId}", ua(c))
        val root = try { JSONObject(text) } catch (e: Exception) { return emptyList() }
        val arr = root.optJSONArray("epg_listings") ?: return emptyList()
        val out = ArrayList<Programme>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val start = o.str("start_timestamp").toLongOrNull()?.times(1000) ?: continue
            val stop = o.str("stop_timestamp").toLongOrNull()?.times(1000) ?: continue
            if (stop <= start) continue
            out.add(Programme(start, stop, b64(o.str("title")), b64(o.str("description"))))
        }
        return out.sortedBy { it.start }.distinctBy { it.start }
    }

    /** Les titres Xtream sont souvent encodés en base64 (mais pas toujours). */
    private fun b64(s: String): String {
        if (s.isEmpty()) return s
        return try {
            val d = String(android.util.Base64.decode(s, android.util.Base64.DEFAULT), Charsets.UTF_8)
            if (d.isNotBlank() && d.none { it == '\uFFFD' || (it.isISOControl() && it != '\n' && it != '\r' && it != '\t') }) d.trim() else s
        } catch (e: Exception) {
            s
        }
    }

    private fun firstImage(v: Any?): String? = when (v) {
        is JSONArray -> if (v.length() > 0) v.optString(0).ifBlank { null } else null
        is String -> v.ifBlank { null }
        else -> null
    }

    // ---------- Guide TV ----------

    private fun epgFile(c: PlaylistConfig) = File(dir, "epg_${c.cacheId()}.bin")

    /** Le guide de la dernière fois, même ancien (il va jusqu'à 3 jours plus loin). */
    suspend fun lastEpg(c: PlaylistConfig): Map<String, List<Programme>>? = withContext(Dispatchers.IO) { EpgStore.read(epgFile(c)) }

    /**
     * Guide TV des chaînes [channels] (clé = clé de la chaîne). Si les fichiers XMLTV n'ont pas changé, on relit
     * la copie compacte déjà préparée au lieu de redécoder tout le fichier.
     * Le deuxième guide complète le premier : il ne sert qu'aux chaînes qui n'y ont aucun programme.
     * [slow] : appelé si le guide demande un téléchargement ou une longue préparation.
     */
    suspend fun loadEpg(
        c: PlaylistConfig, m3uEpgUrl: String, force: Boolean, channels: List<Channel>, signature: Int,
        slow: suspend () -> Unit = {},
    ): Map<String, List<Programme>>? {
        val first = c.epgUrl.trim().ifBlank {
            if (c.isXtream) "${c.server}/xmltv.php?username=${enc(c.user)}&password=${enc(c.pass)}" else m3uEpgUrl
        }
        val second = c.epgUrl2.trim()
        if (first.isBlank() && second.isBlank()) return null
        val bin = epgFile(c)
        val files = ArrayList<File>(2)
        var failure: Exception? = null
        for ((name, url) in listOf("epg_${c.cacheId()}.xml" to first, "epg2_${c.cacheId()}.xml" to second)) {
            if (url.isBlank()) continue
            if (force || !fresh(File(dir, name), epgMaxAgeMs)) slow()
            try {
                files.add(cached(name, url, ua(c), force, epgMaxAgeMs))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = failure ?: e // un des deux guides suffit
            }
        }
        if (files.isEmpty()) throw failure ?: IOException("Guide TV introuvable.")
        val sig = ((signature * 31 + epgPastDays) * 31 + files.size) * 31 + second.hashCode()
        val stamp = files.maxOf { it.lastModified() }
        if (!force) withContext(Dispatchers.IO) { EpgStore.readIfFresh(bin, stamp, sig) }?.let { return it }
        slow()
        val now = System.currentTimeMillis()
        val day = 24 * 3600 * 1000L
        return withContext(Dispatchers.Default) {
            val map = HashMap<String, List<Programme>>()
            for (f in files) {
                val missing = if (map.isEmpty()) channels else channels.filter { it.key !in map }
                if (missing.isNotEmpty()) addGuide(f, missing, now - epgPastDays * day, now + 3 * day, map)
            }
            EpgStore.write(bin, stamp, sig, map)
            map
        }
    }

    /** Ajoute à [map] les programmes des chaînes [channels] trouvés dans ce guide : par identifiant, par nom, sinon par nom réduit. */
    private fun addGuide(f: File, channels: List<Channel>, from: Long, to: Long, map: HashMap<String, List<Programme>>) {
        val ids = channels.mapNotNullTo(HashSet()) { it.epgId.lowercase().ifEmpty { null } }
        val names = channels.mapTo(HashSet()) { it.rawName.lowercase() }
        val keys = channels.associate { it.key to ChannelNames.guideKeys(it.rawName) }
        val wanted = keys.values.flatMapTo(HashSet()) { it }
        var r = EpgParser.parse(f, from, to, ids, names, wanted)
        // Guide où les chaînes sont décrites après leurs programmes (rare) : on relit sans filtre
        if (r.programmes.isEmpty() && channels.isNotEmpty()) r = EpgParser.parse(f, from, to, wantedKeys = wanted)
        for (ch in channels) {
            val id = ch.epgId.lowercase()
            val list = (if (id.isNotEmpty()) r.programmes[id] else null)
                ?: r.nameToId[ch.rawName.lowercase()]?.let { r.programmes[it] }
                ?: keys[ch.key]?.firstNotNullOfOrNull { k -> r.keyToId[k]?.let { r.programmes[it] } }
            if (list != null) map[ch.key] = list
        }
    }

    /** Date de la dernière mise à jour de la playlist (0 si elle n'a jamais été téléchargée). */
    fun catalogFileTime(c: PlaylistConfig): Long =
        File(dir, if (c.isXtream) "${c.cacheId()}_live.json" else "m3u_${c.cacheId()}.m3u").let { if (it.exists()) it.lastModified() else 0L }

    /** Date du fichier de guide TV en cache (0 si aucun). */
    fun epgFileTime(c: PlaylistConfig): Long = File(dir, "epg_${c.cacheId()}.xml").let { if (it.exists()) it.lastModified() else 0L }

    fun clearEpg(c: PlaylistConfig) {
        epgFile(c).delete()
        File(dir, "epg_${c.cacheId()}.xml").delete()
        File(dir, "epg2_${c.cacheId()}.xml").delete()
    }

    fun clearCache() {
        dir.listFiles()?.forEach { it.delete() }
        lastRead = null
    }

    private class LastRead(val file: File, val time: Long, val catalog: Catalog)

    private companion object {
        /** Dernière playlist lue : l'appli quittée puis rouverte la retrouve sans relire le fichier, si Android a gardé sa mémoire. */
        @Volatile var lastRead: SoftReference<LastRead>? = null
    }
}

/** optString renvoie "null" pour une valeur JSON nulle : on corrige ça. */
fun JSONObject.str(key: String): String {
    val v = opt(key)
    return if (v == null || v == JSONObject.NULL) "" else v.toString().trim()
}
