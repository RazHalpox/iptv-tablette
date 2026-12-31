@file:OptIn(ExperimentalCoilApi::class)

package com.razhalpox.iptvtablette.apple

import coil3.annotation.ExperimentalCoilApi
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import com.razhalpox.iptvtablette.BuildConfig
import com.razhalpox.iptvtablette.data.DEFAULT_USER_AGENT
import java.io.IOException
import java.lang.System
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.adresseWeb
import okhttp3.enOctets
import okhttp3.reglagesReseau
import okio.Buffer
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUnderlyingErrorKey
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue

private val parcours by lazy { BuildConfig.ESSAI || NSProcessInfo.processInfo.environment["LUNAR_ESSAI"] != null }

/** Pendant un parcours automatique (voir Essai.kt), écrit les demandes qui échouent, avec la cause donnée par Apple. */
internal fun noterErreur(quoi: String, url: NSURL?, e: NSError, depart: Long) {
    if (!parcours || e.code == -999L) return
    val causes = generateSequence(e) { it.userInfo[NSUnderlyingErrorKey] as? NSError }.joinToString(" < ") { "${it.domain} ${it.code}" }
    println("@@reseau $quoi ${url?.host} après ${System.currentTimeMillis() - depart} ms : ${e.localizedDescription} ($causes, ${e.userInfo["_kCFStreamErrorCodeKey"]})")
}

/** Téléchargement des images : jusqu'à 16 à la fois par serveur. */
fun chargeurReseau(): NetworkFetcher.Factory = NetworkFetcher.Factory(networkClient = { Images })

private object Images : NetworkClient {
    private val session by lazy { NSURLSession.sessionWithConfiguration(reglagesReseau(16)) }

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (response: NetworkResponse) -> T): T {
        val url = adresseWeb(request.url) ?: throw IOException("adresse d'image incorrecte")
        val r = NSMutableURLRequest(url)
        r.setTimeoutInterval(30.0)
        for ((nom, valeurs) in request.headers.asMap()) for (v in valeurs) r.setValue(v, forHTTPHeaderField = nom)
        if (request.headers["User-Agent"] == null) r.setValue(DEFAULT_USER_AGENT, forHTTPHeaderField = "User-Agent")
        val depart = System.currentTimeMillis()
        val (donnees, reponse) = telecharger(r)
        val entetes = NetworkHeaders.Builder().apply { for ((k, v) in reponse.allHeaderFields) set(k.toString(), v.toString()) }.build()
        return block(
            NetworkResponse(
                code = reponse.statusCode.toInt(), requestMillis = depart, responseMillis = System.currentTimeMillis(), headers = entetes,
                body = NetworkResponseBody(Buffer().write(donnees.enOctets())),
            ),
        )
    }

    private suspend fun telecharger(r: NSMutableURLRequest): Pair<NSData, NSHTTPURLResponse> = suspendCancellableCoroutine { suite ->
        val depart = System.currentTimeMillis()
        val tache = session.dataTaskWithRequest(r) { donnees, reponse, erreur ->
            val http = reponse as? NSHTTPURLResponse
            if (http != null && donnees != null) suite.resume(donnees to http)
            else {
                erreur?.let { noterErreur("image", r.URL, it, depart) }
                suite.resumeWithException(IOException(erreur?.localizedDescription ?: "pas de réponse"))
            }
        }
        suite.invokeOnCancellation { tache.cancel() }
        tache.resume()
    }
}
