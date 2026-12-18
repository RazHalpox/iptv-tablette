package com.razhalpox.iptvtablette.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Un film ou un épisode téléchargé (ou en cours) pour être regardé sans réseau. */
data class DownloadItem(
    val dmId: Long,          // numéro du téléchargement chez Android
    val key: String,         // clé de reprise : clé du film, ou « ep:<id> » pour un épisode
    val title: String,       // film, ou nom de la série
    val subtitle: String,    // vide pour un film, « Saison 1 · Épisode 2 · … » pour un épisode
    val image: String?,
    val parentKey: String,   // film ou série
    val fileName: String,
    val added: Long,
)

/** État d'un téléchargement, lu auprès d'Android. */
data class DownloadState(
    val status: Int,         // DownloadManager.STATUS_*, ou -1 si introuvable
    val reason: Int,
    val done: Long,
    val total: Long,
) {
    val finished get() = status == DownloadManager.STATUS_SUCCESSFUL
    val failed get() = status == DownloadManager.STATUS_FAILED
    val progress get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

    /** Texte affiché sous le titre. */
    fun label(): String = when (status) {
        DownloadManager.STATUS_SUCCESSFUL -> "Prêt à regarder · ${sizeText(total.takeIf { it > 0 } ?: done)}"
        DownloadManager.STATUS_RUNNING -> if (total > 0) "Téléchargement ${(progress * 100).toInt()} % · ${sizeText(done)} / ${sizeText(total)}" else "Téléchargement · ${sizeText(done)}"
        DownloadManager.STATUS_PENDING -> "En attente…"
        DownloadManager.STATUS_PAUSED -> when (reason) {
            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "En attente du Wi-Fi"
            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "En attente du réseau"
            DownloadManager.PAUSED_WAITING_TO_RETRY -> "Coupure, nouvel essai dans un instant"
            else -> "En pause"
        } + if (done > 0) " · ${sizeText(done)}" + (if (total > 0) " / ${sizeText(total)}" else "") else ""
        DownloadManager.STATUS_FAILED -> when (reason) {
            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Échec : plus assez de place"
            DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Échec : mémoire introuvable"
            in 400..599 -> "Échec : refusé par le fournisseur (erreur $reason)"
            else -> "Échec du téléchargement"
        }
        else -> "Introuvable"
    }

    companion object {
        fun sizeText(b: Long): String = when {
            b >= 1_000_000_000L -> String.format(java.util.Locale.FRANCE, "%.1f Go", b / 1e9)
            b >= 1_000_000L -> String.format(java.util.Locale.FRANCE, "%.0f Mo", b / 1e6)
            else -> String.format(java.util.Locale.FRANCE, "%.0f Ko", b / 1e3)
        }
    }
}

/**
 * Téléchargements de films et d'épisodes, confiés au gestionnaire de téléchargements d'Android :
 * ils continuent en arrière-plan (notification), reprennent tout seuls après une coupure et
 * attendent le Wi-Fi si on l'a demandé. Les fichiers vont dans la mémoire de l'appareil, dans le
 * dossier de Nexora (aucune autorisation nécessaire ; ils sont effacés si on désinstalle l'appli).
 */
class Downloader(private val context: Context) {
    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val sp = context.getSharedPreferences("telechargements", Context.MODE_PRIVATE)

    /** Télécharger uniquement en Wi-Fi (oui par défaut). */
    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi", true)
        set(v) = sp.edit().putBoolean("wifi", v).apply()

    val folder: File get() = context.getExternalFilesDir(DIR) ?: File(context.filesDir, DIR)

    fun load(): List<DownloadItem> = try {
        val a = JSONArray(sp.getString("liste", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            DownloadItem(
                o.getLong("id"), o.getString("key"), o.getString("title"), o.optString("sub"),
                o.optString("img").ifBlank { null }, o.optString("parent"), o.getString("file"), o.optLong("added"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<DownloadItem>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.dmId).put("key", it.key).put("title", it.title).put("sub", it.subtitle)
                    .put("img", it.image ?: "").put("parent", it.parentKey).put("file", it.fileName).put("added", it.added)
            )
        }
        sp.edit().putString("liste", a.toString()).apply()
    }

    /** Lance un téléchargement. [ext] : extension du fichier chez le fournisseur (mkv, mp4…). */
    fun start(
        url: String, userAgent: String, wifiOnly: Boolean,
        key: String, title: String, subtitle: String, image: String?, parentKey: String, ext: String,
    ): DownloadItem {
        val clean = (title + if (subtitle.isNotBlank()) " - $subtitle" else "")
            .replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        val fileName = "$clean - ${key.hashCode().toUInt().toString(16)}.${ext.ifBlank { "mp4" }.lowercase()}"
        File(folder, fileName).delete() // reste d'un essai précédent
        val req = DownloadManager.Request(Uri.parse(url))
            .addRequestHeader("User-Agent", userAgent)
            .setTitle(if (subtitle.isNotBlank()) "$title · $subtitle" else title)
            .setDescription("Nexora · téléchargement pour regarder sans réseau")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, DIR, fileName)
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
        val id = dm.enqueue(req)
        return DownloadItem(id, key, title, subtitle, image, parentKey, fileName, System.currentTimeMillis())
    }

    fun states(items: List<DownloadItem>): Map<Long, DownloadState> {
        if (items.isEmpty()) return emptyMap()
        val out = HashMap<Long, DownloadState>()
        try {
            dm.query(DownloadManager.Query().setFilterById(*items.map { it.dmId }.toLongArray()))?.use { c ->
                val iId = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                val iSt = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                val iRe = c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                val iDone = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val iTot = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (c.moveToNext()) {
                    out[c.getLong(iId)] = DownloadState(c.getInt(iSt), c.getInt(iRe), c.getLong(iDone), c.getLong(iTot))
                }
            }
        } catch (_: Exception) {
        }
        // Android a oublié le téléchargement mais le fichier est là : il est prêt
        for (it in items) if (it.dmId !in out) {
            val f = file(it)
            out[it.dmId] = if (f.length() > 0) DownloadState(DownloadManager.STATUS_SUCCESSFUL, 0, f.length(), f.length())
            else DownloadState(-1, 0, 0, 0)
        }
        return out
    }

    fun file(item: DownloadItem) = File(folder, item.fileName)

    /** Annule (si en cours) et efface le fichier. */
    fun remove(item: DownloadItem) {
        try { dm.remove(item.dmId) } catch (_: Exception) { }
        file(item).delete()
    }

    /** Place libre dans la mémoire où vont les téléchargements. */
    fun freeSpace(): Long = try { folder.usableSpace } catch (_: Exception) { 0L }

    companion object {
        const val DIR = "Telechargements"
    }
}
