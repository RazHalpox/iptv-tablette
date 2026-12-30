package com.razhalpox.iptvtablette

import android.app.Activity
import android.content.Context
import com.razhalpox.iptvtablette.apple.Plateforme
import com.razhalpox.iptvtablette.data.Recordings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** L'appli, vue par ses écrans. */
class MainActivity : Activity() {
    fun leave() = Plateforme.quitter()

    /** La vidéo continue dans une petite fenêtre. Faux si ce n'est pas possible. */
    fun enterPip(): Boolean = Plateforme.entrerPetiteFenetre()
}

/** Sur Android : ouverture à l'allumage de l'appareil. Sans objet ici. */
object Autostart {
    fun allowed(@Suppress("UNUSED_PARAMETER") context: Context) = true
    fun askPermission(@Suppress("UNUSED_PARAMETER") context: Context) = false
    fun updateWakeWatch(@Suppress("UNUSED_PARAMETER") context: Context) = Unit
}

/** Heure des enregistrements et des rappels, tant que l'appli est ouverte. */
object Alarmes {
    private class Alarme(val action: String, val id: String, val heure: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val alarmes = HashMap<String, Alarme>()
    private var veille: Job? = null

    fun programmer(context: Context, action: String, id: String, heure: Long) {
        scope.launch {
            alarmes[action + id] = Alarme(action, id, heure)
            Plateforme.annoncer(action, id, heure)
            if (veille?.isActive != true) veille = scope.launch { attendre(context) }
        }
    }

    fun annuler(action: String, id: String) {
        Plateforme.nePlusAnnoncer(action, id)
        scope.launch { alarmes.remove(action + id) }
    }

    // L'heure est relue toutes les 5 secondes : une longue attente serait faussée par la mise en veille de l'ordinateur
    private suspend fun attendre(context: Context) {
        while (alarmes.isNotEmpty()) {
            val maintenant = kotlin.time.Clock.System.now().toEpochMilliseconds()
            for (a in alarmes.values.filter { it.heure <= maintenant }) {
                alarmes.remove(a.action + a.id)
                sonner(context, a)
            }
            delay(5_000)
        }
    }

    private fun sonner(context: Context, a: Alarme) {
        when (a.action) {
            Recordings.RECORD -> RecordingService.start(context)
            Recordings.REMIND -> {
                val r = Recordings.reminders.value.firstOrNull { it.id == a.id } ?: return
                Recordings.removeReminder(a.id)
                Recordings.due.value = r
            }
        }
    }
}
