package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer

/** [directs] : cinéaste plutôt qu'acteur, trouvé en cherchant son nom ; ses films sont alors aussi ceux qu'il a réalisés. */
data class CastMember(val name: String, val character: String, val photo: String?, val id: Int = 0, val directs: Boolean = false)

/** Une personne trouvée par son nom. [popularity] : autour de 1 pour un second rôle, 10 et plus pour une star. */
class FoundPerson(val member: CastMember, val popularity: Double)

data class TmdbDetails(
    val overview: String,
    val backdrop: String?,
    val tagline: String,
    val genres: List<String>,
    val rating: Double,
    val cast: List<CastMember>,
    val trailerKey: String?,
)

/** Un film ou une série en tendance cette semaine sur TMDB. */
data class TrendItem(
    val tmdbId: Int,
    val isTv: Boolean,
    val title: String,
    val originalTitle: String,
    val year: String,
    val overview: String,
    val backdrop: String?,
    val poster: String?,
    val rating: Double,
)

/** Copie locale des tendances téléchargées (pour les avoir dès le lancement suivant). */
object TrendCache {
    private fun itemJson(t: TrendItem) = org.json.JSONObject()
        .put("id", t.tmdbId).put("tv", t.isTv).put("t", t.title).put("o", t.originalTitle)
        .put("y", t.year).put("d", t.overview).put("b", t.backdrop ?: "").put("p", t.poster ?: "").put("r", t.rating)

    private fun itemOf(j: org.json.JSONObject) = TrendItem(
        j.optInt("id"), j.optBoolean("tv"), j.optString("t"), j.optString("o"), j.optString("y"), j.optString("d"),
        j.optString("b").ifBlank { null }, j.optString("p").ifBlank { null }, j.optDouble("r", 0.0),
    )

    /** Plusieurs listes nommées (rangées de l'accueil). */
    fun saveLists(file: java.io.File, lists: Map<String, List<TrendItem>>, time: Long) {
        try {
            val o = org.json.JSONObject().put("time", time)
            val l = org.json.JSONObject()
            lists.forEach { (k, v) -> l.put(k, org.json.JSONArray().apply { v.forEach { put(itemJson(it)) } }) }
            file.writeText(o.put("lists", l).toString())
        } catch (_: Exception) {
        }
    }

    fun loadLists(file: java.io.File): Pair<Map<String, List<TrendItem>>, Long>? = try {
        if (!file.exists()) null else {
            val o = org.json.JSONObject(file.readText())
            val l = o.getJSONObject("lists")
            val map = HashMap<String, List<TrendItem>>()
            for (k in l.keys()) {
                val a = l.getJSONArray(k)
                map[k] = (0 until a.length()).map { itemOf(a.getJSONObject(it)) }
            }
            map to o.optLong("time")
        }
    } catch (_: Exception) {
        null
    }

    fun save(file: java.io.File, movies: List<TrendItem>, series: List<TrendItem>, time: Long) {
        try {
            fun arr(l: List<TrendItem>) = org.json.JSONArray().apply {
                l.forEach { t ->
                    put(
                        org.json.JSONObject()
                            .put("id", t.tmdbId).put("tv", t.isTv).put("t", t.title).put("o", t.originalTitle)
                            .put("y", t.year).put("d", t.overview).put("b", t.backdrop ?: "").put("p", t.poster ?: "").put("r", t.rating)
                    )
                }
            }
            file.writeText(org.json.JSONObject().put("time", time).put("m", arr(movies)).put("s", arr(series)).toString())
        } catch (_: Exception) {
        }
    }

