@file:OptIn(ExperimentalForeignApi::class)

package okhttp3

import com.razhalpox.iptvtablette.apple.Verrou
import com.razhalpox.iptvtablette.apple.jvm.Charsets
import com.razhalpox.iptvtablette.apple.noterErreur
import java.io.IOException
import java.io.InputStream
import java.lang.System
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.NSCondition
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.create
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.NSObject

/*
 * Ce n'est pas OkHttp : ce sont les fonctions dont se sert Lunar TV, sous le même nom, au-dessus de celles d'Apple
 * (NSURLSession). Les réponses arrivent au fur et à mesure : une playlist ou un guide de plusieurs centaines de Mo n'est
 * jamais gardé en entier en mémoire.
 */

/** Adresse internet, même si elle contient des espaces ou des accents. Null si elle ne veut rien dire. */
fun adresseWeb(s: String): NSURL? {
    val net = s.trim()
    NSURL.URLWithString(net)?.takeIf { it.scheme != null && it.host != null }?.let { return it }
    val propre = buildString {
        for (b in net.encodeToByteArray()) {
            val c = (b.toInt() and 255).toChar()
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~:/?#[]@!$&'()*+,;=%") append(c)
            else append('%').append((b.toInt() and 255).toString(16).uppercase().padStart(2, '0'))
        }
    }
    return NSURL.URLWithString(propre)?.takeIf { it.scheme != null && it.host != null }
}

fun ByteArray.enNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
fun NSData.enOctets(): ByteArray = if (length.toInt() == 0) ByteArray(0) else bytes!!.reinterpret<kotlinx.cinterop.ByteVar>().readBytes(length.toInt())

class MediaType private constructor(private val nom: String) {
    override fun toString() = nom

    companion object {
        fun String.toMediaType() = MediaType(this)
    }
}

class RequestBody private constructor(internal val octets: ByteArray, internal val type: MediaType?) {
    companion object {
        fun String.toRequestBody(type: MediaType? = null) = RequestBody(encodeToByteArray(), type)
    }
}

class Request private constructor(internal val url: NSURL, internal val entetes: Map<String, String>, internal val envoi: RequestBody?) {
    class Builder {
        private var adresse: NSURL? = null
        private val entetes = LinkedHashMap<String, String>()
        private var envoi: RequestBody? = null

        fun url(s: String) = apply {
            val a = adresseWeb(s)
            if (a == null || a.scheme?.lowercase() !in listOf("http", "https")) throw IllegalArgumentException("adresse incorrecte : $s")
            adresse = a
        }

        fun header(nom: String, valeur: String) = apply { entetes[nom] = valeur }
        fun addHeader(nom: String, valeur: String) = header(nom, valeur)
        fun post(corps: RequestBody) = apply { envoi = corps }
        fun get() = apply { envoi = null }
        fun build() = Request(adresse ?: throw IllegalStateException("adresse absente"), LinkedHashMap(entetes), envoi)
    }
}

class OkHttpClient private constructor(private val connexion: Long, private val lecture: Long, private val total: Long) {
    fun newCall(request: Request) = Call(request, connexion, lecture, total)
    fun newBuilder() = Builder(connexion, lecture, total)

    /** Durées en millisecondes (0 : sans limite). */
    class Builder internal constructor(private var connexion: Long, private var lecture: Long, private var total: Long) {
        constructor() : this(10_000, 10_000, 0)

        fun connectTimeout(n: Long, unite: TimeUnit) = apply { connexion = unite.toMillis(n) }
        fun readTimeout(n: Long, unite: TimeUnit) = apply { lecture = unite.toMillis(n) }
        fun writeTimeout(@Suppress("UNUSED_PARAMETER") n: Long, @Suppress("UNUSED_PARAMETER") unite: TimeUnit) = this
        fun callTimeout(n: Long, unite: TimeUnit) = apply { total = unite.toMillis(n) }
        // Toujours fait par Apple
        fun followRedirects(@Suppress("UNUSED_PARAMETER") oui: Boolean) = this
        fun followSslRedirects(@Suppress("UNUSED_PARAMETER") oui: Boolean) = this
        fun retryOnConnectionFailure(@Suppress("UNUSED_PARAMETER") oui: Boolean) = this
        fun build() = OkHttpClient(connexion, lecture, total)
    }
}

