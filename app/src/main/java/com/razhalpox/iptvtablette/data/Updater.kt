package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Une version publiée sur GitHub. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val url: String,
    val size: Long,
)

/** Recherche et téléchargement des nouvelles versions de Lunar TV dans les « Releases » du dépôt GitHub (public). */
object Updater {
    private const val REPO = "RazHalpox/iptv-tablette"
    private const val SITE = "https://github.com/$REPO/releases"
    private const val API = "https://api.github.com/repos/$REPO/releases"

    /** Délais courts : une vérification qui traîne doit échouer vite pour être relancée. */
    private val client: OkHttpClient by lazy {
        Net.client.newBuilder().connectTimeout(15, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    }
    private val noRedirect: OkHttpClient by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    private fun request(url: String, accept: String = "*/*") = Request.Builder()
        .url(url)
        .header("Accept", accept)
        .header("User-Agent", "LunarTV")
        .build()

    /** Numéro de compilation d'une étiquette « v<version>.<build> » (v1.0.52 -> 52). */
    private fun buildOf(tag: String): Long? =
        if (tag.startsWith("v")) tag.substringAfterLast('.').toLongOrNull() else null

    /**
     * Version plus récente que celle installée, ou null s'il n'y en a pas.
     *
     * On demande d'abord le numéro au site de GitHub, qui ne limite pas les demandes. Son API, elle, n'en accepte
     * que 60 par heure pour toute la maison : elle ne sert qu'à lire les nouveautés quand il y a une mise à jour,
     * et la mise à jour est proposée quand même si elle refuse.
     */
    suspend fun latest(installed: Long): UpdateInfo? = withContext(Dispatchers.IO) {
        val tag = try { latestTag() } catch (_: IOException) { null }
        val build = tag?.let { buildOf(it) }
        if (build != null && build <= installed) return@withContext null
        val info = try {
            details(tag)
        } catch (e: Exception) {
            if (tag == null || build == null) throw e
            UpdateInfo(build, label(tag), "", "$SITE/download/$tag/Nexora.apk", 0L)
        }
        info?.takeIf { it.versionCode > installed }
    }

    /** « v1.0.52 » -> « 1.0 · build 52 » */
    private fun label(tag: String) = "${tag.removePrefix("v").substringBeforeLast('.')} · build ${tag.substringAfterLast('.')}"

    /** L'adresse « latest » renvoie vers la page de la dernière version : …/releases/tag/v1.0.52 */
    private fun latestTag(): String? = noRedirect.newCall(request("$SITE/latest")).execute().use { resp ->
        resp.header("Location")?.substringAfter("/releases/tag/", "")?.takeIf { buildOf(it) != null }
    }

    /** Nouveautés, adresse et taille du fichier (null si l'APK n'est pas encore en ligne). */
    private fun details(tag: String?): UpdateInfo? {
        val url = if (tag != null) "$API/tags/$tag" else "$API/latest"
        return client.newCall(request(url, "application/vnd.github+json")).execute().use { resp ->
            when (resp.code) {
                200 -> Unit
                403, 429 -> throw IOException("GitHub limite les vérifications : réessaie dans une heure.")
                404 -> throw IOException("Aucune version trouvée sur GitHub.")
                else -> throw IOException("GitHub a répondu ${resp.code}.")
            }
            val o = JSONObject(resp.body?.string().orEmpty())
            val name = o.optString("tag_name")
            val build = buildOf(name) ?: return@use null
            val assets = o.optJSONArray("assets") ?: return@use null
            val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") } ?: return@use null
            UpdateInfo(build, label(name), o.optString("body").trim(), apk.optString("browser_download_url"), apk.optLong("size"))
        }
    }

    /** Télécharge l'APK (à la même adresse que Downloader : aucun quota). */
    suspend fun download(info: UpdateInfo, dest: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        tmp.delete()
        try {
            Net.client.newCall(request(info.url)).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Téléchargement refusé (${resp.code}).")
                val body = resp.body ?: throw IOException("Téléchargement vide.")
                val total = if (body.contentLength() > 0) body.contentLength() else info.size
                // Android recopie le fichier avant de l'installer : il en faut deux fois la taille. Sinon, il affiche
                // « erreur lors de l'analyse du package », sans dire que l'appareil est plein.
                if ((dest.parentFile?.usableSpace ?: Long.MAX_VALUE) < total * 2) throw IOException(NO_SPACE)
                var done = 0L
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var last = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0 && done - last > 256 * 1024) {
                                last = done
                                progress((done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (total > 0 && done != total) throw IOException("Le fichier est arrivé incomplet.")
            }
        } catch (e: Exception) {
            tmp.delete() // rien d'inachevé ne reste sur un appareil peut-être déjà plein
            throw e
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        progress(1f)
    }
}
