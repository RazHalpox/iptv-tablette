package java.io

import com.razhalpox.iptvtablette.apple.jvm.Charset
import com.razhalpox.iptvtablette.apple.jvm.Charsets

open class IOException(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    constructor(cause: Throwable?) : this(cause?.toString(), cause)
}
class EOFException(message: String? = null) : IOException(message)
class FileNotFoundException(message: String? = null) : IOException(message)
open class InterruptedIOException(message: String? = null) : IOException(message)

interface Closeable : AutoCloseable {
    override fun close()
}

// ---------- Lecture ----------

abstract class InputStream : Closeable {
    /** Un octet (0 à 255), -1 à la fin. */
    abstract fun read(): Int
    open fun read(b: ByteArray): Int = read(b, 0, b.size)

    /** Lit au plus [len] octets, au moins un ; -1 à la fin. */
    open fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val premier = read()
        if (premier < 0) return -1
        b[off] = premier.toByte()
        var n = 1
        while (n < len) {
            val x = read()
            if (x < 0) break
            b[off + n++] = x.toByte()
        }
        return n
    }

    open fun skip(n: Long): Long {
        val poubelle = ByteArray(minOf(n, 8192L).toInt().coerceAtLeast(1))
        var reste = n
        while (reste > 0) {
            val lus = read(poubelle, 0, minOf(reste, poubelle.size.toLong()).toInt())
            if (lus < 0) break
            reste -= lus
        }
        return n - reste
    }

    open fun mark(readlimit: Int) = Unit
    open fun reset(): Unit = throw IOException("retour en arrière impossible")
    override fun close() = Unit

    fun readBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        copyTo(out)
        return out.toByteArray()
    }

    fun copyTo(out: OutputStream, bufferSize: Int = 64 * 1024): Long {
        val b = ByteArray(bufferSize)
        var total = 0L
        while (true) {
            val n = read(b)
            if (n < 0) return total
            out.write(b, 0, n)
            total += n
        }
    }

    fun bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = BufferedReader(InputStreamReader(this, charset))
}

class ByteArrayInputStream(private val b: ByteArray) : InputStream() {
    private var pos = 0
    override fun read(): Int = if (pos < b.size) b[pos++].toInt() and 255 else -1
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (pos >= this.b.size) return -1
        val n = minOf(len, this.b.size - pos)
        this.b.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }
}

/** Lit par gros morceaux, et sait revenir au dernier [mark]. */
class BufferedInputStream(private val source: InputStream, taille: Int = 8192) : InputStream() {
    private var buf = ByteArray(taille.coerceAtLeast(16))
    private var pos = 0
    private var fin = 0
    private var marque = -1

    private fun remplir(): Boolean {
        if (marque < 0) {
            pos = 0
            fin = 0
        } else if (fin == buf.size) {
            if (marque > 0) { // ce qui précède la marque ne sert plus
                buf.copyInto(buf, 0, marque, fin)
                pos -= marque
                fin -= marque
                marque = 0
            } else buf = buf.copyOf(buf.size * 2)
        }
        val n = source.read(buf, fin, buf.size - fin)
        if (n <= 0) return false
        fin += n
        return true
    }

    override fun read(): Int {
        if (pos >= fin && !remplir()) return -1
        return buf[pos++].toInt() and 255
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (pos >= fin) {
            if (len >= buf.size && marque < 0) return source.read(b, off, len) // assez gros pour se passer de réserve
            if (!remplir()) return -1
        }
        val n = minOf(len, fin - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }

    override fun mark(readlimit: Int) { marque = pos }
    override fun reset() {
        if (marque < 0) throw IOException("aucune marque")
        pos = marque
        marque = -1
    }

    override fun close() = source.close()
}

/** Relit ce qu'a écrit [DataOutputStream]. */
class DataInputStream(private val source: InputStream) : InputStream() {
    private var petit = ByteArray(256)

    private fun prendre(n: Int): ByteArray {
        if (petit.size < n) petit = ByteArray(n)
        readFully(petit, 0, n)
        return petit
    }

    fun readFully(b: ByteArray, off: Int = 0, len: Int = b.size) {
        var lu = 0
        while (lu < len) {
            val n = source.read(b, off + lu, len - lu)
            if (n < 0) throw EOFException("fin du fichier")
            lu += n
        }
    }