class Call internal constructor(private val request: Request, private val connexion: Long, private val lecture: Long, private val total: Long) {
    /** Envoie la demande et attend le début de la réponse. À appeler en dehors du fil de l'écran. */
    fun execute(): Response {
        val r = NSMutableURLRequest(request.url)
        for ((k, v) in request.entetes) r.setValue(v, forHTTPHeaderField = k)
        // Un appareil de la maison qui ne répond pas tout de suite n'est pas là : inutile d'attendre autant qu'un serveur
        r.setTimeoutInterval((if (connexion < 10_000) connexion else maxOf(connexion, lecture)) / 1000.0)
        request.envoi?.let {
            r.setHTTPMethod("POST")
            r.setHTTPBody(it.octets.enNSData())
            it.type?.let { t -> r.setValue(t.toString(), forHTTPHeaderField = "Content-Type") }
        }
        val e = Courrier.envoyer(r, if (total > 0) System.nanoTime() + total * 1_000_000 else 0)
        try {
            val rep = e.attendreReponse()
            return Response(rep.statusCode.toInt(), rep, e)
        } catch (t: Throwable) {
            e.abandonner()
            throw t
        }
    }
}

class Response internal constructor(val code: Int, private val reponse: NSHTTPURLResponse, private val echange: Echange) : java.io.Closeable {
    val isSuccessful: Boolean get() = code in 200..299
    val body: ResponseBody? = ResponseBody(echange, reponse)
    fun header(nom: String): String? = reponse.valueForHTTPHeaderField(nom)
    override fun close() = echange.abandonner()
}

class ResponseBody internal constructor(private val echange: Echange, private val reponse: NSHTTPURLResponse) : java.io.Closeable {
    fun contentLength(): Long = reponse.expectedContentLength
    fun byteStream(): InputStream = echange
    fun bytes(): ByteArray = echange.use { it.readBytes() }

    fun string(): String {
        val b = bytes()
        val latin = reponse.valueForHTTPHeaderField("Content-Type").orEmpty().lowercase().let { "iso-8859" in it || "windows-125" in it }
        return if (latin) Charsets.ISO_8859_1.lire(b) else b.decodeToString()
    }

    override fun close() = echange.abandonner()
}

/** Une demande en cours : ce qui arrive du serveur attend ici d'être lu. */
internal class Echange(private val limite: Long) : InputStream() {
    lateinit var tache: NSURLSessionDataTask
    private val depart = System.currentTimeMillis()
    private val attente = NSCondition()
    private var reponse: NSHTTPURLResponse? = null
    private val recus = ArrayDeque<ByteArray>()
    private var enReserve = 0L
    private var enPause = false
    private var fini = false
    private var erreur: IOException? = null

    // Morceau en cours de lecture
    private var morceau = ByteArray(0)
    private var pos = 0

    private inline fun <T> garder(f: () -> T): T {
        attente.lock()
        try { return f() } finally { attente.unlock() }
    }

    fun reponseRecue(r: NSHTTPURLResponse?) = garder {
        reponse = r
        attente.broadcast()
    }

    fun donneesRecues(d: ByteArray) = garder {
        recus.addLast(d)
        enReserve += d.size
        // La lecture ne suit pas : on demande au serveur d'attendre
        if (enReserve > PLEIN && !enPause) {
            enPause = true
            tache.suspend()
        }
        attente.broadcast()
    }

    fun terminee(e: NSError?) = garder {
        fini = true
        if (e != null) {
            erreur = traduire(e)
            noterErreur("demande", tache.originalRequest?.URL, e, depart)
        }
        attente.broadcast()
    }

