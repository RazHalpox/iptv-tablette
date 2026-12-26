package com.razhalpox.iptvtablette.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Copie compacte du catalogue déjà décodé. Relire ce fichier est bien plus rapide que redécoder
 * les listes JSON du fournisseur (plusieurs dizaines de Mo) à chaque démarrage, ce qui compte
 * beaucoup sur les boîtiers TV, moins puissants qu'une tablette.
 */
object CatalogStore {
    private const val MAGIC = 0x4E58_4303 // « NXC » + version 3 : listes en morceaux, relus en même temps
    private const val MAGIC_2 = 0x4E58_4302 // version 2, tout à la suite : relue encore une fois après la mise à jour de l'appli
    private const val PART = 15_000
    private const val CHANNELS = 0
    private const val MOVIES = 1
    private const val SERIES = 2

    /** Le catalogue enregistré, null s'il n'y en a pas ou s'il est illisible. */
    suspend fun read(file: File): Catalog? {
        if (file.length() == 0L) return null
        return try {
            withContext(Dispatchers.Default) { decode(withContext(Dispatchers.IO) { Chrono.step("fichier playlist") { file.readBytes() } }) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun write(file: File, cat: Catalog) {
        val tmp = File(file.path + ".part")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 256 * 1024)).use { encode(it, cat) }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            tmp.delete()
        }
    }

    /** Un morceau de liste : son genre, son nombre d'éléments et sa place dans le fichier. */
    private class Part(val kind: Int, val size: Int, val at: Int)

    private fun encode(o: DataOutputStream, c: Catalog) {
        o.writeInt(MAGIC)
        o.str(c.m3uEpgUrl)
        o.all(c.liveCategories) { category(it) }
        o.all(c.movieCategories) { category(it) }
        o.all(c.seriesCategories) { category(it) }
        val parts = ArrayList<Part>()
        fun <T> cut(kind: Int, list: List<T>, one: DataOutputStream.(T) -> Unit) = list.chunked(PART).forEach { part ->
            parts.add(Part(kind, part.size, o.size()))
            part.forEach { o.one(it) }
        }
        cut(CHANNELS, c.channels) { channel(it) }
        cut(MOVIES, c.movies) { movie(it) }
        cut(SERIES, c.series) { series(it) }
        // La table des morceaux est à la fin, et sa place dans les 4 derniers octets
        val table = o.size()
        o.all(parts) { writeInt(it.kind); writeInt(it.size); writeInt(it.at) }
        o.writeInt(table)
    }

    private suspend fun decode(b: ByteArray): Catalog? {
        val r = BinReader(b)
        val version = r.int()
        if (version != MAGIC && version != MAGIC_2) return null
        val epg = r.str()
        val liveCats = r.all { category() }
        val movieCats = r.all { category() }
        val seriesCats = r.all { category() }
        if (version == MAGIC_2) return Catalog(liveCats, r.all { channel() }, movieCats, r.all { movie() }, seriesCats, r.all { series() }, epg)
        r.pos = BinReader(b, b.size - 4).int()
        val parts = r.all { Part(int(), int(), int()) }
        return coroutineScope {
            fun <T> read(kind: Int, one: BinReader.() -> T): List<Deferred<List<T>>> = parts.filter { it.kind == kind }.map { p ->
                async { Chrono.step("lecture morceau ${p.kind}") { BinReader(b, p.at).many(p.size, one) } }
            }
            val channels = read(CHANNELS) { channel() }
            val movies = read(MOVIES) { movie() }
            val series = read(SERIES) { series() }
            Catalog(liveCats, channels.awaitAll().flatten(), movieCats, movies.awaitAll().flatten(), seriesCats, series.awaitAll().flatten(), epg)
        }
    }
}

// ---------- Format commun des fichiers relus au lancement (catalogue, accueil) ----------

internal fun DataOutputStream.str(s: String?) {
    if (s == null) {
        writeInt(-1)
        return
    }
    val b = s.toByteArray(Charsets.UTF_8)
    writeInt(b.size)
    write(b)
}

