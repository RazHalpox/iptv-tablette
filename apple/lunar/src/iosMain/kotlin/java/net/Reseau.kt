@file:OptIn(ExperimentalForeignApi::class)

package java.net

import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import kotlin.concurrent.Volatile
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.AF_INET
import platform.posix.EAGAIN
import platform.posix.IFF_LOOPBACK
import platform.posix.IFF_UP
import platform.posix.POLLIN
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_NOSIGPIPE
import platform.posix.SO_RCVTIMEO
import platform.posix.SO_REUSEADDR
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.errno
import platform.posix.listen
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.strerror
import platform.posix.timeval

open class SocketException(message: String? = null, cause: Throwable? = null) : IOException(message, cause)
class ConnectException(message: String? = null, cause: Throwable? = null) : SocketException(message, cause)
class NoRouteToHostException(message: String? = null) : SocketException(message)
class UnknownHostException(message: String? = null, cause: Throwable? = null) : IOException(message, cause)
class SocketTimeoutException(message: String? = null) : InterruptedIOException(message)

object URLEncoder {
    /** Texte prêt à être mis dans une adresse (« a b » → « a+b »). */
    fun encode(s: String, @Suppress("UNUSED_PARAMETER") codage: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 255).toChar()
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-_.*" -> append(c)
                c == ' ' -> append('+')
                else -> append('%').append((b.toInt() and 255).toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}

// ---------- Réseau de la maison ----------

open class InetAddress internal constructor(val hostAddress: String?)

class Inet4Address internal constructor(adresse: String) : InetAddress(adresse) {
    /** Adresse d'un réseau privé (192.168.x.x, 10.x.x.x, 172.16 à 172.31). */
    val isSiteLocalAddress: Boolean
        get() {
            val p = hostAddress.orEmpty().split('.').map { it.toIntOrNull() ?: -1 }
            return p.size == 4 && (p[0] == 10 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168))
        }
}

/** Carte réseau : Wi-Fi (« en0 »), câble… */
class NetworkInterface private constructor(val name: String, val isUp: Boolean, val isLoopback: Boolean, val inetAddresses: List<InetAddress>) {
    companion object {
        fun getNetworkInterfaces(): List<NetworkInterface> = memScoped {
            val tete = alloc<CPointerVar<ifaddrs>>()
            if (getifaddrs(tete.ptr) != 0) return emptyList()
            val out = ArrayList<NetworkInterface>()
            var p: CPointer<ifaddrs>? = tete.value
            while (p != null) {
                val a = p.pointed
                val adresse = a.ifa_addr
                if (adresse != null && adresse.pointed.sa_family.toInt() == AF_INET) {
                    val ip = adresse.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr // octets dans l'ordre du réseau
                    val texte = (0 until 4).joinToString(".") { ((ip shr (8 * it)) and 255u).toString() }
                    out.add(
                        NetworkInterface(
                            // Le Wi-Fi de l'iPhone passe en premier, comme « wlan » sur Android
                            a.ifa_name?.toKString().orEmpty().let { if (it == "en0") "wlan0" else it },
                            (a.ifa_flags.toInt() and IFF_UP) != 0, (a.ifa_flags.toInt() and IFF_LOOPBACK) != 0, listOf(Inet4Address(texte)),
                        ),
                    )
                }
                p = a.ifa_next
            }
            freeifaddrs(tete.value)
            out
        }
    }
}

/** Les listes de Java se parcourent avec « asSequence » : une liste ordinaire le permet déjà. */
class InetSocketAddress(internal val port: Int)

private fun souci(quoi: String) = SocketException("$quoi : ${strerror(errno)?.toKString()}")

private fun option(fd: Int, nom: Int) = memScoped {
    val oui = alloc<IntVar>()
    oui.value = 1
    setsockopt(fd, SOL_SOCKET, nom, oui.ptr, sizeOf<IntVar>().convert())
}

/** Attend les appareils qui se connectent à celui-ci. */
class ServerSocket {
    private val fd = socket(AF_INET, SOCK_STREAM, 0).also { if (it < 0) throw souci("socket") }
    @Volatile var isClosed = false
        private set

    var reuseAddress: Boolean = false
        set(v) {
            field = v
            if (v) option(fd, SO_REUSEADDR)
        }

    fun bind(adresse: InetSocketAddress) = memScoped {
        val a = alloc<sockaddr_in>()
        a.sin_len = sizeOf<sockaddr_in>().convert()
        a.sin_family = AF_INET.convert()
        a.sin_port = (((adresse.port and 255) shl 8) or (adresse.port shr 8)).toUShort() // ordre du réseau
        a.sin_addr.s_addr = 0u // toutes les cartes
        if (bind(fd, a.ptr.reinterpret(), sizeOf<sockaddr_in>().convert()) != 0 || listen(fd, 8) != 0) {
            val e = souci("bind")
            close()
            throw e
        }
    }

    /** Attend un appareil. L'attente est faite de courtes pauses : fermer l'écran y met fin aussitôt. */
    fun accept(): Socket = memScoped {
        val p = alloc<pollfd>()
        while (true) {
            if (isClosed) throw SocketException("fermé")
            p.fd = fd
            p.events = POLLIN.convert()
            p.revents = 0
            if (poll(p.ptr, 1u, 300) <= 0) continue
            if (isClosed) throw SocketException("fermé")
            val client = accept(fd, null, null)
            if (client >= 0) return Socket(client)
            throw souci("accept")
        }
        @Suppress("UNREACHABLE_CODE")
        error("")
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        close(fd)
    }
}

class Socket internal constructor(private val fd: Int) : java.io.Closeable {
    private var ferme = false

    init {
        option(fd, SO_NOSIGPIPE)
    }

    /** Attente la plus longue pour une lecture, en millisecondes. */
    var soTimeout: Int = 0
        set(v) {
            field = v
            memScoped {
                val t = alloc<timeval>()
                t.tv_sec = (v / 1000).convert()
                t.tv_usec = (v % 1000 * 1000).convert()
                setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, t.ptr, sizeOf<timeval>().convert())
            }
        }

    fun getInputStream(): InputStream = object : InputStream() {
        override fun read(): Int {
            val un = ByteArray(1)
            return if (read(un, 0, 1) < 0) -1 else un[0].toInt() and 255
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val n = b.usePinned { recv(fd, it.addressOf(off), len.convert(), 0).toInt() }
            if (n < 0) throw if (errno == EAGAIN) SocketTimeoutException("trop long") else souci("recv")
            return if (n == 0) -1 else n
        }
    }

    fun getOutputStream(): OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
        override fun write(b: ByteArray, off: Int, len: Int) {
            var fait = 0
            while (fait < len) {
                val n = b.usePinned { send(fd, it.addressOf(off + fait), (len - fait).convert(), 0).toInt() }
                if (n <= 0) throw souci("send")
                fait += n
            }
        }
    }

    override fun close() {
        if (ferme) return
        ferme = true
        close(fd)
    }
}
