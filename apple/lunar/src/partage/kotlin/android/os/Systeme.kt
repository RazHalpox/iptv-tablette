package android.os

import com.razhalpox.iptvtablette.apple.Plateforme

object Build {
    const val MANUFACTURER = "Apple"
    val MODEL: String get() = Plateforme.modele

    object VERSION {
        val RELEASE: String get() = Plateforme.systeme
    }
}

object SystemClock {
    private val depart = kotlin.time.TimeSource.Monotonic.markNow()

    /** Millisecondes depuis l'ouverture de l'appli (jamais 0 : l'appli s'en sert pour dire « pas encore fait »). */
    fun elapsedRealtime(): Long = depart.elapsedNow().inWholeMilliseconds + 1
    fun uptimeMillis(): Long = elapsedRealtime()
}

object Process {
    const val THREAD_PRIORITY_BACKGROUND = 10
    const val THREAD_PRIORITY_MORE_FAVORABLE = -1
    fun setThreadPriority(@Suppress("UNUSED_PARAMETER") priority: Int) = Plateforme.filEnArrierePlan()
}