    fun load(file: java.io.File): Triple<List<TrendItem>, List<TrendItem>, Long>? = try {
        if (!file.exists()) null else {
            val o = org.json.JSONObject(file.readText())
            fun list(a: org.json.JSONArray) = (0 until a.length()).map { i ->
                val j = a.getJSONObject(i)
                TrendItem(
                    j.optInt("id"), j.optBoolean("tv"), j.optString("t"), j.optString("o"), j.optString("y"), j.optString("d"),
                    j.optString("b").ifBlank { null }, j.optString("p").ifBlank { null }, j.optDouble("r", 0.0),
                )
            }
            Triple(list(o.getJSONArray("m")), list(o.getJSONArray("s")), o.optLong("time"))
        }
    } catch (_: Exception) {
        null
    }
}

/** Tendances mondiales de la semaine (The Movie Database), en français. */
object Tmdb {
    private const val IMG = "https://image.tmdb.org/t/p/"

    private fun request(url: String, key: String): Request {
        val k = key.trim()
        // Clé « v3 » courte (paramètre api_key) ou jeton « v4 » long (en-tête Authorization)
        return if (k.length > 40) {
            Request.Builder().url(url).header("Authorization", "Bearer $k").header("Accept", "application/json").build()
        } else {
            val sep = if ('?' in url) '&' else '?'
            Request.Builder().url("$url${sep}api_key=$k").header("Accept", "application/json").build()
        }
    }

    private const val API = "https://api.themoviedb.org/3/"

    private fun get(url: String, key: String): JSONObject =
        Net.client.newCall(request(url, key)).execute().use { resp ->
            if (resp.code == 401) throw IOException("Clé TMDB refusée.")
            if (!resp.isSuccessful) throw IOException("TMDB a répondu ${resp.code}.")
            JSONObject(resp.body?.string() ?: "{}")
        }

    private fun parse(o: JSONObject, tv: Boolean): TrendItem {
        val date = o.optString(if (tv) "first_air_date" else "release_date")
        return TrendItem(
            tmdbId = o.optInt("id"),
            isTv = tv,
            title = o.optString(if (tv) "name" else "title"),
            originalTitle = o.optString(if (tv) "original_name" else "original_title"),
            year = date.take(4),
            overview = o.optString("overview"),
            backdrop = o.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { IMG + "w1280" + it },
            poster = o.optString("poster_path").takeIf { it.startsWith("/") }?.let { IMG + "w342" + it },
            rating = o.optDouble("vote_average", 0.0),
        )
    }

