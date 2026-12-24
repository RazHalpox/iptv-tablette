package com.razhalpox.iptvtablette.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Enregistre une chaîne dans un fichier, du début à la fin prévus. Le flux est copié tel quel (aucune perte de
 * qualité, presque rien à calculer). Si la connexion est coupée, il se reconnecte et continue dans le même fichier.
 */
class Recorder(private val context: Context, private val id: String) {
    private val client = Net.client.newBuilder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    @Volatile private var call: Call? = null
    private var userAgent = DEFAULT_USER_AGENT
    private var written = 0L
    private var lastShown = 0L
    private var lastSaved = 0L
    private var lastSegment = -1L       // HLS : dernier morceau enregistré, gardé d'une reconnexion à l'autre
    private var dir: File? = null

    private fun now() = System.currentTimeMillis()
    private fun over(): Boolean = Recordings.get(id).let { it == null || now() >= it.stop }

    suspend fun run() = coroutineScope {
        val r = Recordings.get(id) ?: return@coroutineScope
        val prefs = Prefs(context)
        val config = prefs.playlists.firstOrNull { it.cacheId() == r.playlistId }
        if (config == null) {
            fail("La playlist de cette chaîne n'est plus dans l'appli.")
            return@coroutineScope
        }
        userAgent = config.userAgent.ifBlank { DEFAULT_USER_AGENT }
        val file = r.path.takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.parentFile?.exists() == true } ?: newFile(r)
        dir = file.parentFile
        written = file.length()
        Recordings.update(id) { it.copy(state = Recording.State.RUNNING, path = file.path, began = if (it.began == 0L) now() else it.began) }
        Recordings.planNext(r)

        // Xtream : certaines chaînes ne marchent qu'en HLS. On commence par le format qui marche déjà pour elle
        val repo = Repository(context)
        val urls = if (r.url.isNotEmpty()) listOf(r.url)
        else listOf("ts", "m3u8").sortedByDescending { it == (if ((r.channelKey in prefs.altFormatChannels) == (prefs.liveFormat == "ts")) "m3u8" else "ts") }
            .map { repo.liveUrl(config, r.streamId, it) }

