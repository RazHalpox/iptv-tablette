package com.razhalpox.iptvtablette.data

import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream

/** Un film ou une série recommandé par TMDB et disponible chez le fournisseur. */
data class RecEntry(val t: TrendItem, val movie: Movie?, val series: Series?) {
    val key: String get() = movie?.key ?: series?.key.orEmpty()
}

/** Une rangée de recommandations de l'accueil. */
data class RecRow(val id: String, val title: String, val entries: List<RecEntry>)

/** Les rangées de l'accueil tirées de la playlist. */
data class HomeLists(
    /** Films à la une quand TMDB ne répond pas. */
    val hero: List<Movie>,
    val news: List<Movie>,
    val topRated: List<Movie>,
    val favMovies: List<Movie>,
    val favSeries: List<Series>,
    val favChannels: List<Channel>,
    val recentChannels: List<Channel>,
    val movieCats: List<Pair<Category, List<Movie>>>,
    val seriesCats: List<Pair<Category, List<Series>>>,
)

/** Ce dont dépendent les recommandations de l'accueil : tant que rien n'a changé, il n'y a rien à recalculer. */
data class HomeBasis(
    /** Dates de la playlist, des tendances et des listes de TMDB. */
    val playlist: Long,
    val trends: Long,
    val lists: Long,
    /** Catégories masquées ou verrouillées. */
    val hidden: Int,
    /** Dernières vidéos regardées (« Parce que tu as regardé… »). */
    val watched: String,
)

/** L'accueil tel qu'il était affiché. */
data class SavedHome(
    val basis: HomeBasis?,
    val trendMovies: List<Pair<TrendItem, Movie>>,
    val trendSeries: List<Pair<TrendItem, Series>>,
    val recRows: List<RecRow>,
    val becauseRows: List<RecRow>,
    val lists: HomeLists,
)

/**
 * L'accueil enregistré en entier, avec tout ce qu'il faut pour le dessiner : à l'ouverture, il s'affiche aussitôt,
 * sans attendre ni le fournisseur ni la lecture de la playlist, qui le mettent à jour ensuite.
 */
object HomeStore {
    private const val MAGIC = 0x4E58_4801 // « NXH » + version 1

    fun save(file: File, h: SavedHome) {
        val tmp = File(file.path + ".part")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 64 * 1024)).use { write(it, h) }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (_: Exception) {
            tmp.delete()
        }
    }

    /** Null s'il n'y en a pas, ou s'il est illisible. */
    fun load(file: File): SavedHome? = try {
        if (file.length() == 0L) null else Chrono.step("lecture accueil") { read(BinReader(file.readBytes())) }
    } catch (_: Exception) {
        null
    }

    private fun write(o: DataOutputStream, h: SavedHome) {
        o.writeInt(MAGIC)
        o.writeBoolean(h.basis != null)
        h.basis?.let { o.writeLong(it.playlist); o.writeLong(it.trends); o.writeLong(it.lists); o.writeInt(it.hidden); o.str(it.watched) }
        o.all(h.trendMovies) { (t, m) -> trend(t); movie(m) }
        o.all(h.trendSeries) { (t, s) -> trend(t); series(s) }
        for (rows in listOf(h.recRows, h.becauseRows)) o.all(rows) { r ->
            str(r.id); str(r.title)
            all(r.entries) { e ->
                trend(e.t)
                writeBoolean(e.movie != null)
                if (e.movie != null) movie(e.movie) else series(e.series!!)
            }
        }
        val l = h.lists
        for (films in listOf(l.hero, l.news, l.topRated, l.favMovies)) o.all(films) { movie(it) }
        o.all(l.favSeries) { series(it) }
        // Nom choisi dans l'appli, et celui du fournisseur
        for (chans in listOf(l.favChannels, l.recentChannels)) o.all(chans) { channel(it); str(it.rawName) }
        o.all(l.movieCats) { (c, films) -> category(c); all(films) { movie(it) } }
        o.all(l.seriesCats) { (c, list) -> category(c); all(list) { series(it) } }
    }

    private fun read(r: BinReader): SavedHome? {
        if (r.int() != MAGIC) return null
        fun rows() = r.all { RecRow(str(), str(), all { val t = trend(); if (bool()) RecEntry(t, movie(), null) else RecEntry(t, null, series()) }) }
        fun films() = r.all { movie() }
        fun chans() = r.all { channel().let { c -> c.copy(rawName = str()) } }
        return SavedHome(
            basis = if (r.bool()) HomeBasis(r.long(), r.long(), r.long(), r.int(), r.str()) else null,
            trendMovies = r.all { trend() to movie() },
            trendSeries = r.all { trend() to series() },
            recRows = rows(),
            becauseRows = rows(),
            lists = HomeLists(
                hero = films(), news = films(), topRated = films(), favMovies = films(),
                favSeries = r.all { series() },
                favChannels = chans(), recentChannels = chans(),
                movieCats = r.all { category() to all { movie() } },
                seriesCats = r.all { category() to all { series() } },
            ),
        )
    }

    private fun DataOutputStream.trend(t: TrendItem) {
        writeInt(t.tmdbId); writeBoolean(t.isTv); str(t.title); str(t.originalTitle); str(t.year)
        str(t.overview); str(t.backdrop); str(t.poster); writeDouble(t.rating)
    }

    private fun BinReader.trend() = TrendItem(
        tmdbId = int(), isTv = bool(), title = str(), originalTitle = str(), year = str(),
        overview = str(), backdrop = strOrNull(), poster = strOrNull(), rating = Double.fromBits(long()),
    )
}