    /** Une liste TMDB (tendances, populaires, mieux notés, découverte par genre, recommandations…), en français. */
    suspend fun list(key: String, path: String, tv: Boolean, pages: Int = 3, extra: String = ""): List<TrendItem> = coroutineScope {
        // Toutes les pages en même temps (au lieu de l'une après l'autre)
        val res = (1..pages).map { page ->
            async(Dispatchers.IO) {
                try {
                    get("$API$path?language=fr-FR&page=$page$extra", key).optJSONArray("results")
                } catch (e: Exception) {
                    if (page == 1) throw e else null
                }
            }
        }.map { it.await() }
        val out = ArrayList<TrendItem>()
        for (arr in res) {
            if (arr == null) break
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(parse(it, tv)) }
            if (arr.length() < 20) break
        }
        out.distinctBy { it.tmdbId }
    }

    suspend fun trending(key: String, tv: Boolean, pages: Int = 3): List<TrendItem> =
        list(key, "trending/${if (tv) "tv" else "movie"}/week", tv, pages)

    /** Identifiant TMDB d'un titre du catalogue (recherche par titre, et par année si on la connaît). */
    suspend fun search(key: String, title: String, year: String?, tv: Boolean): Int? = withContext(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(title, "UTF-8")
        val y = year?.let { if (tv) "&first_air_date_year=$it" else "&year=$it" } ?: ""
        get("${API}search/${if (tv) "tv" else "movie"}?language=fr-FR&query=$q$y", key)
            .optJSONArray("results")?.optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }
    }

    /** Acteurs et cinéastes dont le nom répond à cette recherche. */
    suspend fun searchPeople(key: String, name: String): List<FoundPerson> = withContext(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(name, "UTF-8")
        val arr = get("${API}search/person?language=fr-FR&include_adult=false&query=$q", key).optJSONArray("results") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull { o ->
            val job = o.optString("known_for_department")
            if (job != "Acting" && job != "Directing" || o.optInt("id") <= 0) return@mapNotNull null
            val photo = o.optString("profile_path").takeIf { it.startsWith("/") }?.let { IMG + "w185" + it }
            FoundPerson(CastMember(o.optString("name"), "", photo, o.optInt("id"), directs = job == "Directing"), o.optDouble("popularity", 0.0))
        }
    }

    /** Filmographie d'un acteur (films et séries), triée du plus connu au moins connu. [directs] : avec les films qu'il a réalisés. */
    suspend fun personCredits(key: String, personId: Int, directs: Boolean = false): List<TrendItem> = withContext(Dispatchers.IO) {
        val all = get("${API}person/$personId/combined_credits?language=fr-FR", key)
        val arr = all.optJSONArray("cast") ?: org.json.JSONArray()
        val crew = all.optJSONArray("crew").takeIf { directs } ?: org.json.JSONArray()
        val directed = (0 until crew.length()).mapNotNull { crew.optJSONObject(it) }
            .filter { it.optString("job") == "Director" && it.optString("media_type") == "movie" }
        // Genres qui ne sont pas des rôles : talk-show, journal, téléréalité, documentaire
        val notRoles = setOf(10767, 10763, 10764, 99)
        val selfRx = Regex("""\b(self|himself|herself|themselves|lui-m[eê]me|elle-m[eê]me|host|presenter|guest)\b""", RegexOption.IGNORE_CASE)
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filter { it.optString("media_type") in setOf("movie", "tv") }
            // Il ou elle y joue vraiment un personnage (pas « lui-même » dans une émission ou un making-of)
            .filterNot { selfRx.containsMatchIn(it.optString("character")) }
            .filterNot { o -> o.optJSONArray("genre_ids")?.let { g -> (0 until g.length()).any { g.optInt(it) in notRoles } } == true }
            // Séries : au moins 3 épisodes (on écarte les apparitions d'un ou deux épisodes)
            .filterNot { it.optString("media_type") == "tv" && it.optInt("episode_count", 0) in 0..2 }
            .plus(directed)
            .sortedByDescending { it.optDouble("popularity", 0.0) }
            .map { parse(it, it.optString("media_type") == "tv") }
            .distinctBy { (if (it.isTv) "tv" else "m") + it.tmdbId }
    }

    /** Identifiant IMDb d'une série (« tt0903747 »), ou null. */
    suspend fun imdbId(key: String, tvId: Int): String? = withContext(Dispatchers.IO) {
        get("${API}tv/$tvId/external_ids", key).optString("imdb_id").takeIf { it.startsWith("tt") }
    }

    /** Fiche détaillée : résumé, image, casting, bande-annonce. */
    suspend fun details(key: String, id: Int, tv: Boolean): TmdbDetails = withContext(Dispatchers.IO) {
        val o = get(
            "$API${if (tv) "tv" else "movie"}/$id?language=fr-FR&append_to_response=credits,videos&include_video_language=fr,en,null",
            key,
        )
        val cast = ArrayList<CastMember>()
        o.optJSONObject("credits")?.optJSONArray("cast")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 15)) {
                val c = arr.optJSONObject(i) ?: continue
                cast.add(
                    CastMember(
                        c.optString("name"), c.optString("character"),
                        c.optString("profile_path").takeIf { it.startsWith("/") }?.let { IMG + "w185" + it },
                        c.optInt("id"),
                    )
                )
            }
        }
        // Bande-annonce YouTube : française de préférence, sinon anglaise
        var trailer: String? = null
        o.optJSONObject("videos")?.optJSONArray("results")?.let { arr ->
            val vids = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                .filter { it.optString("site") == "YouTube" && it.optString("type") in setOf("Trailer", "Teaser") }
            trailer = (vids.firstOrNull { it.optString("iso_639_1") == "fr" && it.optString("type") == "Trailer" }
                ?: vids.firstOrNull { it.optString("type") == "Trailer" } ?: vids.firstOrNull())?.optString("key")
        }
        val genres = o.optJSONArray("genres")?.let { g -> (0 until g.length()).mapNotNull { g.optJSONObject(it)?.optString("name") } }.orEmpty()
        TmdbDetails(
            overview = o.optString("overview"),
            backdrop = o.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { IMG + "w1280" + it },
            tagline = o.optString("tagline"),
            genres = genres,
            rating = o.optDouble("vote_average", 0.0),
            cast = cast,
            trailerKey = trailer,
        )
    }

    // ---------- Rapprochement avec le catalogue du fournisseur ----------

    private val prefix = Regex("^\\s*(?:[|\\[(]\\s*[A-Za-z]{2,4}\\s*[|\\])]|[A-Z]{2,4}\\s+-\\s|[A-Z]{2,4}\\s*\\|)\\s*")
    private val yearRx = Regex("(?:\\(|\\[|\\s)((?:19|20)\\d{2})(?:\\)|\\]|\\s|$)")

    private val tags = (
        "4k uhd fhd hd sd hdr multi vostfr vost vff vfq vf vo 1080p 720p 2160p x264 x265 hevc h264 h265 dolby atmos remux bluray webdl webrip imax"
        ).split(' ').toSet()

    /** Lettres accentuées courantes (U+0080 à U+024F) sans leur accent ; null : ce n'est pas une lettre latine. */
    private val latin: Array<String?> = Array(0x250 - 0x80) { plain((it + 0x80).toChar()) }

    private fun plain(c: Char): String? {
        val t = Normalizer.normalize(c.toString().lowercase(), Normalizer.Form.NFD).filter { it.category != CharCategory.NON_SPACING_MARK }.replace("œ", "oe")
        return if (t.isEmpty()) "" else t.filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { null }
    }

    private fun isSpace(c: Char) = c == ' ' || c in '\t'..'\r' || (c.code > 127 && Character.isSpaceChar(c))

    /**
     * Titre simplifié : sans préfixe de pays, sans année, sans « 4K/MULTI… », sans accents ni ponctuation.
     *
     * Écrit lettre par lettre : cette fonction passe sur tous les titres de la playlist (souvent plus de 50 000), et les
     * expressions régulières d'avant occupaient le processeur plusieurs secondes à chaque lancement.
     */
    fun norm(s: String): String {
        val n = s.length
        val out = StringBuilder(n + 4)
        var word = 0 // début du mot en cours dans [out]
        fun endWord() {
            val size = out.length - word
            if (size == 0) return
            if (size in 2..6) {
                val w = out.substring(word)
                if (w in tags) {
                    out.setLength(word)
                    return
                }
                if (w == "dl" && out.endsWith("web dl") && (word == 4 || out[word - 5] == ' ')) { // « WEB DL », « WEB-DL »
                    out.setLength(word - 4)
                    word -= 4
                    return
                }
            }
            out.append(' ')
            word = out.length
        }
        var i = afterPrefix(s)
        while (i < n) {
            val c = s[i]
            // Année entre parenthèses, crochets ou espaces
            if (i + 4 < n && (c == '(' || c == '[' || isSpace(c)) && isYear(s, i + 1) && (i + 5 == n || s[i + 5].let { it == ')' || it == ']' || isSpace(it) })) {
                endWord()
                i += 6
                continue
            }
            when {
                c in 'a'..'z' || c in '0'..'9' -> out.append(c)
                c in 'A'..'Z' -> out.append(c + 32)
                c.code < 128 -> endWord()
                else -> {
                    val t = when (c) {
                        in '\u0080'..'\u024f' -> latin[c.code - 0x80]
                        in '\u0300'..'\u036f' -> "" // accent écrit à part
                        in '\u1e00'..'\u1eff' -> plain(c)
                        else -> null
                    }
                    if (t == null) endWord() else out.append(t)
                }
            }
            i++
        }
        endWord()
        if (out.isNotEmpty()) out.setLength(out.length - 1)
        return out.toString()
    }

    private fun isYear(s: String, i: Int) =
        (s[i] == '1' && s[i + 1] == '9' || s[i] == '2' && s[i + 1] == '0') && s[i + 2] in '0'..'9' && s[i + 3] in '0'..'9'

    /** Fin du préfixe du fournisseur (« |FR| », « FR - », « FR| ») ; 0 s'il n'y en a pas. Même règle que [prefix]. */
    private fun afterPrefix(s: String): Int {
        val n = s.length
        var i = 0
        fun spaces() { while (i < n && isSpace(s[i])) i++ }
        spaces()
        if (i == n) return 0
        val open = s[i] == '|' || s[i] == '[' || s[i] == '('
        if (open) {
            i++
            spaces()
        }
        val from = i
        while (i < n && (s[i] in 'A'..'Z' || open && s[i] in 'a'..'z')) i++
        val end = i
        if (end - from !in 2..4) return 0
        spaces()
        if (i == n) return 0
        val ok = if (open) s[i] == '|' || s[i] == ']' || s[i] == ')'
        else s[i] == '|' || s[i] == '-' && i > end && i + 1 < n && isSpace(s[i + 1])
        if (!ok) return 0
        i++
        spaces()
        return i
    }

    fun yearOf(s: String): String? = yearRx.find(s)?.groupValues?.get(1)

    private val techParens = Regex("""\s*[(\[](?:MULTI|VOSTFR|VOST|VF|VFF|VFQ|4K|UHD|FHD|HD|HDR)[)\]]""", RegexOption.IGNORE_CASE)

    /** Titre d'affichage : « |FR| Dune (MULTI) » → « Dune ». */
    fun displayTitle(s: String): String = s.replace(prefix, "").replace(techParens, "").trim().ifBlank { s }

    // « S01E03 », « S1 E3 », « 01x03 », « 1×3 »
    private val epNumber = Regex("""(?<![\p{L}\d])(?:S\s?\d{1,3}\s?[.\-]?\s?EP?\s?\d{1,4}|\d{1,2}\s?[x×]\s?\d{2,4}|^\d{1,2}[x×]\d)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    // « Épisode 7 », « Episode 07 », « Ep. 7 » (et la faute « Epsiode » de certains fournisseurs)
    private val epOnly = Regex("""^[eéEÉ]p(?:isode|siode|\.)?\s*\d*$""", RegexOption.IGNORE_CASE)
    private val edges = charArrayOf(' ', '-', '–', '—', ':', '.', '|', '·', '_')

    /**
     * Vrai titre d'un épisode : « |FR| Ma série 02x07 - La chute (MULTI) » → « La chute ». Le nom de la série et le
     * numéro sont déjà affichés à côté, et prenaient toute la place. Vide s'il ne reste rien d'utile.
     */
    fun episodeTitle(raw: String, seriesName: String): String {
        if (raw.isBlank()) return ""
        var t = displayTitle(raw)
        val m = epNumber.find(t)
        if (m != null) {
            val after = t.substring(m.range.last + 1).trim(*edges)
            t = after.ifEmpty { t.substring(0, m.range.first).trim(*edges) }
        }
        val series = displayTitle(seriesName)
        // Nom de la série répété au début (« Ma série - La chute »), mais pas un titre qui commence pareil (« 24 » / « 24 heures »)
        if (t.startsWith(series, ignoreCase = true) && t.length > series.length) {
            val rest = t.substring(series.length)
            if (rest.trimStart().firstOrNull()?.let { it in edges } == true) t = rest
        }
        t = t.trim(*edges)
        return if (norm(t) == norm(series) || epOnly.matches(t)) "" else t
    }
}