        // L'arrêt demandé doit être immédiat, même si le serveur n'envoie plus rien
        val watch = launch { while (!over()) delay(500); call?.cancel() }
        var turn = 0
        var silent = 0
        var note = ""
        try {
            FileOutputStream(file, true).use { out ->
                while (!over()) {
                    ensureActive()
                    val before = written
                    try {
                        fetch(urls[turn % urls.size], out)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Unsupported) {
                        note = e.message.orEmpty()
                        break
                    } catch (e: Exception) {
                        if (over()) break
                        note = friendlyNetError(e, "La connexion a été coupée.")
                    }
                    if (over()) break
                    if ((dir?.usableSpace ?: 0L) < MIN_FREE) {
                        note = "Arrêté : il n'y a plus assez de place."
                        break
                    }
                    if (written == before) { turn++; silent++ } else silent = 0
                    val waiting = if (written == 0L && note.isNotEmpty()) note else ""
                    Recordings.update(id, keep = false) { it.copy(note = waiting) }
                    delay((1000L + 2000L * silent).coerceAtMost(15_000L))
                }
            }
        } catch (e: IOException) {
            note = "Impossible d'écrire le fichier : la clé USB a peut-être été retirée."
        } finally {
            watch.cancel()
        }
        finish(file, note)
    }

    private fun finish(file: File, note: String) {
        if (Recordings.get(id) == null) { // supprimé pendant l'enregistrement
            file.delete()
            return
        }
        if (written == 0L) {
            file.delete()
            fail(note.ifEmpty { "Le serveur n'a rien envoyé." })
            return
        }
        val full = note.startsWith("Arrêté") || note.startsWith("Impossible")
        Recordings.update(id) {
            it.copy(state = Recording.State.DONE, size = written, ended = minOf(now(), it.stop), note = if (full) note else "")
        }
    }

    private fun fail(why: String) = Recordings.update(id) { it.copy(state = Recording.State.FAILED, note = why, path = "", ended = now()) }

    private fun newFile(r: Recording): File {
        val folder = RecordingPlace.current(context).dir.apply { mkdirs() }
        val day = DateTimeFormatter.ofPattern("yyyy-MM-dd HH'h'mm").format(Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()))
        val name = "${r.channelName} - ${r.title}".replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").replace(Regex("\\s+"), " ").trim().take(90)
        return generateSequence(1) { it + 1 }.map { n -> File(folder, "$name - $day${if (n > 1) " ($n)" else ""}.ts") }.first { !it.exists() }
    }

    // ---------- Réception ----------

    private class Unsupported(message: String) : IOException(message)

    private fun open(url: HttpUrl): okhttp3.Response {
        val c = client.newCall(Request.Builder().url(url).header("User-Agent", userAgent).build())
        call = c
        val resp = c.execute()
        if (!resp.isSuccessful) {
            resp.close()
            throw IOException(httpMessage(resp.code))
        }
        return resp
    }

    private suspend fun fetch(url: String, out: FileOutputStream) {
        open(url.toHttpUrl()).use { resp ->
            val input = BufferedInputStream(resp.body?.byteStream() ?: return, 64 * 1024)
            input.mark(16)
            val head = ByteArray(7)
            var n = 0
            while (n < head.size) { val k = input.read(head, n, head.size - n); if (k < 0) break; n += k }
            input.reset()
            if (String(head, 0, n) == "#EXTM3U") hls(resp.request.url, input.readBytes().decodeToString(), out)
            else copy(input, out, packets = n > 0 && head[0] == 0x47.toByte())
        }
    }

    /** Flux continu (MPEG-TS). [packets] : paquets de 188 octets ; on ne laisse pas un paquet coupé en deux au milieu du fichier. */
    private fun copy(input: InputStream, out: FileOutputStream, packets: Boolean) {
        val buf = ByteArray(64 * 1024)
        var got = 0L
        try {
            while (!over()) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                got += n
                progress(n)
            }
        } finally {
            val extra = got % 188
            if (packets && extra > 0) {
                out.channel.truncate(out.channel.size() - extra)
                written -= extra
            }
        }
    }

    private fun progress(bytes: Int) {
        written += bytes
        val t = now()
        if (t - lastShown < 2_000) return
        lastShown = t
        val keep = t - lastSaved > 60_000
        if (keep) lastSaved = t
        Recordings.update(id, keep) { it.copy(size = written, note = "") }
        if ((dir?.usableSpace ?: Long.MAX_VALUE) < MIN_FREE) throw IOException("Plus assez de place.")
    }

    // ---------- HLS : une liste de petits morceaux, relue en boucle ----------

    private class Segment(val seq: Long, val url: HttpUrl, val key: HttpUrl?, val iv: ByteArray?, val header: HttpUrl?)

    private suspend fun hls(first: HttpUrl, firstText: String, out: FileOutputStream) {
        var url = first
        var text = firstText
        if ("#EXT-X-STREAM-INF" in text) {
            url = bestVariant(url, text) ?: throw IOException("Flux illisible.")
            text = open(url).use { it.body?.string().orEmpty() }
        }
        var header: HttpUrl? = null
        val keys = HashMap<HttpUrl, ByteArray>()
        while (!over()) {
            val segments = segments(url, text)
            // Le serveur a recommencé à compter : on repart avec lui
            if (segments.isNotEmpty() && segments.last().seq < lastSegment) lastSegment = -1
            val fresh = if (lastSegment < 0) segments.takeLast(3) else segments.filter { it.seq > lastSegment }
            for (s in fresh) {
                if (over()) return
                if (s.header != null && s.header != header) {
                    write(bytes(s.header), out)
                    header = s.header
                }
                var data = bytes(s.url)
                if (s.key != null) {
                    val key = keys.getOrPut(s.key) { bytes(s.key) }
                    val iv = s.iv ?: ByteArray(16).also { b -> for (i in 0 until 8) b[15 - i] = (s.seq shr (8 * i)).toByte() }
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                    data = cipher.doFinal(data)
                }
                write(data, out)
                lastSegment = s.seq
            }
            if ("#EXT-X-ENDLIST" in text) return
            val target = Regex("#EXT-X-TARGETDURATION:(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 6L
            delay((target * 500).coerceIn(1_000, 5_000))
            text = open(url).use { it.body?.string().orEmpty() }
        }
    }

    private fun bytes(url: HttpUrl): ByteArray = open(url).use { it.body?.bytes() ?: ByteArray(0) }

    private fun write(data: ByteArray, out: FileOutputStream) {
        out.write(data)
        progress(data.size)
    }

    /** La meilleure qualité proposée. */
    private fun bestVariant(base: HttpUrl, text: String): HttpUrl? {
        val lines = text.lines()
        return lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.mapNotNull { i ->
            val rate = Regex("[:,]BANDWIDTH=(\\d+)").find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.let { base.resolve(it.trim()) }?.let { rate to it }
        }.maxByOrNull { it.first }?.second
    }

    private fun segments(base: HttpUrl, text: String): List<Segment> {
        fun attr(line: String, name: String) = Regex("[:,]$name=(?:\"([^\"]*)\"|([^,]*))").find(line)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        var seq = 0L
        var key: HttpUrl? = null
        var iv: ByteArray? = null
        var header: HttpUrl? = null
        val list = ArrayList<Segment>()
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            when {
                l.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> seq = l.substringAfter(':').trim().toLongOrNull() ?: 0L
                l.startsWith("#EXT-X-KEY:") -> when (attr(l, "METHOD")) {
                    "NONE" -> { key = null; iv = null }
                    "AES-128" -> {
                        key = attr(l, "URI")?.let { base.resolve(it) }
                        iv = attr(l, "IV")?.removePrefix("0x")?.removePrefix("0X")?.takeIf { it.length == 32 }?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()
                    }
                    else -> throw Unsupported("Cette chaîne est protégée : elle ne peut pas être enregistrée.")
                }
                l.startsWith("#EXT-X-MAP:") -> header = attr(l, "URI")?.let { base.resolve(it) }
                l.isNotEmpty() && !l.startsWith("#") -> {
                    base.resolve(l)?.let { list.add(Segment(seq, it, key, iv, header)) }
                    seq++
                }
            }
        }
        return list
    }

    private companion object {
        /** Place à laisser libre sur l'appareil. */
        const val MIN_FREE = 300L * 1024 * 1024
    }
}
