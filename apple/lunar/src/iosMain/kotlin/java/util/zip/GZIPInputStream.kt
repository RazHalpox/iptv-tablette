@file:OptIn(ExperimentalForeignApi::class)

package java.util.zip

import java.io.IOException
import java.io.InputStream
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.free
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.inflateReset
import platform.zlib.z_stream

/** Décompresse un fichier « .gz » au fur et à mesure. */
class GZIPInputStream(private val source: InputStream, taille: Int = 64 * 1024) : InputStream() {
    private val z = nativeHeap.alloc<z_stream>()
    private val entree = ByteArray(taille)
    private var pos = 0
    private var fin = 0
    private var termine = false
    private var ferme = false

    init {
        z.zalloc = null
        z.zfree = null
        z.opaque = null
        z.next_in = null
        z.avail_in = 0u
        // 15 + 16 : format gzip
        if (inflateInit2_(z.ptr, 15 + 16, ZLIB_VERSION, sizeOf<z_stream>().toInt()) != Z_OK) throw IOException("décompression impossible")
    }

    private fun remplir(): Boolean {
        if (pos < fin) return true
        fin = source.read(entree, 0, entree.size).coerceAtLeast(0)
        pos = 0
        return fin > 0
    }

    override fun read(): Int {
        val un = ByteArray(1)
        return if (read(un, 0, 1) < 0) -1 else un[0].toInt() and 255
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (!termine) {
            if (!remplir()) return -1 // fichier coupé : on garde ce qui a été lu
            var ecrits = 0
            val r = entree.usePinned { e ->
                b.usePinned { s ->
                    z.next_in = e.addressOf(pos).reinterpret()
                    z.avail_in = (fin - pos).convert()
                    z.next_out = s.addressOf(off).reinterpret()
                    z.avail_out = len.convert()
                    val r = inflate(z.ptr, Z_NO_FLUSH)
                    pos = fin - z.avail_in.toInt()
                    ecrits = len - z.avail_out.toInt()
                    r
                }
            }
            when (r) {
                Z_STREAM_END -> {
                    // Certains guides sont faits de plusieurs morceaux compressés, mis bout à bout
                    if (remplir() && entree[pos] == 0x1F.toByte()) inflateReset(z.ptr) else termine = true
                }
                Z_OK, Z_BUF_ERROR -> Unit
                else -> throw IOException("fichier compressé abîmé")
            }
            if (ecrits > 0) return ecrits
        }
        return -1
    }

    override fun close() {
        if (!ferme) {
            ferme = true
            inflateEnd(z.ptr)
            nativeHeap.free(z)
        }
        source.close()
    }
}