    /** Attend un changement ; vrai si la demande a dépassé son temps. */
    private fun patienter() {
        if (limite == 0L) return attente.wait()
        val reste = (limite - System.nanoTime()) / 1e9
        if (reste <= 0 || !attente.waitUntilDate(NSDate.dateWithTimeIntervalSinceNow(reste))) throw SocketTimeoutException("timeout")
    }

    fun attendreReponse(): NSHTTPURLResponse = garder {
        while (reponse == null && !fini) patienter()
        reponse ?: throw erreur ?: IOException("réponse vide")
    }

    private fun suivant(): Boolean = garder {
        while (recus.isEmpty() && !fini) patienter()
        val m = recus.removeFirstOrNull()
        if (m == null) {
            erreur?.let { throw it }
            return false
        }
        morceau = m
        pos = 0
        enReserve -= m.size
        if (enPause && enReserve < PLEIN / 4) {
            enPause = false
            tache.resume()
        }
        true
    }

    override fun read(): Int {
        while (pos >= morceau.size) if (!suivant()) return -1
        return morceau[pos++].toInt() and 255
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (pos >= morceau.size) if (!suivant()) return -1
        val n = minOf(len, morceau.size - pos)
        morceau.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }

    fun abandonner() {
        val enCours = garder { !fini }
        if (enCours) tache.cancel()
    }

    override fun close() = abandonner()

    private companion object {
        const val PLEIN = 4L * 1024 * 1024

        /** Les erreurs d'Apple, sous les noms que l'appli connaît déjà. */
        fun traduire(e: NSError): IOException {
            val texte = "${e.localizedDescription} (${e.code})"
            if (e.domain != NSURLErrorDomain) return if (e.code == 28L) IOException("ENOSPC") else IOException(texte)
            return when (e.code) {
                -999L -> IOException("Canceled")
                -1001L -> SocketTimeoutException(texte)
                -1003L, -1006L, -1009L, -1020L -> UnknownHostException(texte)
                -1004L -> ConnectException(texte)
                -1005L, -1017L, -1011L -> SocketException(texte)
                -1022L, in -1206L..-1200L -> SSLException(texte)
                else -> IOException(texte)
            }
        }
    }
}

/** Réception de toutes les réponses. */
private class Facteur : NSObject(), NSURLSessionDataDelegateProtocol {
    private val verrou = Verrou()
    private val enCours = HashMap<ULong, Echange>()

    fun noter(t: NSURLSessionTask, e: Echange) = verrou.tenir { enCours[t.taskIdentifier] = e }
    private fun trouver(t: NSURLSessionTask): Echange? = verrou.tenir { enCours[t.taskIdentifier] }

    override fun URLSession(
        session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveResponse: NSURLResponse, completionHandler: (NSURLSessionResponseDisposition) -> Unit,
    ) {
        trouver(dataTask)?.reponseRecue(didReceiveResponse as? NSHTTPURLResponse)
        completionHandler(NSURLSessionResponseAllow)
    }

    override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) {
        trouver(dataTask)?.donneesRecues(didReceiveData.enOctets())
    }

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
        trouver(task)?.terminee(didCompleteWithError)
        verrou.tenir { enCours.remove(task.taskIdentifier) }
    }
}

/** Réglages communs : ni cookies, ni copies gardées par le système (l'appli a les siennes). */
internal fun reglagesReseau(parServeur: Int): NSURLSessionConfiguration = NSURLSessionConfiguration.ephemeralSessionConfiguration.apply {
    HTTPMaximumConnectionsPerHost = parServeur.toLong()
    HTTPShouldSetCookies = false
    HTTPCookieStorage = null
    URLCache = null
    requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
    timeoutIntervalForResource = 6 * 3600.0
}

private object Courrier {
    private val facteur = Facteur()
    private val session by lazy {
        NSURLSession.sessionWithConfiguration(reglagesReseau(8), facteur, NSOperationQueue().apply { maxConcurrentOperationCount = 1 })
    }

    fun envoyer(r: NSURLRequest, limite: Long): Echange {
        val e = Echange(limite)
        val t = session.dataTaskWithRequest(r)
        e.tache = t
        facteur.noter(t, e)
        t.resume()
        return e
    }
}
