package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    /** Résultat d'une recherche : les minutages (ou null) et une phrase pour les infos techniques du lecteur. */
    data class Lookup(val segments: Segments?, val status: String)

    private const val BASE = "https://api.theintrodb.org/v4/media"
    private val NONE = Segments(null, null, null)
    private val cache = ConcurrentHashMap<String, Segments>()

    /**
     * Minutages d'un épisode. Une erreur passagère (réseau, serveur occupé) est retentée deux fois
     * (après 3 puis 8 secondes) au lieu de laisser l'épisode sans bouton « Passer ».
     */
    suspend fun episode(tmdbId: Int, season: Int, episode: Int, durationMs: Long): Lookup = withContext(Dispatchers.IO) {
        val label = "S${season}E$episode"
        val k = "$tmdbId/$season/$episode"
        cache[k]?.let { c -> return@withContext if (c === NONE) Lookup(null, "$label inconnu de TheIntroDB") else Lookup(c, "$label trouvé") }
        val url = "$BASE?tmdb_id=$tmdbId&season=$season&episode=$episode" + if (durationMs > 0) "&duration_ms=$durationMs" else ""
        var lastError = ""
        for (attempt in 0..2) {
            if (attempt > 0) delay(if (attempt == 1) 3_000L else 8_000L)
            try {
                val req = Request.Builder().url(url).header("User-Agent", "LunarTV/1.0").build()
                Net.client.newCall(req).execute().use { r ->
                    if (r.code == 404) {
                        cache[k] = NONE
                        return@withContext Lookup(null, "$label inconnu de TheIntroDB")
                    }
                    if (!r.isSuccessful) {
                        lastError = "erreur ${r.code}"
                        return@use // essai suivant
                    }
                    val o = JSONObject(r.body?.string().orEmpty())
                    val s = Segments(first(o, "intro", true), first(o, "recap", true), first(o, "credits", false))
                    if (s.intro == null && s.recap == null && s.credits == null) {
                        cache[k] = NONE
                        return@withContext Lookup(null, "$label sans minutage utilisable")
                    }
                    cache[k] = s
                    return@withContext Lookup(s, "$label trouvé")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.javaClass.simpleName
            }
        }
        // Pas mis en cache : nouvel essai la prochaine fois qu'on lance l'épisode
        Lookup(null, "$label : TheIntroDB injoignable ($lastError)")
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
