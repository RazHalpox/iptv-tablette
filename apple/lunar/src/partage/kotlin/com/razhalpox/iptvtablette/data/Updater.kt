package com.razhalpox.iptvtablette.data

import com.razhalpox.iptvtablette.apple.Plateforme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Une version publiée sur GitHub. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val url: String,
    val size: Long,
)

/** Recherche des nouvelles versions pour cet appareil dans les « Releases » du dépôt GitHub (public). */
object Updater {
    private const val API = "https://api.github.com/repos/RazHalpox/iptv-tablette/releases/latest"

    /** Version plus récente que celle installée, ou null s'il n'y en a pas (ou si elle n'existe pas pour cet appareil). */
    suspend fun latest(installed: Long): UpdateInfo? = withContext(Dispatchers.IO) {
        val texte = Net.client.newCall(
            Request.Builder().url(API).header("Accept", "application/vnd.github+json").header("User-Agent", "LunarTV").build(),
        ).execute().use { r ->
            when (r.code) {
                200 -> r.body?.string().orEmpty()
                403, 429 -> throw IOException("GitHub limite les vérifications : réessaie dans une heure.")
                404 -> return@withContext null
                else -> throw IOException("GitHub a répondu ${r.code}.")
            }
        }
        val o = JSONObject(texte)
        val etiquette = o.optString("tag_name")
        val numero = etiquette.substringAfterLast('.').toLongOrNull() ?: return@withContext null
        val fichiers = o.optJSONArray("assets") ?: return@withContext null
        val f = (0 until fichiers.length()).mapNotNull { fichiers.optJSONObject(it) }.firstOrNull { it.optString("name").endsWith(Plateforme.fichierInstallation) }
            ?: return@withContext null
        val nom = "${etiquette.removePrefix("v").substringBeforeLast('.')} · build $numero"
        UpdateInfo(numero, nom, o.optString("body").trim(), f.optString("browser_download_url"), f.optLong("size")).takeIf { numero > installed }
    }

    suspend fun download(info: UpdateInfo, dest: File, progress: (Float) -> Unit) {
        withContext(Dispatchers.IO) { dest.parentFile?.mkdirs() }
        Net.download(info.url, "LunarTV", dest)
        progress(1f)
    }
}