    override fun read(): Int = source.read()
    override fun read(b: ByteArray, off: Int, len: Int): Int = source.read(b, off, len)
    override fun close() = source.close()

    fun readInt(): Int = prendre(4).let { b ->
        (b[0].toInt() shl 24) or ((b[1].toInt() and 255) shl 16) or ((b[2].toInt() and 255) shl 8) or (b[3].toInt() and 255)
    }

    fun readLong(): Long = prendre(8).let { b ->
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (b[i].toLong() and 255)
        v
    }

    fun readDouble(): Double = Double.fromBits(readLong())

    fun readBoolean(): Boolean = read().also { if (it < 0) throw EOFException("fin du fichier") } != 0

    fun readUTF(): String {
        val n = prendre(2).let { b -> ((b[0].toInt() and 255) shl 8) or (b[1].toInt() and 255) }
        return if (n == 0) "" else prendre(n).decodeToString(0, n)
    }
}

// ---------- Écriture ----------

abstract class OutputStream : Closeable {
    abstract fun write(b: Int)
    open fun write(b: ByteArray) = write(b, 0, b.size)
    open fun write(b: ByteArray, off: Int, len: Int) {
        for (i in off until off + len) write(b[i].toInt())
    }
    open fun flush() = Unit
    override fun close() = Unit
}

class ByteArrayOutputStream(taille: Int = 1024) : OutputStream() {
    private var b = ByteArray(taille.coerceAtLeast(16))
    private var n = 0

    private fun place(plus: Int) {
        if (n + plus > b.size) b = b.copyOf(maxOf(b.size * 2, n + plus))
    }

    override fun write(b: Int) {
        place(1)
        this.b[n++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        place(len)
        b.copyInto(this.b, n, off, off + len)
        n += len
    }

    fun size() = n
    fun toByteArray(): ByteArray = b.copyOf(n)
}

class BufferedOutputStream(private val sortie: OutputStream, taille: Int = 8192) : OutputStream() {
    private val buf = ByteArray(taille)
    private var n = 0

    private fun vider() {
        if (n > 0) sortie.write(buf, 0, n)
        n = 0
    }

    override fun write(b: Int) {
        if (n == buf.size) vider()
        buf[n++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len >= buf.size) {
            vider()
            sortie.write(b, off, len)
            return
        }
        if (n + len > buf.size) vider()
        b.copyInto(buf, n, off, off + len)
        n += len
    }

    override fun flush() {
        vider()
        sortie.flush()
    }

    override fun close() {
        try {
            flush()
        } finally {
            sortie.close()
        }
    }
}

class DataOutputStream(private val sortie: OutputStream) : OutputStream() {
    private val petit = ByteArray(8)
    private var ecrits = 0

    /** Nombre d'octets écrits. */
    fun size() = ecrits

    override fun write(b: Int) {
        sortie.write(b)
        ecrits++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        sortie.write(b, off, len)
        ecrits += len
    }

    fun writeInt(v: Int) {
        for (i in 0 until 4) petit[i] = (v shr (24 - 8 * i)).toByte()
        write(petit, 0, 4)
    }

    fun writeLong(v: Long) {
        for (i in 0 until 8) petit[i] = (v shr (56 - 8 * i)).toByte()
        write(petit, 0, 8)
    }

    fun writeBoolean(v: Boolean) = write(if (v) 1 else 0)
    fun writeDouble(v: Double) = writeLong(v.toRawBits())

    /** Texte court : sa longueur sur deux octets, puis ses lettres. */
    fun writeUTF(s: String) {
        val b = s.encodeToByteArray()
        if (b.size > 65535) throw IOException("texte trop long : ${b.size} octets")
        petit[0] = (b.size shr 8).toByte()
        petit[1] = b.size.toByte()
        write(petit, 0, 2)
        write(b, 0, b.size)
    }

    override fun flush() = sortie.flush()
    override fun close() = sortie.close()
}

// ---------- Texte ----------

abstract class Reader : Closeable {
    /** Lit au plus [len] lettres, au moins une ; -1 à la fin. */
    abstract fun read(b: CharArray, off: Int, len: Int): Int
    fun read(b: CharArray): Int = read(b, 0, b.size)

    fun read(): Int {
        val un = CharArray(1)
        return if (read(un, 0, 1) < 0) -1 else un[0].code
    }

