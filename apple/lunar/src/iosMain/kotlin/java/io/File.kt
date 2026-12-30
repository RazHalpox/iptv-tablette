@file:OptIn(ExperimentalForeignApi::class)

package java.io

import com.razhalpox.iptvtablette.apple.jvm.Charset
import com.razhalpox.iptvtablette.apple.jvm.Charsets
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.NSNumber
import platform.posix.ENOSPC
import platform.posix.FILE
import platform.posix.S_IFDIR
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.closedir
import platform.posix.errno
import platform.posix.fclose
import platform.posix.ferror
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fwrite
import platform.posix.mkdir
import platform.posix.opendir
import platform.posix.readdir
import platform.posix.rename
import platform.posix.rmdir
import platform.posix.stat
import platform.posix.strerror
import platform.posix.unlink

private fun souci(quoi: String): String = if (errno == ENOSPC) "$quoi : ENOSPC (plus de place)" else "$quoi : ${strerror(errno)?.toKString()}"

class File(chemin: String) {
    constructor(parent: String?, enfant: String) : this(if (parent.isNullOrEmpty()) enfant else "$parent/$enfant")
    constructor(parent: File?, enfant: String) : this(parent?.path, enfant)

    val path: String = chemin.replace(Regex("/{2,}"), "/").let { if (it.length > 1) it.removeSuffix("/") else it }
    val name: String get() = path.substringAfterLast('/')
    val extension: String get() = name.substringAfterLast('.', "")
    val nameWithoutExtension: String get() = name.substringBeforeLast('.')
    val parent: String? get() = path.substringBeforeLast('/', "").ifEmpty { if (path.startsWith("/") && path.length > 1) "/" else null }
    val parentFile: File? get() = parent?.let { File(it) }
    val absolutePath: String get() = path
    val canonicalPath: String get() = path

    private fun <T> infos(f: (stat) -> T): T? = memScoped {
        val s = alloc<stat>()
        if (stat(path, s.ptr) == 0) f(s) else null
    }

    fun exists(): Boolean = infos { } != null
    val isDirectory: Boolean get() = infos { (it.st_mode.toInt() and S_IFMT.toInt()) == S_IFDIR.toInt() } == true
    val isFile: Boolean get() = infos { (it.st_mode.toInt() and S_IFMT.toInt()) == S_IFREG.toInt() } == true
    fun length(): Long = infos { it.st_size } ?: 0L
    fun lastModified(): Long = infos { it.st_mtimespec.tv_sec * 1000L + it.st_mtimespec.tv_nsec / 1_000_000L } ?: 0L
    fun canWrite(): Boolean = NSFileManager.defaultManager.isWritableFileAtPath(path)

    fun mkdir(): Boolean = mkdir(path, 0x1EDu) == 0 // droits 755
    fun mkdirs(): Boolean = NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null)
    fun createNewFile(): Boolean {
        if (exists()) return false
        FileOutputStream(this).close()
        return true
    }

    fun delete(): Boolean = unlink(path) == 0 || rmdir(path) == 0
    fun deleteRecursively(): Boolean = NSFileManager.defaultManager.removeItemAtPath(path, null)
    fun renameTo(dest: File): Boolean = rename(path, dest.path) == 0

    fun listFiles(): Array<File>? {
        val d = opendir(path) ?: return null
        val out = ArrayList<File>()
        while (true) {
            val e = readdir(d) ?: break
            val n = e.pointed.d_name.toKString()
            if (n != "." && n != "..") out.add(File(this, n))
        }
        closedir(d)
        return out.toTypedArray()
    }

    /** Place libre, comptée comme dans les réglages de l'iPhone. */
    val usableSpace: Long
        get() = (NSURL.fileURLWithPath(path).resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), null)
            ?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber)?.longLongValue ?: 0L

    fun inputStream(): InputStream = FileInputStream(this)
    fun outputStream(): OutputStream = FileOutputStream(this)
    fun bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = inputStream().bufferedReader(charset)

    fun readBytes(): ByteArray = FileInputStream(this).use { f ->
        val b = ByteArray(length().toInt())
        var lu = 0
        while (lu < b.size) {
            val n = f.read(b, lu, b.size - lu)
            if (n < 0) break
            lu += n
        }
        if (lu == b.size) b else b.copyOf(lu)
    }

    fun writeBytes(b: ByteArray) = FileOutputStream(this).use { it.write(b) }
    fun readText(charset: Charset = Charsets.UTF_8): String = charset.lire(readBytes())
    fun writeText(s: String, charset: Charset = Charsets.UTF_8) = writeBytes(charset.ecrire(s))

    fun copyTo(cible: File, overwrite: Boolean = false): File {
        if (!overwrite && cible.exists()) throw IOException("${cible.name} existe déjà")
        inputStream().use { i -> cible.outputStream().use { o -> i.copyTo(o) } }
        return cible
    }

    override fun toString() = path
    override fun equals(other: Any?) = other is File && other.path == path
    override fun hashCode() = path.hashCode()
}

class FileInputStream(private val fichier: File) : InputStream() {
    constructor(chemin: String) : this(File(chemin))

    private var f: CPointer<FILE>? = fopen(fichier.path, "rb") ?: throw FileNotFoundException(souci(fichier.name))

    override fun read(): Int {
        val un = ByteArray(1)
        return if (read(un, 0, 1) < 0) -1 else un[0].toInt() and 255
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val source = f ?: throw IOException("fichier fermé")
        val n = b.usePinned { fread(it.addressOf(off), 1u, len.convert(), source).toInt() }
        if (n == 0 && ferror(source) != 0) throw IOException(souci(fichier.name))
        return if (n == 0) -1 else n
    }

    override fun close() {
        f?.let { fclose(it) }
        f = null
    }
}

class FileOutputStream(private val fichier: File, ajouter: Boolean = false) : OutputStream() {
    constructor(chemin: String) : this(File(chemin))

    private var f: CPointer<FILE>? = fopen(fichier.path, if (ajouter) "ab" else "wb") ?: throw IOException(souci(fichier.name))

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len == 0) return
        val sortie = f ?: throw IOException("fichier fermé")
        val n = b.usePinned { fwrite(it.addressOf(off), 1u, len.convert(), sortie).toInt() }
        if (n < len) throw IOException(souci(fichier.name))
    }

    override fun flush() {
        f?.let { if (platform.posix.fflush(it) != 0) throw IOException(souci(fichier.name)) }
    }

    override fun close() {
        val sortie = f ?: return
        f = null
        if (fclose(sortie) != 0) throw IOException(souci(fichier.name))
    }
}
