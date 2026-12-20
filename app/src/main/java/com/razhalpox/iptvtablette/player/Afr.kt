package com.razhalpox.iptvtablette.player

import android.app.Activity
import android.os.Build
import android.view.Display
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * AFR (fréquence d'image automatique) : sur un boîtier TV, met la sortie HDMI à la fréquence de la
 * vidéo (50 Hz pour la TV française, 24 Hz pour un film…) pour supprimer les saccades.
 */
object Afr {
    /** Mode d'affichage (même définition que l'actuel) qui correspond à [fps], ou null. */
    fun pickMode(display: Display, fps: Float): Display.Mode? {
        if (Build.VERSION.SDK_INT < 23 || fps < 10f || fps > 125f) return null
        val cur = display.mode
        val modes = display.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
        if (modes.size < 2) return null
        // 24 i/s : 24 Hz d'abord ; 25 / 30 i/s (souvent du 50i / 60i) : 50 / 60 Hz d'abord
        val targets = when {
            fps < 24.5f -> listOf(fps, fps * 2)
            fps < 30.5f -> listOf(fps * 2, fps)
            else -> listOf(fps)
        }
        for (tolerance in listOf(0.06f, 0.6f)) {
            for (t in targets) {
                modes.minByOrNull { abs(it.refreshRate - t) }?.takeIf { abs(it.refreshRate - t) <= tolerance }?.let { return it }
            }
        }
        return null
    }

    /** Applique le mode (0 = laisser le système choisir). Renvoie vrai si un changement a été demandé. */
    fun apply(activity: Activity, modeId: Int): Boolean {
        if (Build.VERSION.SDK_INT < 23) return false
        val w = activity.window ?: return false
        val attrs = w.attributes
        if (attrs.preferredDisplayModeId == modeId) return false
        attrs.preferredDisplayModeId = modeId
        w.attributes = attrs
        return true
    }

    private val scope = MainScope()
    private var releaseJob: Job? = null

    /** Rend la main au système après [delayMs] : si on relance une chaîne entre-temps, la sortie HDMI ne bouge pas. */
    fun releaseLater(activity: Activity, delayMs: Long) {
        releaseJob?.cancel()
        val ref = WeakReference(activity)
        releaseJob = scope.launch {
            delay(delayMs)
            ref.get()?.takeUnless { it.isDestroyed }?.let { apply(it, 0) }
        }
    }

    fun cancelRelease() { releaseJob?.cancel(); releaseJob = null }

    /** Vrai si l'écran tourne déjà à la fréquence de [mode]. */
    fun alreadyAt(display: Display, mode: Display.Mode): Boolean =
        abs(display.mode.refreshRate - mode.refreshRate) < 0.05f

    @Suppress("DEPRECATION")
    fun display(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= 30) activity.display else activity.windowManager.defaultDisplay
}
