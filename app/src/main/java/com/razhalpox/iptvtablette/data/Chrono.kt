package com.razhalpox.iptvtablette.data

import android.os.Process
import android.os.SystemClock
import com.razhalpox.iptvtablette.BuildConfig

/** Chronomètre du lancement, dans les versions d'essai seulement : temps écoulé depuis la création de l'appli. */
object Chrono {
    fun mark(what: String) {
        if (BuildConfig.ESSAI) android.util.Log.i("Chrono", "${SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()} ms | $what")
    }
}
