package com.razhalpox.iptvtablette.data

import org.json.JSONObject

data class PlaylistConfig(
    val type: String,            // "xtream" ou "m3u"
    val name: String = "",
    val server: String = "",
    val user: String = "",
    val pass: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val userAgent: String = "",
    /** Deuxième guide TV, pour les chaînes absentes du premier. */
    val epgUrl2: String = "",
) {
    val isXtream get() = type == "xtream"

    fun toJson(): String = JSONObject()
        .put("type", type).put("name", name).put("server", server).put("user", user).put("pass", pass)
        .put("m3uUrl", m3uUrl).put("epgUrl", epgUrl).put("userAgent", userAgent).put("epgUrl2", epgUrl2)
        .toString()

    /** Identifiant stable pour nommer les fichiers de cache. */
    fun displayName(): String = name.ifBlank {
        if (isXtream) server.substringAfter("://").substringBefore('/').substringBefore(':') else "Playlist M3U"
    }

    fun cacheId(): String = (type + server + user + m3uUrl).hashCode().toUInt().toString(16)

    companion object {
        fun fromJson(s: String?): PlaylistConfig? {
            if (s.isNullOrBlank()) return null
            return try {
                fromObject(JSONObject(s))
            } catch (e: Exception) {
                null
            }
        }

        fun fromObject(o: JSONObject): PlaylistConfig? {
            return try {
                PlaylistConfig(
                    type = o.optString("type", "xtream"),
                    name = o.optString("name"),
                    server = o.optString("server"),
                    user = o.optString("user"),
                    pass = o.optString("pass"),
                    m3uUrl = o.optString("m3uUrl"),
                    epgUrl = o.optString("epgUrl"),
                    userAgent = o.optString("userAgent"),
                    epgUrl2 = o.optString("epgUrl2"),
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

data class AccountInfo(
    val status: String = "",
    val expiration: Long = 0L,      // millisecondes, 0 = illimité / inconnu
    val maxConnections: String = "",
    val activeConnections: String = "",
    val serverTimezone: String = "",
)

data class Category(val id: String, val name: String)

data class Channel(
    val key: String,
    val streamId: String,
    val num: Int,
    val name: String,
    val logo: String?,
    val categoryId: String,
    val epgId: String,
    val url: String,            // vide pour Xtream (URL construite à la volée)
    val hasArchive: Boolean,
    val archiveDays: Int,
    /** Nom donné par le fournisseur ([name] peut avoir été changé dans l'appli). */
    val rawName: String = name,
)

data class Movie(
    val key: String,
    val streamId: String,
    val name: String,
    val poster: String?,
    val categoryId: String,
    val rating: String,
    val ext: String,
    val url: String,
    val added: Long,
    val tmdbId: Int = 0,
    val year: Int = 0,
)

data class Series(
    val key: String,
    val seriesId: String,
    val name: String,
    val cover: String?,
    val categoryId: String,
    val rating: String,
    val plot: String,
    val tmdbId: Int = 0,
    val added: Long = 0L,   // dernière mise à jour chez le fournisseur (secondes)
    val year: Int = 0,
)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val ext: String,
    val plot: String,
    val image: String?,
    val duration: String,
)

data class MovieInfo(
    val plot: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val releaseDate: String = "",
    val duration: String = "",
    val rating: String = "",
    val poster: String? = null,
    val backdrop: String? = null,
)

data class SeriesInfo(
    val plot: String = "",
    val genre: String = "",
    val cast: String = "",
    val releaseDate: String = "",
    val rating: String = "",
    val cover: String? = null,
    val backdrop: String? = null,
    val seasons: Map<Int, List<Episode>> = emptyMap(),
)

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val desc: String,
)

/** Ce que le lecteur doit jouer. */
sealed class PlayRequest {
    /** [guide] : ouvrir directement le guide TV (touche Guide), la chaîne tournant en petit. */
    data class Live(val channels: List<Channel>, val index: Int, val guide: Boolean = false) : PlayRequest()
    data class Vod(
        val title: String,
        val subtitle: String,
        val url: String,
        val resumeKey: String,
        val image: String? = null,      // pour la rangée « Reprendre la lecture »
        val parentKey: String = "",     // clé du film ou de la série
        val replay: Replay? = null,     // émission à revoir : on s'y déplace en la redemandant au serveur
    ) : PlayRequest()
}

/**
 * Émission passée (ou en cours, reprise depuis le début) d'une chaîne. Le serveur l'envoie d'un trait, à partir de l'heure
 * demandée et à la minute près : pour s'y déplacer, on redemande la suite à partir d'une autre minute. [start] tombe donc
 * toujours sur une minute entière.
 */
data class Replay(val channel: Channel, val start: Long, val stop: Long) {
    val durationMs: Long get() = stop - start
}

/** Vidéo considérée comme vue : moins de 2 minutes restantes (ou moins de 10 % pour une vidéo courte). */
fun isFinished(positionMs: Long, durationMs: Long): Boolean =
    durationMs > 0 && durationMs - positionMs < minOf(120_000L, durationMs / 10)

/** Un film ou un épisode commencé, pour la rangée « Reprendre la lecture » de l'accueil. */
data class ContinueItem(
    val key: String,
    val playlistId: String,
    val title: String,
    val subtitle: String,
    val image: String?,
    val url: String,
    val parentKey: String,
    val position: Long,
    val duration: Long,
    val updated: Long,
) {
    val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    fun toJson(): JSONObject = JSONObject()
        .put("key", key).put("pl", playlistId).put("title", title).put("sub", subtitle).put("img", image ?: "")
        .put("url", url).put("parent", parentKey).put("pos", position).put("dur", duration).put("upd", updated)

    companion object {
        fun fromJson(o: JSONObject) = ContinueItem(
            key = o.optString("key"), playlistId = o.optString("pl"), title = o.optString("title"),
            subtitle = o.optString("sub"), image = o.optString("img").ifBlank { null }, url = o.optString("url"),
            parentKey = o.optString("parent"), position = o.optLong("pos"), duration = o.optLong("dur"),
            updated = o.optLong("upd"),
        )
    }
}

/** Un film ou une série regardé, pour « Historique ». [time] : 0 si la date n'est pas connue. [episode] : le dernier lancé (« S2 É7 »). */
data class Watched(val key: String, val time: Long, val episode: String = "") {
    val isMovie: Boolean get() = key.startsWith("movie:")

    fun toLine(): String = "$time|$episode|$key"

    companion object {
        fun fromLine(line: String): Watched? {
            val p = line.split('|', limit = 3)
            return if (p.size == 3 && p[2].isNotEmpty()) Watched(p[2], p[0].toLongOrNull() ?: 0L, p[1]) else null
        }
    }
}

/** Apparence des sous-titres choisie par l'utilisateur. */
data class SubtitleStyle(
    val size: Int = 1,          // 0 petit, 1 normal, 2 grand, 3 très grand, 4 énorme
    val background: Int = 0,    // 0 aucun, 1 transparent, 2 noir
    val color: Int = 0,         // 0 blanc, 1 jaune, 2 cyan
    val edge: Int = 0,          // 0 contour noir, 1 ombre, 2 aucun
    val bold: Boolean = true,
    val raised: Boolean = false,
)
