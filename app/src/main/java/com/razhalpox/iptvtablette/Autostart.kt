package com.razhalpox.iptvtablette

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.razhalpox.iptvtablette.data.Prefs
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.data.Reminder

/** Ouverture de Lunar TV quand l'appareil s'allume ou sort de veille. */
object Autostart {
    /** Depuis Android 10, une appli ne peut s'ouvrir toute seule que si elle a le droit de s'afficher par-dessus les autres. */
    fun allowed(context: Context): Boolean = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(context)

    /** Ouvre la page d'Android où donner ce droit. Faux si l'appareil n'a pas cette page. */
    fun askPermission(context: Context): Boolean {
        val app = Uri.parse("package:" + context.packageName)
        for (i in listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
                // page absente sous cette forme : on essaie l'autre
            }
        }
        return false
    }

    /** Met Lunar TV au premier plan ([fill] ajoute ce qu'elle doit ouvrir). */
    fun open(context: Context, fill: (Intent) -> Unit = {}) {
        try {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).also(fill))
        } catch (_: Exception) {
            // refusé par Android : l'appli s'ouvrira à la main
        }
    }

    /** Démarre ou arrête la surveillance de la veille, selon le réglage. */
    fun updateWakeWatch(context: Context) {
        val service = Intent(context, WakeService::class.java)
        try {
            if (Prefs(context).startOnWake) ContextCompat.startForegroundService(context, service) else context.stopService(service)
        } catch (_: Exception) {
            // Android refuse de démarrer un service en arrière-plan : il démarrera à la prochaine ouverture de l'appli
        }
    }
}

/** Appareil allumé, ou appli mise à jour. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON"
        if (!boot && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (boot && Prefs(context).startOnBoot) Autostart.open(context)
        Autostart.updateWakeWatch(context)
        // Android oublie les alarmes quand l'appareil s'éteint : enregistrements et rappels sont reprogrammés
        Recordings.init(context)
        Recordings.sync()
    }
}

/**
 * Attend que le boîtier sorte de veille pour ouvrir Lunar TV. Android ne prévient de l'allumage de l'écran que les
 * applis déjà en marche, d'où ce service (seulement si le réglage est actif).
 */
class WakeService : Service() {
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = Autostart.open(context)
    }

    override fun onCreate() {
        super.onCreate()
        val n = Notifications.build(this, Notifications.QUIET, "Lunar TV s'ouvrira au réveil", "Réglable dans Réglages → Général")
        ServiceCompat.startForeground(this, 11, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        ContextCompat.registerReceiver(this, screenOn, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        unregisterReceiver(screenOn)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** Notifications de l'appli. */
object Notifications {
    /** Discrète : tâche en cours, sans son ni bandeau. */
    const val QUIET = "discret"

    /** Rappel joint à l'ouverture de l'appli. */
    const val REMINDER = "rappel"

    /** Rappels : avec le son et le bandeau. */
    private const val REMINDERS = "rappels"

    /** « Ça commence », quand l'appli n'est pas à l'écran. Un appui l'ouvre sur la fenêtre du rappel. */
    fun remind(context: Context, r: Reminder) {
        val n = build(context, REMINDERS, r.title, "${r.channelName}, à ${com.razhalpox.iptvtablette.ui.formatTime(r.start)}") {
            setOngoing(false)
            setAutoCancel(true)
            setCategory(NotificationCompat.CATEGORY_REMINDER)
            setPriority(NotificationCompat.PRIORITY_HIGH)
            setTimeoutAfter((r.stop - System.currentTimeMillis()).coerceAtLeast(60_000L))
            // Le rappel voyage avec la notification : la fenêtre s'affiche même si l'appli a été fermée entre-temps
            setContentIntent(
                PendingIntent.getActivity(
                    context, r.id.hashCode(), Intent(context, MainActivity::class.java).putExtra(REMINDER, r.toJson().toString()),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
        }
        try {
            context.getSystemService(NotificationManager::class.java).notify(r.id.hashCode(), n)
        } catch (_: SecurityException) {
            // notifications refusées : le rappel s'affichera à l'ouverture de l'appli
        }
    }

    fun build(context: Context, channel: String, title: String, text: String, fill: NotificationCompat.Builder.() -> Unit = {}): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(channel) == null) {
            val reminders = channel == REMINDERS
            manager.createNotificationChannel(
                NotificationChannel(
                    channel, if (reminders) "Rappels" else "Tâches en cours",
                    if (reminders) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .apply(fill)
            .build()
    }
}
