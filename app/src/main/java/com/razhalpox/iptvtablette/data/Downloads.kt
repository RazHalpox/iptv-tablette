package com.razhalpox.iptvtablette.data

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Un film ou un épisode téléchargé (ou en cours) pour être regardé sans réseau. */
data class DownloadItem(
    val dmId: Long,          // identifiant du téléchargement
    val key: String,         // clé de reprise : clé du film, ou « ep:<id> » pour un épisode
    val title: String,       // film, ou nom de la série
    val subtitle: String,    // vide pour un film, « Saison 1 · Épisode 2 · … » pour un épisode
    val image: String?,
    val parentKey: String,   // film ou série
    val fileName: String,
    val added: Long,
    val url: String = "",
    val userAgent: String = "",
)

/** État d'un téléchargement (mêmes codes que le gestionnaire d'Android, plus la pause manuelle). */
data class DownloadState(
    val status: Int,
    val reason: Int,
    val done: Long,
    val total: Long,
) {
    val finished get() = status == DownloadManager.STATUS_SUCCESSFUL
    val failed get() = status == DownloadManager.STATUS_FAILED
    val pausedByUser get() = status == DownloadManager.STATUS_PAUSED && reason == REASON_MANUAL
    /** En cours ou en attente de pouvoir continuer (pas fini, pas en échec, pas mis en pause par toi). */
    val active get() = !finished && !failed && !pausedByUser && status != -1
    val progress get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

    /** Texte affiché sous le titre. */
    fun label(): String = when (status) {
        DownloadManager.STATUS_SUCCESSFUL -> "Prêt à regarder · ${sizeText(total.takeIf { it > 0 } ?: done)}"
        DownloadManager.STATUS_RUNNING -> if (total > 0) "Téléchargement ${(progress * 100).toInt()} % · ${sizeText(done)} / ${sizeText(total)}" else "Téléchargement · ${sizeText(done)}"
        DownloadManager.STATUS_PENDING -> "En file d'attente" + sizePart()
        DownloadManager.STATUS_PAUSED -> when (reason) {
            REASON_MANUAL -> "En pause"
            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "En attente du Wi-Fi"
            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "En attente du réseau"
            DownloadManager.PAUSED_WAITING_TO_RETRY -> "Coupure, nouvel essai dans un instant"
            else -> "En pause"
        } + sizePart()
        DownloadManager.STATUS_FAILED -> when (reason) {
            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Échec : plus assez de place"
            REASON_RESTART -> "À relancer (appuie sur ↻)"
            in 400..599 -> "Échec : refusé par le fournisseur (erreur $reason)"
            else -> "Échec du téléchargement"
        }
        else -> "Introuvable"
    }

    private fun sizePart() = if (done > 0) " · ${sizeText(done)}" + (if (total > 0) " / ${sizeText(total)}" else "") else ""

    companion object {
        const val REASON_MANUAL = 100
        const val REASON_RESTART = 101

        fun sizeText(b: Long): String = when {
            b >= 1_000_000_000L -> String.format(java.util.Locale.FRANCE, "%.1f Go", b / 1e9)
            b >= 1_000_000L -> String.format(java.util.Locale.FRANCE, "%.0f Mo", b / 1e6)
            else -> String.format(java.util.Locale.FRANCE, "%.0f Ko", b / 1e3)
        }
    }
}

/**
 * Moteur de téléchargement de Nexora : un fichier à la fois (plus sûr avec les fournisseurs IPTV
 * qui limitent les connexions), reprise exacte après coupure (requête « Range »), attente du Wi-Fi
 * si demandé, pause / reprise à la demande. Il tourne dans le service au premier plan
 * [DownloadKeepAliveService], qui garde l'appareil éveillé même écran verrouillé.
 * Les fichiers vont dans la mémoire de l'appareil, dans le dossier de Nexora.
 */
