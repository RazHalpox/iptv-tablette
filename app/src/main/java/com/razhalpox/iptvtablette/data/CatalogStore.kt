package com.razhalpox.iptvtablette.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Copie compacte du catalogue déjà décodé. Relire ce fichier est bien plus rapide que redécoder
 * les listes JSON du fournisseur (plusieurs dizaines de Mo) à chaque démarrage, ce qui compte
 * beaucoup sur les boîtiers TV, moins puissants qu'une tablette.
 */
object CatalogStore {
    private const val MAGIC = 0x4E58_4302 // « NXC » + version 2 (année et date d'ajout des séries)

    /** Le catalogue enregistré, s'il est plus récent que toutes ses sources ; null sinon (ou s'il est illisible). */
    fun readIfFresh(file: File, sources: List<File>): Catalog? {
        if (!file.exists() || file.length() == 0L) return null
        val newest = sources.maxOfOrNull { it.lastModified() } ?: 0L
        if (file.lastModified() < newest) return null
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(file), 256 * 1024)).use { read(it) }
        } catch (e: Exception) {
            null
        }
    }

    fun write(file: File, cat: Catalog) {
        val tmp = File(file.path + ".part")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 256 * 1024)).use { write(it, cat) }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            tmp.delete()
        }
    }

    // ---------- écriture ----------

    private fun write(o: DataOutputStream, c: Catalog) {
        o.writeInt(MAGIC)
        o.str(c.m3uEpgUrl)
        o.cats(c.liveCategories)
        o.cats(c.movieCategories)
        o.cats(c.seriesCategories)
        o.writeInt(c.channels.size)
        for (ch in c.channels) {
            o.str(ch.key); o.str(ch.streamId); o.writeInt(ch.num); o.str(ch.name); o.str(ch.logo)
            o.str(ch.categoryId); o.str(ch.epgId); o.str(ch.url); o.writeBoolean(ch.hasArchive); o.writeInt(ch.archiveDays)
        }
        o.writeInt(c.movies.size)
        for (m in c.movies) {
            o.str(m.key); o.str(m.streamId); o.str(m.name); o.str(m.poster); o.str(m.categoryId)
            o.str(m.rating); o.str(m.ext); o.str(m.url); o.writeLong(m.added); o.writeInt(m.tmdbId); o.writeInt(m.year)
        }
        o.writeInt(c.series.size)
        for (s in c.series) {
            o.str(s.key); o.str(s.seriesId); o.str(s.name); o.str(s.cover); o.str(s.categoryId)
            o.str(s.rating); o.str(s.plot); o.writeInt(s.tmdbId); o.writeLong(s.added); o.writeInt(s.year)
        }
    }

    private fun DataOutputStream.cats(list: List<Category>) {
        writeInt(list.size)
        for (c in list) { str(c.id); str(c.name) }
    }

    private fun DataOutputStream.str(s: String?) {
        if (s == null) {
            writeInt(-1)
            return
        }
        val b = s.toByteArray(Charsets.UTF_8)
        writeInt(b.size)
        write(b)
    }

    // ---------- lecture ----------

    private fun read(i: DataInputStream): Catalog? {
        if (i.readInt() != MAGIC) return null
        val epg = i.s().orEmpty()
        val liveCats = i.cats()
        val movieCats = i.cats()
        val seriesCats = i.cats()
        val nCh = i.readInt()
        val channels = ArrayList<Channel>(nCh)
        repeat(nCh) {
            channels.add(
                Channel(
                    key = i.s().orEmpty(), streamId = i.s().orEmpty(), num = i.readInt(), name = i.s().orEmpty(),
                    logo = i.s(), categoryId = i.s().orEmpty(), epgId = i.s().orEmpty(), url = i.s().orEmpty(),
                    hasArchive = i.readBoolean(), archiveDays = i.readInt(),
                )
            )
        }
        val nMv = i.readInt()
        val movies = ArrayList<Movie>(nMv)
        repeat(nMv) {
            movies.add(
                Movie(
                    key = i.s().orEmpty(), streamId = i.s().orEmpty(), name = i.s().orEmpty(), poster = i.s(),
                    categoryId = i.s().orEmpty(), rating = i.s().orEmpty(), ext = i.s().orEmpty(), url = i.s().orEmpty(),
                    added = i.readLong(), tmdbId = i.readInt(), year = i.readInt(),
                )
            )
        }
        val nSe = i.readInt()
        val series = ArrayList<Series>(nSe)
        repeat(nSe) {
            series.add(
                Series(
                    key = i.s().orEmpty(), seriesId = i.s().orEmpty(), name = i.s().orEmpty(), cover = i.s(),
                    categoryId = i.s().orEmpty(), rating = i.s().orEmpty(), plot = i.s().orEmpty(), tmdbId = i.readInt(),
                    added = i.readLong(), year = i.readInt(),
                )
            )
        }
        return Catalog(liveCats, channels, movieCats, movies, seriesCats, series, epg)
    }

    private fun DataInputStream.cats(): List<Category> {
        val n = readInt()
        val out = ArrayList<Category>(n)
        repeat(n) { out.add(Category(s().orEmpty(), s().orEmpty())) }
        return out
    }

    private fun DataInputStream.s(): String? {
        val n = readInt()
        if (n < 0) return null
        val b = ByteArray(n)
        readFully(b)
        return String(b, Charsets.UTF_8)
    }
}
