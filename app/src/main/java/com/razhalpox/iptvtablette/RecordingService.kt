package com.razhalpox.iptvtablette

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.razhalpox.iptvtablette.data.Recorder
import com.razhalpox.iptvtablette.data.Recording
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.ui.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Heure d'un enregistrement ou d'un rappel, appli ouverte ou non. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Recordings.init(context)
        val id = intent.getStringExtra("id") ?: return
        when (intent.action) {
            Recordings.RECORD -> RecordingService.start(context)
            Recordings.REMIND -> {
                val r = Recordings.reminders.value.firstOrNull { it.id == id } ?: return
                Recordings.removeReminder(id)
                Recordings.due.value = r
                if (Recordings.appVisible) return // la fenêtre du rappel s'affiche dans l'appli
                Notifications.remind(context, r)
                // Boîtier TV : les notifications ne s'y voient pas, l'appli passe au premier plan si on l'y a autorisée
                if (com.razhalpox.iptvtablette.ui.isTvDevice(context) && Autostart.allowed(context)) Autostart.open(context)
            }
        }
    }
}

/** Enregistre les chaînes en arrière-plan, même quand on regarde autre chose ou que l'appli est fermée. */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        Recordings.init(this)
        show()
        // Ni le processeur ni le Wi-Fi ne s'endorment pendant un enregistrement
        wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lunar:enregistrement")?.apply { setReferenceCounted(false) }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
            ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "lunar:enregistrement")?.apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        show()
        val now = System.currentTimeMillis()
        for (r in Recordings.list.value) {
            if (!r.active || r.start > now + 5_000 || r.stop <= now || jobs.containsKey(r.id)) continue
            jobs[r.id] = scope.launch {
                try {
                    Recorder(applicationContext, r.id).run()
                } finally {
                    jobs.remove(r.id)
                    main.post { if (jobs.isEmpty()) stopSelf() else show() }
                }
            }
        }
        // Tenus éveillés jusqu'à la fin du dernier enregistrement
        val last = Recordings.list.value.filter { jobs.containsKey(it.id) }.maxOfOrNull { it.stop }
        if (last != null) {
            wake?.acquire((last - now).coerceAtLeast(0L) + 600_000L)
            wifi?.acquire()
        } else stopSelf()
        show()
        return START_STICKY
    }

    private fun show() {
        val running = Recordings.list.value.filter { jobs.containsKey(it.id) || it.state == Recording.State.RUNNING }
        val text = running.joinToString(" · ") { "${it.channelName} jusqu'à ${formatTime(it.stop)}" }.ifEmpty { "Préparation…" }
        val n = Notifications.build(this, Notifications.QUIET, "Enregistrement en cours", text)
        ServiceCompat.startForeground(this, 12, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
    }

    override fun onDestroy() {
        // Arrêté par Android : l'état « en cours » est gardé, l'enregistrement reprendra dans le même fichier
        scope.cancel()
        if (wake?.isHeld == true) wake?.release()
        if (wifi?.isHeld == true) wifi?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** Lance ce qui doit être enregistré maintenant. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
            } catch (_: Exception) {
                // Android refuse en arrière-plan : l'enregistrement démarrera à la prochaine ouverture de l'appli
            }
        }
    }
}