object DownloadEngine {
    const val DIR = "Telechargements"
    private lateinit var app: Context
    private val sp by lazy { app.getSharedPreferences("telechargements", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val states = MutableStateFlow<Map<Long, DownloadState>>(emptyMap())

    /** Statut enregistré de chaque téléchargement (statut, raison, taille totale). */
    private val meta = ConcurrentHashMap<Long, Triple<Int, Int, Long>>()
    private var worker: Job? = null
    @Volatile private var currentId = -1L
    @Volatile private var currentCall: Call? = null

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        items.value = loadItems()
        loadMeta()
        migrate()
        publish()
    }

    val folder: File get() = app.getExternalFilesDir(DIR) ?: File(app.filesDir, DIR)
    fun file(item: DownloadItem) = File(folder, item.fileName)
    private fun part(item: DownloadItem) = File(folder, item.fileName + ".part")

    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi", true)
        set(v) {
            sp.edit().putBoolean("wifi", v).apply()
            kick()
        }

    fun freeSpace(): Long = try { folder.usableSpace } catch (_: Exception) { 0L }

    // ---------- Actions ----------

    fun add(url: String, userAgent: String, key: String, title: String, subtitle: String, image: String?, parentKey: String, ext: String): DownloadItem? {
        if (items.value.any { it.key == key }) return null
        val clean = (title + if (subtitle.isNotBlank()) " - $subtitle" else "")
            .replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        val fileName = "$clean - ${key.hashCode().toUInt().toString(16)}.${ext.ifBlank { "mp4" }.lowercase()}"
        val id = System.currentTimeMillis() * 10 + (items.value.size % 10)
        val item = DownloadItem(id, key, title, subtitle, image, parentKey, fileName, System.currentTimeMillis(), url, userAgent)
        file(item).delete(); part(item).delete()
        items.value = items.value + item
        saveItems()
        setMeta(id, DownloadManager.STATUS_PENDING, 0, 0)
        publish()
        kick()
        return item
    }

    fun pause(item: DownloadItem) {
        val m = meta[item.dmId] ?: return
        setMeta(item.dmId, DownloadManager.STATUS_PAUSED, DownloadState.REASON_MANUAL, m.third)
        if (currentId == item.dmId) currentCall?.cancel()
        publish()
    }

    fun resume(item: DownloadItem) {
        val m = meta[item.dmId]
        setMeta(item.dmId, DownloadManager.STATUS_PENDING, 0, m?.third ?: 0)
        publish()
        kick()
    }

    /** Relance un téléchargement en échec (en reprenant là où il s'était arrêté si possible). */
    fun retry(item: DownloadItem, newUrl: String?, userAgent: String?) {
        var it = item
        if (newUrl != null && item.url != newUrl) {
            it = item.copy(url = newUrl, userAgent = userAgent ?: item.userAgent)
            items.value = items.value.map { x -> if (x.dmId == item.dmId) it else x }
            saveItems()
        }
        if (it.url.isBlank()) return
        resume(it)
    }

    fun remove(item: DownloadItem) {
        if (currentId == item.dmId) currentCall?.cancel()
        items.value = items.value.filter { it.dmId != item.dmId }
        meta.remove(item.dmId)
        saveItems(); saveMeta()
        // laisse le temps au téléchargement en cours de lâcher le fichier
        scope.launch { delay(600); file(item).delete(); part(item).delete() }
        publish()
    }

    /** Vrai tant qu'il reste quelque chose à télécharger. */
    fun busy(): Boolean = items.value.any { val m = meta[it.dmId]; m != null && isQueued(m.first, m.second) }

    private fun isQueued(status: Int, reason: Int) =
        status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING ||
            (status == DownloadManager.STATUS_PAUSED && reason != DownloadState.REASON_MANUAL)

    /** Démarre le moteur (et la garde écran verrouillé) s'il y a du travail. */
    fun kick() {
        if (!::app.isInitialized || !busy()) return
        DownloadKeepAliveService.start(app)
        if (worker?.isActive == true) return
        worker = scope.launch { loop() }
    }

    // ---------- Boucle de téléchargement ----------

    private suspend fun loop() {
        var failures = 0
        while (scope.isActive) {
            val next = items.value.firstOrNull { val m = meta[it.dmId]; m != null && isQueued(m.first, m.second) } ?: break
            val total = meta[next.dmId]?.third ?: 0L
            if (!online()) { markAllWaiting(DownloadManager.PAUSED_WAITING_FOR_NETWORK); delay(4000); continue }
            if (wifiOnly && metered()) { markAllWaiting(DownloadManager.PAUSED_QUEUED_FOR_WIFI); delay(4000); continue }
            if (next.url.isBlank()) { setMeta(next.dmId, DownloadManager.STATUS_FAILED, DownloadState.REASON_RESTART, total); publish(); continue }
            when (download(next)) {
                Result.DONE, Result.STOPPED, Result.REFUSED -> failures = 0
                Result.NETWORK -> {
                    failures++
                    val t = meta[next.dmId]?.third ?: 0
                    if (failures >= 12) {
                        setMeta(next.dmId, DownloadManager.STATUS_FAILED, 0, t); failures = 0
                    } else {
                        setMeta(next.dmId, DownloadManager.STATUS_PAUSED, DownloadManager.PAUSED_WAITING_TO_RETRY, t)
                        publish()
                        delay(minOf(30_000L, 3000L * failures))
                    }
                }
            }
        }
        publish()
    }

    private enum class Result { DONE, STOPPED, NETWORK, REFUSED }

    private fun download(item: DownloadItem): Result {
        val p = part(item)
        folder.mkdirs()
        var start = if (p.exists()) p.length() else 0L
        val req = Request.Builder().url(item.url)
            .header("User-Agent", item.userAgent.ifBlank { "Mozilla/5.0" })
            .apply { if (start > 0) header("Range", "bytes=$start-") }
            .build()
        val call = client.newCall(req)
        currentCall = call
        currentId = item.dmId
        try {
            call.execute().use { resp ->
                if (resp.code == 416 && start > 0) return finish(item, p) // déjà tout reçu
                if (!resp.isSuccessful) {
                    setMeta(item.dmId, DownloadManager.STATUS_FAILED, resp.code, meta[item.dmId]?.third ?: 0)
                    publish()
                    return Result.REFUSED
                }
                val append = resp.code == 206 && start > 0
                if (!append) start = 0
                val len = resp.body?.contentLength() ?: -1
                val total = if (len > 0) start + len else (meta[item.dmId]?.third ?: 0)
                if (total > 0 && total - start > freeSpace() - 50_000_000L) {
                    setMeta(item.dmId, DownloadManager.STATUS_FAILED, DownloadManager.ERROR_INSUFFICIENT_SPACE, total)
                    publish()
                    return Result.REFUSED
                }
                // pause ou suppression demandée pendant la connexion
                val st = meta[item.dmId]?.first ?: return Result.STOPPED
                if (st != DownloadManager.STATUS_PENDING && st != DownloadManager.STATUS_PAUSED && st != DownloadManager.STATUS_RUNNING) return Result.STOPPED
                if (st == DownloadManager.STATUS_PAUSED && meta[item.dmId]?.second == DownloadState.REASON_MANUAL) return Result.STOPPED
                setMeta(item.dmId, DownloadManager.STATUS_RUNNING, 0, total)
                publish()
                val input = resp.body!!.byteStream()
                FileOutputStream(p, append).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var last = System.currentTimeMillis()
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        val now = System.currentTimeMillis()
                        if (now - last > 700) { last = now; publish() }
                        if (meta[item.dmId]?.first != DownloadManager.STATUS_RUNNING) return Result.STOPPED // pause ou suppression
                    }
                }
                if (total > 0 && p.length() < total) return Result.NETWORK // coupé avant la fin
                return finish(item, p)
            }
        } catch (e: IOException) {
            // annulé (pause, suppression) ou coupure réseau
            val m = meta[item.dmId] ?: return Result.STOPPED
            return if (m.first == DownloadManager.STATUS_RUNNING || m.first == DownloadManager.STATUS_PENDING) Result.NETWORK else Result.STOPPED
        } catch (e: Exception) {
            if (meta[item.dmId] != null) {
                setMeta(item.dmId, DownloadManager.STATUS_FAILED, 0, meta[item.dmId]?.third ?: 0)
                publish()
            }
            return Result.REFUSED
        } finally {
            currentCall = null
            currentId = -1
        }
    }

    private fun finish(item: DownloadItem, p: File): Result {
        val f = file(item)
        f.delete()
        if (!p.renameTo(f)) {
            p.copyTo(f, overwrite = true)
            p.delete()
        }
        setMeta(item.dmId, DownloadManager.STATUS_SUCCESSFUL, 0, f.length())
        publish()
        return Result.DONE
    }

    private fun markAllWaiting(reason: Int) {
        for (it in items.value) {
            val m = meta[it.dmId] ?: continue
            if (isQueued(m.first, m.second)) meta[it.dmId] = Triple(DownloadManager.STATUS_PAUSED, reason, m.third)
        }
        saveMeta()
        publish()
    }

    // ---------- État partagé ----------

    fun publish() {
        if (!::app.isInitialized) return
        val out = HashMap<Long, DownloadState>()
        for (it in items.value) {
            val m = meta[it.dmId] ?: Triple(-1, 0, 0L)
            val done = if (m.first == DownloadManager.STATUS_SUCCESSFUL) file(it).length() else part(it).length()
            out[it.dmId] = DownloadState(m.first, m.second, done, m.third)
        }
        states.value = out
    }

    private fun online(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun metered(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    // ---------- Enregistrement ----------

    private fun setMeta(id: Long, status: Int, reason: Int, total: Long) {
        meta[id] = Triple(status, reason, total)
        saveMeta()
    }

    private fun loadItems(): List<DownloadItem> = try {
        val a = JSONArray(sp.getString("liste", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            DownloadItem(
                o.getLong("id"), o.getString("key"), o.getString("title"), o.optString("sub"),
                o.optString("img").ifBlank { null }, o.optString("parent"), o.getString("file"), o.optLong("added"),
                o.optString("url"), o.optString("ua"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun saveItems() {
        val a = JSONArray()
        items.value.forEach {
            a.put(
                JSONObject().put("id", it.dmId).put("key", it.key).put("title", it.title).put("sub", it.subtitle)
                    .put("img", it.image ?: "").put("parent", it.parentKey).put("file", it.fileName).put("added", it.added)
                    .put("url", it.url).put("ua", it.userAgent)
            )
        }
        sp.edit().putString("liste", a.toString()).apply()
    }

    private fun loadMeta() {
        try {
            val o = JSONObject(sp.getString("etats", "{}") ?: "{}")
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                meta[k.toLong()] = Triple(a.getInt(0), a.getInt(1), a.getLong(2))
            }
        } catch (_: Exception) {
        }
        // un téléchargement « en cours » au moment où l'appli s'est arrêtée repart de la file
        for ((k, m) in meta) if (m.first == DownloadManager.STATUS_RUNNING) meta[k] = Triple(DownloadManager.STATUS_PENDING, 0, m.third)
    }

    private fun saveMeta() {
        val o = JSONObject()
        for ((k, m) in meta) o.put(k.toString(), JSONArray().put(m.first).put(m.second).put(m.third))
        sp.edit().putString("etats", o.toString()).apply()
    }

    /** Téléchargements lancés avec l'ancienne version (gestionnaire d'Android) : on garde ce qui est fini, le reste est à relancer. */
    private fun migrate() {
        val old = items.value.filter { !meta.containsKey(it.dmId) }
        if (old.isEmpty()) return
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        for (it in old) {
            var ok = false
            try {
                dm.query(DownloadManager.Query().setFilterById(it.dmId))?.use { c ->
                    if (c.moveToFirst()) ok = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL
                }
                if (!ok) dm.remove(it.dmId)
            } catch (_: Exception) {
            }
            val f = file(it)
            if (ok && f.length() > 0) meta[it.dmId] = Triple(DownloadManager.STATUS_SUCCESSFUL, 0, f.length())
            else {
                f.delete()
                meta[it.dmId] = Triple(DownloadManager.STATUS_FAILED, DownloadState.REASON_RESTART, 0L)
            }
        }
        saveMeta()
    }
}
