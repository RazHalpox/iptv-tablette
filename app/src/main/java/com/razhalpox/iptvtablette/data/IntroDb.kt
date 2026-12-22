package com.razhalpox.iptvtablette.data

import com.razhalpox.iptvtablette.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Minutages des génériques d'un épisode (résumé, début, fin), lus sans clé dans deux bases communautaires gratuites :
 * TheIntroDB (https://theintrodb.org, identifiant TMDB), complétée par IntroDB (https://introdb.app, identifiant IMDb)
 * quand la première ne connaît pas la fin de l'épisode.
 */
object IntroDb {
    /** [endMs] null = jusqu'à la fin de la vidéo. */
    data class Segment(val startMs: Long, val endMs: Long?)

    /** Générique de fin. [sceneMs] : où l'épisode reprend après lui (scène bonus), null s'il n'y a plus rien à voir. */
    data class Credits(val startMs: Long, val sceneMs: Long?)

    data class Segments(
        val intro: Segment? = null,
        val recap: Segment? = null,
        /** Génériques de fin, dans l'ordre (il peut y en avoir un second après une scène bonus). */
        val credits: List<Segment> = emptyList(),
        /** Début de l'aperçu du prochain épisode. */
        val previewMs: Long? = null,
    ) {
        val isEmpty: Boolean get() = intro == null && recap == null && credits.isEmpty()

        /**
         * Génériques de fin utilisables avec cette vidéo, et ce qui suit chacun d'eux. Un minutage qui tombe hors de la
         * dernière moitié de la vidéo vient d'une autre version de l'épisode : on ne s'y fie pas.
         */
        fun endings(durationMs: Long): List<Credits> {
            if (durationMs < 120_000) return emptyList()
            return credits.mapIndexedNotNull { i, c ->
                if (c.startMs <= durationMs / 2 || c.startMs >= durationMs - 5_000) return@mapIndexedNotNull null
                val end = c.endMs?.coerceAtMost(durationMs) ?: durationMs
                // L'aperçu du prochain épisode n'est pas une scène bonus
                val next = listOfNotNull(durationMs, credits.getOrNull(i + 1)?.startMs, previewMs?.takeIf { it > c.startMs }).min()
                Credits(c.startMs, end.takeIf { next - end >= SCENE_MIN_MS })
            }
        }

        /** Générique de fin en cours à cet instant. */
        fun creditsAt(positionMs: Long, durationMs: Long): Credits? = endings(durationMs).firstOrNull {
            positionMs >= it.startMs && (it.sceneMs == null || positionMs < it.sceneMs - 1_500)
        }

        fun endKnown(durationMs: Long): Boolean = if (durationMs > 0) endings(durationMs).isNotEmpty() else credits.isNotEmpty()

        /** Les mêmes repères dans une vidéo à 25 images par seconde, où tout arrive 4 % plus tôt. */
        internal fun at25(): Segments {
            fun t(ms: Long) = (ms * 23.976 / 25).toLong()
            fun s(g: Segment) = Segment(t(g.startMs), g.endMs?.let { t(it) })
            return Segments(intro?.let { s(it) }, recap?.let { s(it) }, credits.map { s(it) }, previewMs?.let { t(it) })
        }
    }

    /** Résultat d'une recherche : les minutages (ou null) et une phrase pour les infos techniques du lecteur. */
    data class Lookup(val segments: Segments?, val status: String)

    /** Ce qui reste après un générique ne compte comme scène bonus qu'à partir de là (en dessous : logos de fin). */
    private const val SCENE_MIN_MS = 15_000L

    // Version d'essai (captures d'écran automatiques) : minutages fournis par le faux fournisseur
    private val THE_INTRO_DB = if (BuildConfig.INTRO_TEST.isEmpty()) "https://api.theintrodb.org/v4/media" else BuildConfig.INTRO_TEST + "/theintrodb"
    private val INTRO_DB = if (BuildConfig.INTRO_TEST.isEmpty()) "https://api.introdb.app/segments" else BuildConfig.INTRO_TEST + "/introdb"

    private val first = ConcurrentHashMap<String, Segments>()
    private val second = ConcurrentHashMap<String, Segments>()

    /** Une base qui traîne ne doit pas retarder l'autre. */
    private val client: OkHttpClient by lazy { Net.client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build() }

    /**
     * Minutages d'un épisode. Une erreur passagère (réseau, serveur occupé) est retentée deux fois
     * (après 3 puis 8 secondes) au lieu de laisser l'épisode sans bouton « Passer ».
     */
    suspend fun episode(tmdbId: Int, season: Int, episode: Int, durationMs: Long, imdbId: suspend () -> String?): Lookup =
        withContext(Dispatchers.IO) {
            val label = "S${season}E$episode"
            var error = ""
            for (attempt in 0..2) {
                if (attempt > 0) delay(if (attempt == 1) 3_000L else 8_000L)
                val a = try {
                    first.getOrRead("$tmdbId/$season/$episode") {
                        val hint = if (durationMs > 0) "&duration_ms=$durationMs" else ""
                        ask("$THE_INTRO_DB?tmdb_id=$tmdbId&season=$season&episode=$episode$hint")?.let { theIntroDb(it) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                    null
                }
                if (a != null && a.endKnown(durationMs)) return@withContext Lookup(a, describe(label, a, durationMs))
                // Fin inconnue, ou base injoignable : on demande à la seconde
                val b = try {
                    imdbId()?.let { id ->
                        second.getOrRead("$id/$season/$episode") {
                            ask("$INTRO_DB?imdb_id=$id&season=$season&episode=$episode")?.let { introDb(it) }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (a != null || (b != null && !b.isEmpty)) {
                    val s = combine(a ?: Segments(), b ?: Segments(), durationMs)
                    val why = if (a == null) " (TheIntroDB : $error)" else ""
                    return@withContext Lookup(s.takeIf { !it.isEmpty }, describe(label, s, durationMs) + why)
                }
            }
            // Pas mis en cache : nouvel essai la prochaine fois qu'on lance l'épisode
            Lookup(null, "$label · base injoignable ($error)")
        }

    private inline fun ConcurrentHashMap<String, Segments>.getOrRead(key: String, read: () -> Segments?): Segments =
        this[key] ?: (read() ?: Segments()).also { this[key] = it }

    /** Réponse d'une base, ou null si elle ne connaît pas l'épisode. */
    private fun ask(url: String): JSONObject? =
        client.newCall(Request.Builder().url(url).header("User-Agent", "LunarTV/1.0").build()).execute().use { r ->
            when {
                r.code == 404 -> null
                !r.isSuccessful -> throw IOException("erreur ${r.code}")
                else -> JSONObject(r.body?.string().orEmpty())
            }
        }

    private fun theIntroDb(o: JSONObject): Segments {
        fun list(name: String, endRequired: Boolean): List<Segment> {
            val a = o.optJSONArray(name) ?: return emptyList()
            return (0 until a.length()).mapNotNull { segment(a.optJSONObject(it), endRequired) }
        }
        return Segments(
            intro = list("intro", true).firstOrNull(),
            recap = list("recap", true).firstOrNull(),
            credits = joined(list("credits", false)),
            previewMs = list("preview", false).firstOrNull()?.startMs,
        )
    }

    private fun introDb(o: JSONObject): Segments {
        val outro = segment(o.optJSONObject("outro"), false)
        val scene = segment(o.optJSONObject("post_credits"), false)
        return Segments(
            intro = segment(o.optJSONObject("intro"), true),
            recap = segment(o.optJSONObject("recap"), true),
            credits = when {
                outro == null -> emptyList()
                // Scène bonus : le générique s'arrête où elle commence, et reprend après elle
                scene != null && scene.startMs > outro.startMs ->
                    listOfNotNull(Segment(outro.startMs, scene.startMs), scene.endMs?.let { Segment(it, null) })
                else -> listOf(outro)
            },
        )
    }

    /**
     * Début et résumé : la fin est obligatoire (début absent = 0). Générique de fin : le début est obligatoire
     * (fin absente = fin de la vidéo). 0/0 veut dire « confirmé absent ».
     */
    private fun segment(j: JSONObject?, endRequired: Boolean): Segment? {
        if (j == null) return null
        val start = if (j.isNull("start_ms")) null else j.optLong("start_ms")
        val end = if (j.isNull("end_ms")) null else j.optLong("end_ms")
        val valid = if (end != null) end > (start ?: 0L) else !endRequired && start != null
        return if (valid) Segment(start ?: 0L, end) else null
    }

    /** Morceaux de générique qui se suivent : un seul générique. */
    private fun joined(parts: List<Segment>): List<Segment> {
        val out = ArrayList<Segment>()
        for (s in parts.sortedBy { it.startMs }) {
            val last = out.lastOrNull()
            if (last == null) {
                out += s
                continue
            }
            val lastEnd = last.endMs ?: break // il va déjà jusqu'au bout
            if (s.startMs - lastEnd < SCENE_MIN_MS) out[out.lastIndex] = Segment(last.startMs, s.endMs?.coerceAtLeast(lastEnd))
            else out += s
        }
        return out
    }

    /** [a] complétée par [b]. */
    private fun combine(a: Segments, b: Segments, durationMs: Long): Segments {
        // Le générique de b finit avec la vidéo qui a servi à le mesurer. Si elle est 4 % plus longue que la nôtre, c'est
        // qu'elle est à 24 images par seconde et la nôtre à 25 (télé européenne).
        val measured = b.credits.lastOrNull()?.endMs
        val faster = measured != null && durationMs > 0 && measured.toDouble() / durationMs in 1.037..1.048
        val x = if (faster) a.at25() else a
        val y = if (faster) b.at25() else b
        return Segments(
            intro = x.intro ?: y.intro,
            recap = x.recap ?: y.recap,
            credits = if (x.endKnown(durationMs) || y.credits.isEmpty()) x.credits else y.credits,
            previewMs = x.previewMs,
        )
    }

    private fun describe(label: String, s: Segments, durationMs: Long): String {
        if (s.isEmpty) return "$label inconnu"
        val end = when {
            s.endKnown(durationMs) -> "fin"
            s.credits.isNotEmpty() -> "fin d'une autre version de l'épisode"
            else -> "fin inconnue"
        }
        return "$label · " + listOfNotNull("résumé".takeIf { s.recap != null }, "début".takeIf { s.intro != null }, end).joinToString(", ")
    }
}
