package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Minutages des génériques (début, résumé, fin) depuis TheIntroDB (https://theintrodb.org),
 * base communautaire gratuite interrogée avec l'identifiant TMDB de la série + saison + épisode.
 * Lecture anonyme, sans clé.
 */
object IntroDb {
    /** [endMs] null = jusqu'à la fin de la vidéo. */
    data class Segment(val startMs: Long, val endMs: Long?)
    data class Segments(val intro: Segment?, val recap: Segment?, val credits: Segment?)

    private const val BASE = "https://api.theintrodb.org/v4/media"
    private val NONE = Segments(null, null, null)
    private val cache = ConcurrentHashMap<String, Segments>()

    suspend fun episode(tmdbId: Int, season: Int, episode: Int, durationMs: Long): Segments? = withContext(Dispatchers.IO) {
        val k = "$tmdbId/$season/$episode"
        cache[k]?.let { return@withContext it.takeIf { s -> s !== NONE } }
        val url = "$BASE?tmdb_id=$tmdbId&season=$season&episode=$episode" + if (durationMs > 0) "&duration_ms=$durationMs" else ""
        try {
            val req = Request.Builder().url(url).header("User-Agent", "LunarTV/1.0").build()
            Net.client.newCall(req).execute().use { r ->
                if (r.code == 404) {
                    cache[k] = NONE
                    return@withContext null
                }
                if (!r.isSuccessful) return@withContext null // pas mis en cache : nouvel essai au prochain épisode
                val o = JSONObject(r.body?.string() ?: return@withContext null)
                val s = Segments(first(o, "intro", true), first(o, "recap", true), first(o, "credits", false))
                cache[k] = if (s.intro == null && s.recap == null && s.credits == null) NONE else s
                s.takeIf { it !== NONE && (it.intro != null || it.recap != null || it.credits != null) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Premier segment utilisable. Début et résumé : la fin est obligatoire (début absent = 0).
     * Générique de fin : le début est obligatoire (fin absente = fin de la vidéo).
     * 0/0 veut dire « confirmé absent ».
     */
    private fun first(o: JSONObject, name: String, endRequired: Boolean): Segment? {
        val a = o.optJSONArray(name) ?: return null
        for (i in 0 until a.length()) {
            val j = a.optJSONObject(i) ?: continue
            val start = if (j.isNull("start_ms")) null else j.optLong("start_ms")
            val end = if (j.isNull("end_ms")) null else j.optLong("end_ms")
            val valid = if (end != null) end > (start ?: 0L) else !endRequired && start != null
            if (valid) return Segment(start ?: 0L, end)
        }
        return null
    }
}