    override fun close() = Unit

    fun readText(): String {
        val s = StringBuilder()
        val b = CharArray(8192)
        while (true) {
            val n = read(b)
            if (n < 0) return s.toString()
            s.appendRange(b, 0, n)
        }
    }
}

class StringReader(private val s: String) : Reader() {
    private var pos = 0
    override fun read(b: CharArray, off: Int, len: Int): Int {
        if (pos >= s.length) return -1
        val n = minOf(len, s.length - pos)
        for (i in 0 until n) b[off + i] = s[pos + i]
        pos += n
        return n
    }
}

/** Décode des octets en lettres, au fur et à mesure. */
class InputStreamReader(private val source: InputStream, private val charset: Charset = Charsets.UTF_8) : Reader() {
    private val buf = ByteArray(16 * 1024)
    private var pos = 0
    private var fin = 0
    private var enAttente = 0 // seconde moitié d'un caractère codé sur deux « char »
    private var debut = true

    private fun octet(): Int {
        if (pos >= fin) {
            fin = source.read(buf, 0, buf.size).coerceAtLeast(0)
            pos = 0
            if (fin == 0) return -1
        }
        return buf[pos++].toInt() and 255
    }

    /** Suite d'un caractère de plusieurs octets, -1 si elle manque (l'octet lu est alors remis à sa place). */
    private fun suite(): Int {
        val x = octet()
        if (x < 0) return -1
        if (x and 0xC0 == 0x80) return x and 0x3F
        pos--
        return -1
    }

    private fun lettre(b: Int): Int {
        val n = when {
            b in 0xC2..0xDF -> 1
            b in 0xE0..0xEF -> 2
            b in 0xF0..0xF4 -> 3
            else -> return INCONNU
        }
        var c = b and (0x3F shr n)
        repeat(n) {
            val x = suite()
            if (x < 0) return INCONNU
            c = (c shl 6) or x
        }
        return c
    }

    override fun read(b: CharArray, off: Int, len: Int): Int {
        var n = 0
        while (n < len) {
            if (enAttente != 0) {
                b[off + n++] = enAttente.toChar()
                enAttente = 0
                continue
            }
            // On rend ce qu'on a plutôt que d'attendre la suite
            if (pos >= fin && n > 0) break
            val x = octet()
            if (x < 0) break
            if (x < 128 || charset == Charsets.ISO_8859_1) {
                b[off + n++] = x.toChar()
                continue
            }
            val c = lettre(x)
            if (c == 0xFEFF && debut && n == 0) { debut = false; continue }
            if (c >= 0x10000) {
                b[off + n++] = (0xD800 + ((c - 0x10000) shr 10)).toChar()
                enAttente = 0xDC00 + ((c - 0x10000) and 0x3FF)
            } else b[off + n++] = c.toChar()
        }
        if (n > 0) debut = false
        return if (n == 0 && len > 0) -1 else n
    }

    override fun close() = source.close()

    private companion object {
        const val INCONNU = 0xFFFD
    }
}

class BufferedReader(private val source: Reader) : Reader() {
    private val buf = CharArray(16 * 1024)
    private var pos = 0
    private var fin = 0

    private fun remplir(): Boolean {
        fin = source.read(buf, 0, buf.size).coerceAtLeast(0)
        pos = 0
        return fin > 0
    }

    override fun read(b: CharArray, off: Int, len: Int): Int {
        if (pos >= fin && !remplir()) return -1
        val n = minOf(len, fin - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }

    fun readLine(): String? {
        var s: StringBuilder? = null
        while (true) {
            if (pos >= fin && !remplir()) return s?.toString()?.removeSuffix("\r")
            var i = pos
            while (i < fin && buf[i] != '\n') i++
            if (i < fin) {
                val ligne = if (s == null) buf.concatToString(pos, i) else s.appendRange(buf, pos, i).toString()
                pos = i + 1
                return ligne.removeSuffix("\r")
            }
            s = (s ?: StringBuilder()).appendRange(buf, pos, fin)
            pos = fin
        }
    }

    /** Toutes les lignes, lues une à une. */
    fun <T> useLines(f: (Sequence<String>) -> T): T = use { f(generateSequence { readLine() }) }

    override fun close() = source.close()
}
