package com.razhalpox.iptvtablette.data

import android.os.SystemClock
import com.razhalpox.iptvtablette.BuildConfig

/** Chronomètre du lancement, dans les versions d'essai seulement. */
object Chrono {
    fun mark(what: String) {
        if (BuildConfig.ESSAI) println("Chrono ${SystemClock.elapsedRealtime()} ms | $what")
    }

    inline fun <T> step(@Suppress("UNUSED_PARAMETER") name: String, work: () -> T): T = work()
}
