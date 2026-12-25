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

/** Message clair selon la réponse du serveur. */
fun httpMessage(code: Int): String = when (code) {
    401, 403 -> "Accès refusé par le serveur ($code) : identifiants incorrects, abonnement expiré ou trop de connexions en même temps."
    404 -> "Adresse introuvable sur le serveur (404)."
    429 -> "Trop de demandes au serveur (429). Réessaie dans quelques minutes."
    in 500..599 -> "Le serveur du fournisseur a un problème ($code). Réessaie plus tard."
    else -> "Le serveur a répondu $code."
}

/** Mémoire de l'appareil pleine : courant sur les boîtiers de 8 Go. */
const val NO_SPACE = "Il n'y a plus assez de place sur l'appareil. Supprime une appli ou des vidéos, puis réessaie."

/** Message clair pour une erreur réseau (ceux d'Android sont techniques et en anglais). */
fun friendlyNetError(e: Throwable, fallback: String = "Réessaie dans un moment."): String {
    val chain = generateSequence(e) { it.cause }.take(6).toList()
    val own = e.message?.takeIf { e.javaClass == IOException::class.java && it.firstOrNull()?.isUpperCase() == true && it != "Canceled" }
    return when {
        own != null -> own // nos propres messages sont déjà en français
        chain.any { it.message?.contains("ENOSPC") == true } -> NO_SPACE
        chain.any { it is java.net.UnknownHostException } -> "Serveur introuvable : vérifie l'adresse et ta connexion internet."
        chain.any { it is java.net.SocketTimeoutException } -> "Le serveur met trop de temps à répondre."
        chain.any { it is javax.net.ssl.SSLException } -> "Connexion sécurisée refusée par le serveur (essaie l'adresse avec http:// au lieu de https://)."
        chain.any { it is java.net.ConnectException || it is java.net.NoRouteToHostException } -> "Le serveur refuse la connexion : vérifie l'adresse et le port."
        chain.any { it is java.net.SocketException || it is java.io.EOFException } -> "La connexion avec le serveur a été coupée."
        chain.any { it is org.json.JSONException || it.javaClass.simpleName == "MalformedJsonException" } -> "Réponse du serveur illisible."
        chain.any { it is IllegalArgumentException } -> "Adresse incorrecte : vérifie qu'il n'y a pas de faute de frappe."
        else -> fallback
    }
}

/** L'appareil est-il relié à un réseau (Wi-Fi, câble, 4G) ? */
fun isOnline(context: android.content.Context): Boolean {
    val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
    return cm == null || cm.activeNetwork != null
}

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
            if (!resp.isSuccessful) throw IOException(httpMessage(resp.code))
            resp.body?.string() ?: ""
        }
    }

    /** Télécharge dans un fichier temporaire puis le met en place (le cache n'est jamais à moitié écrit). */
    suspend fun download(url: String, userAgent: String, target: File) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException(httpMessage(resp.code))
            val body = resp.body ?: throw IOException("Le serveur a envoyé une réponse vide.")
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
                throw IOException("Le serveur a envoyé une réponse vide.")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
