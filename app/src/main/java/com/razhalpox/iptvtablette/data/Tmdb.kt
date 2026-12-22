package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer

data class CastMember(val name: String, val character: String, val photo: String?, val id: Int = 0)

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

/** Ce que l'accueil affichait au dernier lancement : remis à l'écran tout de suite, puis rafraîchi en arrière-plan. */
class HomeSnapshot(
    val movies: List<Pair<TrendItem, String>>,
    val series: List<Pair<TrendItem, String>>,
    val rows: List<Triple<String, String, List<Pair<TrendItem, String>>>>,
    val because: List<Triple<String, String, List<Pair<TrendItem, String>>>>,
)

object HomeSnapshotStore {
    private fun item(t: TrendItem, k: String) = org.json.JSONObject()
        .put("id", t.tmdbId).put("tv", t.isTv).put("t", t.title).put("o", t.originalTitle)
        .put("y", t.year).put("d", t.overview).put("b", t.backdrop ?: "").put("p", t.poster ?: "").put("r", t.rating).put("k", k)

    private fun of(j: org.json.JSONObject) = TrendItem(
        j.optInt("id"), j.optBoolean("tv"), j.optString("t"), j.optString("o"), j.optString("y"), j.optString("d"),
        j.optString("b").ifBlank { null }, j.optString("p").ifBlank { null }, j.optDouble("r", 0.0),
    ) to j.optString("k")

    private fun arr(l: List<Pair<TrendItem, String>>) = org.json.JSONArray().apply { l.forEach { (t, k) -> put(item(t, k)) } }
    private fun list(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { of(a.getJSONObject(it)) }
    private fun rowsArr(r: List<Triple<String, String, List<Pair<TrendItem, String>>>>) = org.json.JSONArray().apply {
        r.forEach { (id, title, e) -> put(org.json.JSONObject().put("id", id).put("title", title).put("e", arr(e))) }
    }
    private fun rowsOf(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Triple(o.optString("id"), o.optString("title"), list(o.optJSONArray("e")))
    }

    fun save(file: java.io.File, s: HomeSnapshot) {
        try {
            val tmp = java.io.File(file.path + ".tmp")
            tmp.writeText(
                org.json.JSONObject().put("m", arr(s.movies)).put("s", arr(s.series))
                    .put("rows", rowsArr(s.rows)).put("because", rowsArr(s.because)).toString()
            )
            tmp.renameTo(file)
        } catch (_: Exception) {
        }
    }

    fun load(file: java.io.File): HomeSnapshot? = try {
        if (!file.exists()) null else {
            val o = org.json.JSONObject(file.readText())
            HomeSnapshot(list(o.optJSONArray("m")), list(o.optJSONArray("s")), rowsOf(o.optJSONArray("rows")), rowsOf(o.optJSONArray("because")))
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

    /** Filmographie d'un acteur (films et séries), triée du plus connu au moins connu. */
    suspend fun personCredits(key: String, personId: Int): List<TrendItem> = withContext(Dispatchers.IO) {
        val arr = get("${API}person/$personId/combined_credits?language=fr-FR", key).optJSONArray("cast") ?: return@withContext emptyList()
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

    private val marks = Regex("\\p{Mn}+")
    private val nonAlnum = Regex("[^a-z0-9]+")
    private val prefix = Regex("^\\s*(?:[|\\[(]\\s*[A-Za-z]{2,4}\\s*[|\\])]|[A-Z]{2,4}\\s+-\\s|[A-Z]{2,4}\\s*\\|)\\s*")
    private val tags = Regex("\\b(4k|uhd|fhd|hd|sd|hdr|multi|vostfr|vost|vff|vfq|vf|vo|1080p|720p|2160p|x264|x265|hevc|h264|h265|dolby|atmos|remux|bluray|web ?dl|webrip|imax)\\b")
    private val yearRx = Regex("(?:\\(|\\[|\\s)((?:19|20)\\d{2})(?:\\)|\\]|\\s|$)")

    /** Titre simplifié : sans préfixe de pays, sans année, sans « 4K/MULTI… », sans accents ni ponctuation. */
    fun norm(s: String): String {
        var t = s.replace(prefix, "")
        t = t.replace(yearRx, " ")
        t = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(marks, "")
        t = t.replace('&', ' ').replace("œ", "oe")
        t = t.replace(tags, " ")
        t = t.replace(nonAlnum, " ").trim()
        return t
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
