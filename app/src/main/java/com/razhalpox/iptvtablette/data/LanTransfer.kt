package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * Passage des réglages d'un appareil à un autre sur le même réseau (box, Wi-Fi), sans passer par internet.
 * L'appareil qui reçoit affiche un code de 7 chiffres : la fin de son adresse, puis 4 chiffres tirés au hasard.
 */
object LanTransfer {
    const val PORT = 8977
    private const val MAX_BYTES = 8 * 1024 * 1024

    /** Adresse de cet appareil sur le réseau de la maison (câble d'abord, puis Wi-Fi). */
    fun localAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback && listOf("tun", "ppp", "rmnet", "ccmni", "dummy").none { p -> it.name.startsWith(p) } }
            .flatMap { n -> n.inetAddresses.asSequence().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.map { n.name to it.hostAddress.orEmpty() } }
            .sortedBy { (name, _) -> if (name.startsWith("eth")) 0 else if (name.startsWith("wlan")) 1 else 2 }
            .firstOrNull()?.second
    } catch (_: Exception) {
        null
    }

    /** Envoie [text] à l'appareil qui affiche [code]. En cas d'échec, l'erreur dit quoi vérifier. */
    suspend fun send(code: String, text: String) = withContext(Dispatchers.IO) {
        val digits = code.filter { it.isDigit() }
        if (digits.length != 7) throw IOException("Le code a 7 chiffres.")
        val me = localAddress() ?: throw IOException("Cet appareil n'est pas relié au réseau de la maison.")
        val host = me.substringBeforeLast('.') + "." + digits.take(3).toInt()
        val client = Net.client.newBuilder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
        val request = Request.Builder().url("http://$host:$PORT/${digits.drop(3)}").post(text.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        val status = try {
            client.newCall(request).execute().use { it.code }
        } catch (_: IOException) {
            throw IOException("Appareil introuvable. Vérifie que les deux sont sur la même box, et que l'autre affiche toujours le code.")
        }
        if (status == 403) throw IOException("Ce n'est pas le bon code.")
        if (status != 200) throw IOException("L'autre appareil n'a pas pu recevoir la sauvegarde.")
    }

    /** Attend une sauvegarde tant que la fenêtre est ouverte. [code] est null si l'appareil n'est relié à aucun réseau. */
    class Receiver(scope: CoroutineScope, private val onReceived: (String) -> Unit) {
        private val pin = "%04d".format(SecureRandom().nextInt(10_000))
        private val server: ServerSocket? = try {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
        } catch (_: IOException) {
            null
        }
        val code: String? = if (server == null) null else localAddress()?.let { "%03d".format(it.substringAfterLast('.').toInt()) + " " + pin }
        private var wrong = 0

        private val job: Job = scope.launch(Dispatchers.IO) {
            val s = server ?: return@launch
            while (!s.isClosed) {
                val client = try { s.accept() } catch (_: IOException) { break }
                val text = try { client.use { receive(it) } } catch (_: Exception) { null }
                if (text != null) {
                    withContext(Dispatchers.Main) { onReceived(text) }
                    break
                }
                if (wrong >= 5) break // quelqu'un essaie des codes au hasard : on n'écoute plus
            }
            close()
        }

        private fun receive(c: Socket): String? {
            c.soTimeout = 15_000
            val input = BufferedInputStream(c.getInputStream())
            fun line(): String {
                val b = StringBuilder()
                while (b.length < 4096) {
                    val x = input.read()
                    if (x < 0 || x == '\n'.code) break
                    if (x != '\r'.code) b.append(x.toChar())
                }
                return b.toString()
            }
            fun answer(status: String) = c.getOutputStream().run {
                write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                flush()
            }
            val first = line().split(' ')
            var length = 0
            while (true) {
                val h = line()
                if (h.isEmpty()) break
                if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toIntOrNull() ?: 0
            }
            if (first.getOrNull(1) != "/$pin") {
                wrong++
                answer("403 Forbidden")
                return null
            }
            if (first[0] != "POST" || length <= 0 || length > MAX_BYTES) {
                answer("400 Bad Request")
                return null
            }
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(body, read, length - read)
                if (n < 0) return null
                read += n
            }
            answer("200 OK")
            return String(body, Charsets.UTF_8)
        }

        fun close() {
            try { server?.close() } catch (_: IOException) { }
            job.cancel()
        }
    }
}
