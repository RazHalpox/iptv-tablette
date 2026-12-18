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
    private lateinit var downloader: Downloader

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        downloader = Downloader(this)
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
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nexora:telechargement").apply { setReferenceCounted(false); acquire(6 * 3600_000L) }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Nexora:telechargement").apply { setReferenceCounted(false); acquire() }
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private val tick = object : Runnable {
        override fun run() {
            val items = downloader.load()
            val st = downloader.states(items)
            val active = st.values.filter { !it.finished && !it.failed && it.status != -1 }
            if (active.isEmpty()) {
                stopSelf()
                return
            }
            val done = active.sumOf { it.done }
            val total = active.sumOf { it.total }
            val pct = if (total > 0 && active.all { it.total > 0 }) (done * 100 / total).toInt() else -1
            val text = (if (active.size == 1) "1 téléchargement en cours" else "${active.size} téléchargements en cours") +
                (if (pct >= 0) " · $pct %" else "")
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text, pct))
            handler.postDelayed(this, 4000)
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
            .setContentTitle("Nexora")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .apply { if (pct >= 0) setProgress(100, pct, false) else setProgress(0, 0, true) }
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        try { wifi?.release() } catch (_: Exception) { }
        try { wake?.release() } catch (_: Exception) { }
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
