package com.razhalpox.iptvtablette.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class Catalog(
    val liveCategories: List<Category>,
    val channels: List<Channel>,
    val movieCategories: List<Category>,
    val movies: List<Movie>,
    val seriesCategories: List<Category>,
    val series: List<Series>,
    val m3uEpgUrl: String,
)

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

    private suspend fun cached(
        name: String, url: String, userAgent: String, force: Boolean,
        maxAge: Long = catalogMaxAgeMs,
    ): File {
        val f = File(dir, name)
        val fresh = f.exists() && f.length() > 0 && System.currentTimeMillis() - f.lastModified() < maxAge
        if (fresh && !force) return f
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

    suspend fun loadCatalog(c: PlaylistConfig, force: Boolean, progress: (String) -> Unit): Catalog =
        if (c.isXtream) loadXtream(c, force, progress) else loadM3u(c, force, progress)

    private suspend fun loadM3u(c: PlaylistConfig, force: Boolean, progress: (String) -> Unit): Catalog {
        progress("Téléchargement de la playlist…")
        val f = cached("m3u_${c.cacheId()}.m3u", c.m3uUrl, ua(c), force)
        progress("Lecture de la playlist…")
        val r = withContext(Dispatchers.Default) { M3uParser.parse(f) }
        return Catalog(r.liveCategories, r.channels, r.movieCategories, r.movies, emptyList(), emptyList(), r.epgUrl)
    }

    private suspend fun loadXtream(c: PlaylistConfig, force: Boolean, progress: (String) -> Unit): Catalog {
        val id = c.cacheId()
        val ua = ua(c)
        val base = api(c)
        val catKeys = setOf("category_id", "category_name")

        progress("Chargement des chaînes…")
        val liveCatF = cached("${id}_live_cat.json", "$base&action=get_live_categories", ua, force)
        val liveF = cached("${id}_live.json", "$base&action=get_live_streams", ua, force)
        progress("Chargement des films…")
        val vodCatF = cached("${id}_vod_cat.json", "$base&action=get_vod_categories", ua, force)
        val vodF = cached("${id}_vod.json", "$base&action=get_vod_streams", ua, force)
        progress("Chargement des séries…")
        val serCatF = cached("${id}_ser_cat.json", "$base&action=get_series_categories", ua, force)
        val serF = cached("${id}_ser.json", "$base&action=get_series", ua, force)

        // Listes inchangées depuis le dernier démarrage : on relit directement le catalogue déjà décodé
        val sources = listOf(liveCatF, liveF, vodCatF, vodF, serCatF, serF)
        val store = File(dir, "${id}_catalog.bin")
        progress("Préparation…")
        withContext(Dispatchers.IO) { CatalogStore.readIfFresh(store, sources) }?.let { return it }

        val decoded = withContext(Dispatchers.Default) {
            fun cats(f: File): List<Category> {
                val out = ArrayList<Category>()
                JsonStream.readList(f, catKeys) { m ->
                    val cid = m["category_id"] ?: return@readList
                    out.add(Category(cid, m["category_name"] ?: cid))
                }
                return out
            }

            // Les trois grandes listes sont décodées en même temps (un cœur du processeur chacune)
            val channelsJob = async { val channels = ArrayList<Channel>()
            JsonStream.readList(
                liveF,
                setOf("num", "name", "stream_id", "stream_icon", "epg_channel_id", "category_id", "tv_archive", "tv_archive_duration")
            ) { m ->
                val sid = m["stream_id"] ?: return@readList
                channels.add(
                    Channel(
                        key = "live:x:$sid", streamId = sid,
                        num = m["num"]?.toIntOrNull() ?: (channels.size + 1),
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

            channels }
            val moviesJob = async { val movies = ArrayList<Movie>()
            JsonStream.readList(
                vodF,
                setOf("name", "stream_id", "stream_icon", "rating", "category_id", "container_extension", "added", "tmdb", "tmdb_id", "year")
            ) { m ->
                val sid = m["stream_id"] ?: return@readList
                movies.add(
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

            movies }
            val seriesJob = async { val series = ArrayList<Series>()
            JsonStream.readList(serF, setOf("name", "series_id", "cover", "rating", "category_id", "plot", "tmdb", "tmdb_id", "last_modified", "releaseDate", "release_date", "year")) { m ->
                val sid = m["series_id"] ?: return@readList
                series.add(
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

            series }
            Catalog(cats(liveCatF), channelsJob.await(), cats(vodCatF), moviesJob.await(), cats(serCatF), seriesJob.await(), "")
        }
        withContext(Dispatchers.IO) { CatalogStore.write(store, decoded) }
        return decoded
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

    fun catchupUrl(c: PlaylistConfig, ch: Channel, p: Programme, serverTz: String): String {
        val zone = try {
            if (serverTz.isBlank()) ZoneId.systemDefault() else ZoneId.of(serverTz)
        } catch (e: Exception) {
            ZoneId.systemDefault()
        }
        val start = Instant.ofEpochMilli(p.start).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm"))
        val minutes = ((p.stop - p.start) / 60_000L).coerceAtLeast(1)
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

    /**
     * Guide TV des chaînes [channels] (clé = clé de la chaîne). Si les fichiers XMLTV n'ont pas changé, on relit
     * la copie compacte déjà préparée au lieu de redécoder tout le fichier.
     * Le deuxième guide complète le premier : il ne sert qu'aux chaînes qui n'y ont aucun programme.
     */
    suspend fun loadEpg(c: PlaylistConfig, m3uEpgUrl: String, force: Boolean, channels: List<Channel>, signature: Int): Map<String, List<Programme>>? {
        val first = c.epgUrl.trim().ifBlank {
            if (c.isXtream) "${c.server}/xmltv.php?username=${enc(c.user)}&password=${enc(c.pass)}" else m3uEpgUrl
        }
        val second = c.epgUrl2.trim()
        if (first.isBlank() && second.isBlank()) return null
        val files = ArrayList<File>(2)
        var failure: Exception? = null
        for ((name, url) in listOf("epg_${c.cacheId()}.xml" to first, "epg2_${c.cacheId()}.xml" to second)) {
            if (url.isBlank()) continue
            try {
                files.add(cached(name, url, ua(c), force, epgMaxAgeMs))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = failure ?: e // un des deux guides suffit
            }
        }
        if (files.isEmpty()) throw failure ?: IOException("Guide TV introuvable.")
        val bin = File(dir, "epg_${c.cacheId()}.bin")
        val sig = ((signature * 31 + epgPastDays) * 31 + files.size) * 31 + second.hashCode()
        val stamp = files.maxOf { it.lastModified() }
        if (!force) withContext(Dispatchers.IO) { EpgStore.readIfFresh(bin, stamp, sig) }?.let { return it }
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
        File(dir, "epg_${c.cacheId()}.xml").delete()
        File(dir, "epg2_${c.cacheId()}.xml").delete()
    }

    fun clearCache() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

/** optString renvoie "null" pour une valeur JSON nulle : on corrige ça. */
fun JSONObject.str(key: String): String {
    val v = opt(key)
    return if (v == null || v == JSONObject.NULL) "" else v.toString().trim()
}