internal inline fun <T> DataOutputStream.all(list: List<T>, one: DataOutputStream.(T) -> Unit) {
    writeInt(list.size)
    for (e in list) one(e)
}

internal fun DataOutputStream.category(c: Category) { str(c.id); str(c.name) }

internal fun DataOutputStream.channel(ch: Channel) {
    str(ch.key); str(ch.streamId); writeInt(ch.num); str(ch.name); str(ch.logo)
    str(ch.categoryId); str(ch.epgId); str(ch.url); writeBoolean(ch.hasArchive); writeInt(ch.archiveDays)
}

internal fun DataOutputStream.movie(m: Movie) {
    str(m.key); str(m.streamId); str(m.name); str(m.poster); str(m.categoryId)
    str(m.rating); str(m.ext); str(m.url); writeLong(m.added); writeInt(m.tmdbId); writeInt(m.year)
}

internal fun DataOutputStream.series(s: Series) {
    str(s.key); str(s.seriesId); str(s.name); str(s.cover); str(s.categoryId)
    str(s.rating); str(s.plot); writeInt(s.tmdbId); writeLong(s.added); writeInt(s.year)
}

/** Relit un fichier chargé en entier en mémoire : valeur par valeur sur le disque, c'était plusieurs fois plus long. */
internal class BinReader(private val b: ByteArray, var pos: Int = 0) {
    fun int(): Int {
        val p = pos
        pos = p + 4
        return (b[p].toInt() shl 24) or ((b[p + 1].toInt() and 255) shl 16) or ((b[p + 2].toInt() and 255) shl 8) or (b[p + 3].toInt() and 255)
    }

    fun long(): Long = (int().toLong() shl 32) or (int().toLong() and 0xFFFF_FFFFL)

    fun bool(): Boolean = b[pos++].toInt() != 0

    /** Nombre d'éléments à lire à partir d'ici. Fichier abîmé : erreur, plutôt que de réserver une place démesurée. */
    fun checked(n: Int): Int = if (n in 0..b.size - pos) n else throw IOException("fichier abîmé")

    fun strOrNull(): String? {
        val n = int()
        if (n < 0) return null
        if (n == 0) return ""
        return String(b, pos, n, Charsets.UTF_8).also { pos += n }
    }

    fun str(): String = strOrNull().orEmpty()

    private val seen = arrayOfNulls<String>(3)
    private val seenAt = IntArray(3)
    private val seenSize = IntArray(3)

    /** Texte souvent identique d'une ligne à l'autre (catégorie, note, format) : le même est gardé, sans le recréer. */
    fun same(column: Int): String {
        val n = int()
        if (n <= 0) return ""
        val last = seen[column]
        if (last != null && seenSize[column] == n) {
            val at = seenAt[column]
            var i = 0
            while (i < n && b[at + i] == b[pos + i]) i++
            if (i == n) {
                pos += n
                return last
            }
        }
        seenAt[column] = pos
        seenSize[column] = n
        return String(b, pos, n, Charsets.UTF_8).also { seen[column] = it; pos += n }
    }

    inline fun <T> many(n: Int, one: BinReader.() -> T): List<T> {
        val out = ArrayList<T>(checked(n))
        repeat(n) { out.add(one()) }
        return out
    }

    inline fun <T> all(one: BinReader.() -> T): List<T> = many(int(), one)

    fun category() = Category(str(), str())

    fun channel() = Channel(
        key = str(), streamId = str(), num = int(), name = str(), logo = strOrNull(), categoryId = same(0), epgId = str(),
        url = str(), hasArchive = bool(), archiveDays = int(),
    )

    fun movie() = Movie(
        key = str(), streamId = str(), name = str(), poster = strOrNull(), categoryId = same(0), rating = same(1),
        ext = same(2), url = str(), added = long(), tmdbId = int(), year = int(),
    )

    fun series() = Series(
        key = str(), seriesId = str(), name = str(), cover = strOrNull(), categoryId = same(0), rating = same(1),
        plot = str(), tmdbId = int(), added = long(), year = int(),
    )
}
