package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer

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

    suspend fun trending(key: String, tv: Boolean, pages: Int = 3): List<TrendItem> = withContext(Dispatchers.IO) {
        val out = ArrayList<TrendItem>()
        for (page in 1..pages) {
            val url = "https://api.themoviedb.org/3/trending/${if (tv) "tv" else "movie"}/week?language=fr-FR&page=$page"
            Net.client.newCall(request(url, key)).execute().use { resp ->
                if (resp.code == 401) throw IOException("Clé TMDB refusée.")
                if (!resp.isSuccessful) throw IOException("TMDB a répondu ${resp.code}.")
                val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("results") ?: return@use
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val date = o.optString(if (tv) "first_air_date" else "release_date")
                    out.add(
                        TrendItem(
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
                    )
                }
            }
        }
        out.distinctBy { it.tmdbId }
    }

    // ---------- Rapprochement avec le catalogue du fournisseur ----------

    private val marks = Regex("\\p{Mn}+")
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
        t = t.replace(Regex("[^a-z0-9]+"), " ").trim()
        return t
    }

    fun yearOf(s: String): String? = yearRx.find(s)?.groupValues?.get(1)
}
