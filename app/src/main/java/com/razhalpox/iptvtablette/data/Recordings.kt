package com.razhalpox.iptvtablette.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.razhalpox.iptvtablette.AlarmReceiver
import com.razhalpox.iptvtablette.RecordingService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** Un enregistrement programmé, en cours ou terminé. */
data class Recording(
    val id: String,
    val playlistId: String,
    val channelKey: String,
    val streamId: String,       // chaîne Xtream
    val url: String,            // chaîne d'un lien M3U (vide pour Xtream)
    val channelName: String,
    val logo: String?,
    val title: String,
    val start: Long,
    val stop: Long,
    val repeat: Repeat = Repeat.NEVER,
    val state: State = State.PLANNED,
    val path: String = "",
    val size: Long = 0L,
    val began: Long = 0L,       // début réel
    val ended: Long = 0L,       // fin réelle
    /** Ce qui s'est mal passé, en clair (vide si tout va bien). */
    val note: String = "",
) {
    enum class State { PLANNED, RUNNING, DONE, FAILED }
    enum class Repeat(val label: String) { NEVER("Une fois"), DAILY("Tous les jours"), WEEKLY("Toutes les semaines") }

    /** Pas encore terminé. */
    val active: Boolean get() = state == State.PLANNED || state == State.RUNNING

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("pl", playlistId).put("ch", channelKey).put("sid", streamId).put("url", url).put("nom", channelName)
        .put("logo", logo ?: "").put("titre", title).put("debut", start).put("fin", stop).put("rep", repeat.name).put("etat", state.name)
        .put("fichier", path).put("taille", size).put("commence", began).put("termine", ended).put("note", note)

    companion object {
        fun fromJson(o: JSONObject) = Recording(
            id = o.optString("id"), playlistId = o.optString("pl"), channelKey = o.optString("ch"), streamId = o.optString("sid"),
            url = o.optString("url"), channelName = o.optString("nom"), logo = o.optString("logo").ifBlank { null }, title = o.optString("titre"),
            start = o.optLong("debut"), stop = o.optLong("fin"),
            repeat = Repeat.entries.firstOrNull { it.name == o.optString("rep") } ?: Repeat.NEVER,
            state = State.entries.firstOrNull { it.name == o.optString("etat") } ?: State.FAILED,
            path = o.optString("fichier"), size = o.optLong("taille"), began = o.optLong("commence"), ended = o.optLong("termine"), note = o.optString("note"),
        )
    }
}

/** Rappel d'un programme à venir. */
data class Reminder(
    val id: String, val playlistId: String, val channelKey: String, val channelName: String, val logo: String?,
    val title: String, val start: Long, val stop: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("pl", playlistId).put("ch", channelKey).put("nom", channelName).put("logo", logo ?: "")
        .put("titre", title).put("debut", start).put("fin", stop)

    companion object {
        fun fromJson(o: JSONObject) = Reminder(
            o.optString("id"), o.optString("pl"), o.optString("ch"), o.optString("nom"), o.optString("logo").ifBlank { null },
            o.optString("titre"), o.optLong("debut"), o.optLong("fin"),
        )
    }
}

/**
 * Enregistrements et rappels : leurs listes, gardées sur l'appareil, et les alarmes qui les déclenchent même quand
 * l'appli est fermée. Partagé par les écrans, le service d'enregistrement et les alarmes.
 */
object Recordings {
    const val RECORD = "com.razhalpox.iptvtablette.ENREGISTRER"
    const val REMIND = "com.razhalpox.iptvtablette.RAPPELER"

