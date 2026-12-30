package com.razhalpox.iptvtablette

import android.content.Context
import com.razhalpox.iptvtablette.data.Recorder
import com.razhalpox.iptvtablette.data.Recordings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Enregistre les chaînes pendant que l'appli est ouverte, même quand on regarde autre chose. */
object RecordingService {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private var eveil: Process? = null

    /** Lance ce qui doit être enregistré maintenant. */
    @Synchronized
    fun start(context: Context) {
        val now = System.currentTimeMillis()
        for (r in Recordings.list.value) {
            if (!r.active || r.start > now + 5_000 || r.stop <= now || jobs.containsKey(r.id)) continue
            jobs[r.id] = scope.launch {
                try {
                    Recorder(context.applicationContext, r.id).run()
                } finally {
                    jobs.remove(r.id)
                    resterEveille()
                }
            }
        }
        resterEveille()
    }

    /** Un Mac laissé seul ne s'endort pas pendant un enregistrement (seul son écran s'éteint). */
    @Synchronized
    private fun resterEveille() {
        if (!enCours) {
            eveil?.destroy()
            eveil = null
        } else if (eveil == null) eveil = com.razhalpox.iptvtablette.apple.Plateforme.garderAllume(ecran = false)
    }

    val enCours: Boolean get() = jobs.values.any { it.isActive }
}
