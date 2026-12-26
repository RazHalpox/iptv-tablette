package com.razhalpox.iptvtablette.data

import android.os.Process
import android.os.SystemClock
import android.os.Trace
import com.razhalpox.iptvtablette.BuildConfig

/** Chronomètre du lancement, dans les versions d'essai seulement. */
object Chrono {
    /** Note dans le journal le temps écoulé depuis la création de l'appli. */
    fun mark(what: String) {
        if (BuildConfig.ESSAI) android.util.Log.i("Chrono", "${SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()} ms | $what")
    }

    /** Fait apparaître ce travail, sous ce nom, dans la trace d'Android. */
    inline fun <T> step(name: String, work: () -> T): T {
        if (!BuildConfig.ESSAI) return work()
        Trace.beginSection(name)
        try {
            return work()
        } finally {
            Trace.endSection()
        }
    }
}