    private lateinit var app: Context
    private val sp get() = app.getSharedPreferences("enregistrements", Context.MODE_PRIVATE)
    private val _list = MutableStateFlow<List<Recording>>(emptyList())
    private val _reminders = MutableStateFlow<List<Reminder>>(emptyList())
    val list: StateFlow<List<Recording>> = _list
    val reminders: StateFlow<List<Reminder>> = _reminders
    /** Prévus et en cours, sans la taille du fichier : les écrans ne se redessinent pas toutes les deux secondes. */
    val active: Flow<List<Recording>> = _list.map { l -> l.filter { it.active }.map { it.copy(size = 0L, note = "", path = "") } }.distinctUntilChanged()
    /** Y a-t-il quelque chose à montrer dans « Enregistrements » ? */
    val any: Flow<Boolean> = combine(_list, _reminders) { a, b -> a.isNotEmpty() || b.isNotEmpty() }.distinctUntilChanged()
    /** Rappel dont l'heure est venue, à montrer à l'écran. */
    val due = MutableStateFlow<Reminder?>(null)
    /** L'appli est à l'écran : un rappel s'y affiche directement. */
    @Volatile var appVisible = false

    @Synchronized
    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        _list.value = read("liste") { Recording.fromJson(it) }
        _reminders.value = read("rappels") { Reminder.fromJson(it) }
    }

    private fun <T> read(key: String, parse: (JSONObject) -> T): List<T> = try {
        val a = JSONArray(sp.getString(key, "[]"))
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let(parse) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun save() = sp.edit().putString("liste", JSONArray(_list.value.map { it.toJson() }).toString()).apply()

    fun get(id: String): Recording? = _list.value.firstOrNull { it.id == id }

    /** [keep] : écrit aussi sur l'appareil (la taille, qui change sans cesse, n'y est écrite que de temps en temps). */
    @Synchronized
    fun update(id: String, keep: Boolean = true, change: (Recording) -> Recording) {
        _list.value = _list.value.map { if (it.id == id) change(it) else it }
        if (keep) save()
    }

    @Synchronized
    private fun add(r: Recording) {
        _list.value = _list.value + r
        save()
    }

    private fun newId() = System.currentTimeMillis().toString(36) + (0..999).random().toString(36)

    /** Programme un enregistrement ; s'il doit commencer tout de suite, il démarre. */
    fun plan(c: PlaylistConfig, ch: Channel, title: String, start: Long, stop: Long, repeat: Recording.Repeat = Recording.Repeat.NEVER): Recording {
        val r = Recording(
            newId(), c.cacheId(), ch.key, ch.streamId, if (c.isXtream) "" else ch.url, ch.name, ch.logo,
            title.ifBlank { ch.name }, start, stop, repeat,
        )
        add(r)
        sync()
        return r
    }

    /** Enregistrement répété : le suivant est programmé dès que celui-ci commence (ou a été manqué). */
    fun planNext(r: Recording) {
        val days = when (r.repeat) { Recording.Repeat.NEVER -> return; Recording.Repeat.DAILY -> 1L; Recording.Repeat.WEEKLY -> 7L }
        val zone = ZoneId.systemDefault()
        // En jours du calendrier : l'heure affichée reste la même au changement d'heure
        fun later(t: Long, n: Long) = Instant.ofEpochMilli(t).atZone(zone).plusDays(days * n).toInstant().toEpochMilli()
        var n = 1L
        while (later(r.stop, n) <= System.currentTimeMillis()) n++
        val start = later(r.start, n)
        if (_list.value.any { it.active && it.channelKey == r.channelKey && it.start == start }) return
        val next = r.copy(id = newId(), start = start, stop = later(r.stop, n), state = Recording.State.PLANNED, path = "", size = 0, began = 0, ended = 0, note = "")
        add(next)
        alarm(RECORD, next.id, next.start)
        update(r.id) { it.copy(repeat = Recording.Repeat.NEVER) }
    }

    /** Arrête un enregistrement en cours (ce qui est déjà enregistré est gardé) ou annule un enregistrement prévu. */
    fun stop(id: String) {
        val r = get(id) ?: return
        if (r.state == Recording.State.RUNNING) update(id) { it.copy(stop = System.currentTimeMillis()) } else delete(id)
    }

    /** Efface l'enregistrement et son fichier. */
    @Synchronized
    fun delete(id: String) {
        val r = get(id) ?: return
        cancelAlarm(RECORD, id)
        _list.value = _list.value.filter { it.id != id }
        save()
        // En cours : c'est le service qui efface le fichier, une fois refermé
        if (r.state != Recording.State.RUNNING && r.path.isNotEmpty()) File(r.path).delete()
    }

    // ---------- Rappels ----------

    @Synchronized
    fun addReminder(playlistId: String, ch: Channel, p: Programme) {
        _reminders.value = _reminders.value + Reminder(newId(), playlistId, ch.key, ch.name, ch.logo, p.title, p.start, p.stop)
        saveReminders()
        sync()
    }

    @Synchronized
    fun removeReminder(id: String) {
        cancelAlarm(REMIND, id)
        _reminders.value = _reminders.value.filter { it.id != id }
        saveReminders()
    }

    private fun saveReminders() = sp.edit().putString("rappels", JSONArray(_reminders.value.map { it.toJson() }).toString()).apply()

    // ---------- Alarmes ----------

    /**
     * Remet toutes les alarmes en place (Android les oublie quand l'appareil s'éteint) et relance ce qui devrait être
     * en train d'enregistrer.
     */
    fun sync() {
        val now = System.currentTimeMillis()
        var running = false
        for (r in _list.value) {
            if (!r.active) continue
            if (r.stop <= now) {
                // Déjà fini : l'appareil était éteint, ou l'enregistrement a été coupé avec lui
                val got = r.path.isNotEmpty() && File(r.path).length() > 0
                update(r.id) {
                    if (got) it.copy(state = Recording.State.DONE, size = File(r.path).length(), ended = r.stop, note = "Coupé avant la fin : l'appareil s'est éteint.")
                    else it.copy(state = Recording.State.FAILED, note = "L'appareil était éteint à cette heure-là.")
                }
                planNext(r)
            } else if (r.start <= now + 5_000) running = true
            else alarm(RECORD, r.id, r.start)
        }
        val before = Prefs(app).reminderMinutes * 60_000L
        for (r in _reminders.value) {
            if (r.stop <= now) removeReminder(r.id) else alarm(REMIND, r.id, maxOf(r.start - before, now + 1_000))
        }
        if (running) RecordingService.start(app)
    }

    private fun intent(action: String, id: String) = Intent(app, AlarmReceiver::class.java).setAction(action).putExtra("id", id)

    private fun pending(action: String, id: String, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(app, (action + id).hashCode(), intent(action, id), flags or PendingIntent.FLAG_IMMUTABLE)

    private fun alarm(action: String, id: String, at: Long) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(action, id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelAlarm(action: String, id: String) {
        val pi = pending(action, id, PendingIntent.FLAG_NO_CREATE) ?: return
        app.getSystemService(AlarmManager::class.java)?.cancel(pi)
        pi.cancel()
    }
}

/** Où ranger les enregistrements : mémoire de l'appareil, clé USB ou carte SD. */
class RecordingPlace(val dir: File, val label: String) {
    val free: Long get() = generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: 0L

    companion object {
        /** Les emplacements branchés en ce moment, la mémoire de l'appareil en premier. */
        fun all(context: Context): List<RecordingPlace> {
            val storage = context.getSystemService(StorageManager::class.java)
            val found = context.getExternalFilesDirs(null).filterNotNull().mapNotNull { f ->
                try {
                    if (Environment.getExternalStorageState(f) != Environment.MEDIA_MOUNTED) return@mapNotNull null
                    val label = if (!Environment.isExternalStorageRemovable(f)) "Mémoire de l'appareil"
                    else storage?.getStorageVolume(f)?.getDescription(context)?.ifBlank { null } ?: "Clé USB ou carte SD"
                    RecordingPlace(File(f, "Enregistrements"), label)
                } catch (_: Exception) {
                    null // clé retirée au même moment
                }
            }
            return found.ifEmpty { listOf(RecordingPlace(File(context.filesDir, "Enregistrements"), "Mémoire de l'appareil")) }
        }

        /** L'emplacement choisi, ou la mémoire de l'appareil si la clé n'est pas branchée. */
        fun current(context: Context): RecordingPlace {
            val all = all(context)
            val chosen = Prefs(context).recordingDir
            return all.firstOrNull { it.dir.path == chosen } ?: all.first()
        }
    }
}
