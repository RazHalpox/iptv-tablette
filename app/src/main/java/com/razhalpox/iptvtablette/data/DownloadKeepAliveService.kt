package com.razhalpox.iptvtablette.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/**
 * Garde l'appareil éveillé pendant les téléchargements, même écran verrouillé : notification
 * « Téléchargement en cours », processeur et Wi-Fi maintenus actifs. Sans ça, certaines tablettes
 * (Honor, Huawei, Xiaomi…) endorment le Wi-Fi au verrouillage et le téléchargement se fige.
 * Le service s'arrête tout seul quand il n'y a plus rien en cours.
 */
class DownloadKeepAliveService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var waitingSince = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        DownloadEngine.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Téléchargements", NotificationManager.IMPORTANCE_LOW))
        }
        val n = notification("Préparation du téléchargement…", 0)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTIF_ID, n)
        } catch (e: Exception) {
            stopSelf()
            return
        }
        wake = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nexora:telechargement").apply { setReferenceCounted(false) }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Nexora:telechargement").apply { setReferenceCounted(false) }
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private val tick = object : Runnable {
        override fun run() {
            DownloadEngine.kick() // relance le moteur si Android avait arrêté l'appli
            if (!DownloadEngine.busy()) {
                stopSelf()
                return
            }
            val active = DownloadEngine.states.value.values.filter { it.active }
            // On garde l'appareil (et son Wi-Fi) éveillé tant qu'il y a du travail : entre deux épisodes,
            // pendant une nouvelle tentative, ou quand le Wi-Fi décroche un instant écran verrouillé.
            // On ne relâche que si l'attente du réseau dure plus de 10 minutes (vraiment hors Wi-Fi) :
            // la tablette peut alors dormir, et tout repart quand l'appli est rouverte ou le réseau revenu.
            val waitingNet = active.isNotEmpty() && active.all {
                it.status == android.app.DownloadManager.STATUS_PAUSED &&
                    (it.reason == android.app.DownloadManager.PAUSED_WAITING_FOR_NETWORK || it.reason == android.app.DownloadManager.PAUSED_QUEUED_FOR_WIFI)
            }
            val now = System.currentTimeMillis()
            if (!waitingNet) waitingSince = 0L else if (waitingSince == 0L) waitingSince = now
            holdLocks(!waitingNet || now - waitingSince < 10 * 60_000L)
            val done = active.sumOf { it.done }
            val total = active.sumOf { it.total }
            val pct = if (total > 0 && active.all { it.total > 0 }) (done * 100 / total).toInt() else -1
            val text = (if (active.size <= 1) "Téléchargement en cours" else "${active.size} téléchargements en file") +
                (if (pct >= 0) " · $pct %" else "")
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text, pct))
            handler.postDelayed(this, 3000)
        }
    }

    private fun notification(text: String, pct: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName) ?: Intent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Lunar TV")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .apply { if (pct >= 0) setProgress(100, pct, false) else setProgress(0, 0, true) }
            .build()
    }

    private fun holdLocks(on: Boolean) {
        try {
            if (on) {
                wake?.acquire(10 * 60_000L) // renouvelé à chaque passage : jamais bloqué plus de 10 min
                if (wifi?.isHeld == false) wifi?.acquire()
            } else {
                if (wake?.isHeld == true) wake?.release()
                if (wifi?.isHeld == true) wifi?.release()
            }
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        holdLocks(false)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "telechargements"
        private const val NOTIF_ID = 4242

        /** Démarre la garde (sans effet si elle tourne déjà ; ignoré si Android refuse depuis l'arrière-plan). */
        fun start(context: Context) {
            try {
                val i = Intent(context, DownloadKeepAliveService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
            } catch (_: Exception) {
            }
        }

        /** Nexora est-elle dispensée de l'économie de batterie (indispensable sur certaines tablettes) ? */
        fun ignoresBatteryOptimizations(context: Context): Boolean =
            Build.VERSION.SDK_INT < 23 || (context.getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }
}
