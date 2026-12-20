package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

const val DEFAULT_USER_AGENT = "Nexora/1.0 (Linux; Android)"

object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun getText(url: String, userAgent: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Le serveur a répondu ${resp.code}")
            resp.body?.string() ?: ""
        }
    }

    /** Télécharge dans un fichier temporaire puis le met en place (le cache n'est jamais à moitié écrit). */
    suspend fun download(url: String, userAgent: String, target: File) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Le serveur a répondu ${resp.code}")
            val body = resp.body ?: throw IOException("Réponse vide")
            val tmp = File(target.path + ".tmp")
            try {
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive() // chargement annulé (autre playlist, appli quittée) : on arrête de télécharger
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
            if (tmp.length() == 0L) {
                tmp.delete()
                throw IOException("Réponse vide")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
