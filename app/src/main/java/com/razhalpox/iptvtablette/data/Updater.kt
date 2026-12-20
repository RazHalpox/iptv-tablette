package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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
    val assetApiUrl: String,
    val size: Long,
)

/**
 * Recherche et téléchargement des nouvelles versions de Nexora dans les « Releases » du dépôt GitHub.
 * Dépôt public : aucun jeton nécessaire. Le jeton (facultatif) ne sert que si le dépôt est privé.
 */
object Updater {
    private const val REPO = "RazHalpox/iptv-tablette"

    private fun request(url: String, token: String, accept: String) = Request.Builder()
        .url(url)
        .apply { if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}") }
        .header("Accept", accept)
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", "Nexora")
        .build()

    /** Dernière version publiée de Nexora : étiquettes « v<version>.<build> » (ex. v1.0.52), sans les bêtas (null si aucune). */
    suspend fun latest(token: String): UpdateInfo? = withContext(Dispatchers.IO) {
        Net.client.newCall(request("https://api.github.com/repos/$REPO/releases?per_page=100", token, "application/vnd.github+json"))
            .execute().use { resp ->
                when (resp.code) {
                    200 -> Unit
                    401 -> throw IOException("Jeton GitHub refusé (expiré ou mal copié). Retire-le si le dépôt est public.")
                    403 -> throw IOException(if (token.isBlank()) "GitHub limite les vérifications : réessaie dans une heure." else "Le jeton n'a pas accès au dépôt iptv-tablette.")
                    404 -> throw IOException(if (token.isBlank()) "Dépôt introuvable : il est peut-être encore privé (ajoute un jeton)." else "Le jeton n'a pas accès au dépôt iptv-tablette.")
                    else -> throw IOException("GitHub a répondu ${resp.code}.")
                }
                val list = org.json.JSONArray(resp.body?.string() ?: return@use null)
                // On prend le plus grand numéro (GitHub ne les classe pas toujours dans l'ordre)
                val o = (0 until list.length()).asSequence()
                    .mapNotNull { list.optJSONObject(it) }
                    .filter { it.optString("tag_name").startsWith("v") && !it.optBoolean("prerelease") && !it.optBoolean("draft") }
                    .maxByOrNull { it.optString("tag_name").substringAfterLast('.').toLongOrNull() ?: -1L } ?: return@use null
                val tag = o.optString("tag_name")                      // ex. "v1.0.29"
                val code = tag.substringAfterLast('.').toLongOrNull() ?: return@use null
                val assets = o.optJSONArray("assets") ?: return@use null
                var url = ""
                var size = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk")) {
                        url = a.optString("url")
                        size = a.optLong("size")
                        break
                    }
                }
                if (url.isEmpty()) return@use null
                // « v1.0.52 » -> « 1.0 · build 52 »
                val label = "${tag.removePrefix("v").substringBeforeLast('.')} · build $code"
                UpdateInfo(code, label, o.optString("body").trim(), url, size)
            }
    }

    /** Télécharge l'APK (GitHub redirige vers son stockage : OkHttp n'y renvoie pas le jeton). */
    suspend fun download(token: String, info: UpdateInfo, dest: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        Net.client.newCall(request(info.assetApiUrl, token, "application/octet-stream")).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Téléchargement refusé (${resp.code}).")
            val body = resp.body ?: throw IOException("Téléchargement vide.")
            val total = if (body.contentLength() > 0) body.contentLength() else info.size
            body.byteStream().use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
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
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        progress(1f)
    }
}
