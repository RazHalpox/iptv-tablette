package com.razhalpox.iptvtablette.apple

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import com.razhalpox.iptvtablette.MainActivity
import com.razhalpox.iptvtablette.data.CrashGuard
import com.razhalpox.iptvtablette.data.Images
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.ui.AppRoot
import com.razhalpox.iptvtablette.ui.AppTheme
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.Bg
import kotlinx.coroutines.cancel

/** L'appli elle-même : préparation au lancement, et premier écran. */
object Appli {
    val application by lazy { Application() }
    val activite by lazy { MainActivity() }

    /** Augmente quand tout doit être relu depuis les réglages (sauvegarde restaurée). */
    var generation by mutableIntStateOf(0)

    /** Écran principal en cours, pour les essais automatiques. */
    var modele: AppViewModel? = null
        private set

    /** Dernier lecteur créé, pour les essais automatiques. */
    var moteur: com.razhalpox.iptvtablette.player.Engine? = null

    fun preparer() {
        CrashGuard.install(application)
        Images.installer()
        Recordings.init(application)
        Recordings.sync()
    }

    @Composable
    fun Ecran() = key(generation) {
        val vm = remember { AppViewModel(application).also { modele = it } }
        DisposableEffect(vm) { onDispose { vm.viewModelScope.cancel() } }
        LaunchedEffect(vm) { vm.watchUpdates() }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { Recordings.appVisible = true }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            Recordings.appVisible = false
            Reglages.toutEcrire()
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val taille = Configuration(maxWidth.value.toInt(), maxHeight.value.toInt())
            val marges = WindowInsets.safeDrawing
            SideEffect {
                PlaceEcran.taille = IntSize(constraints.maxWidth, constraints.maxHeight)
                PlaceEcran.marges = marges
            }
            CompositionLocalProvider(LocalConfiguration provides taille) {
                AppTheme {
                    // La couleur du thème va jusqu'aux bords, même derrière le clavier de l'iPhone
                    Box(Modifier.fillMaxSize().background(Bg)) { AppRoot(vm) }
                }
            }
        }
    }
}

/** Volume de la lecture (0 à 1), en plus de celui de l'appareil. */
object Volume {
    var niveau by mutableFloatStateOf(1f)
        private set
    private var avant = 1f
    private val lecteurs = ArrayList<() -> Unit>()

    fun regler(v: Float) {
        niveau = v.coerceIn(0f, 1f)
        lecteurs.toList().forEach { it() }
    }

    /** Coupe le son, ou le remet comme avant. */
    fun couper() {
        if (niveau > 0f) {
            avant = niveau
            regler(0f)
        } else regler(avant)
    }

    /** [f] est appelé à chaque changement, tant que le lecteur existe. */
    fun suivre(f: () -> Unit) { lecteurs.add(f) }
    fun oublier(f: () -> Unit) { lecteurs.remove(f) }
}

/** « Retour », pour les essais automatiques (le vrai passe par Compose, voir BackHandler). */
object Retour {
    class Rappel(var actif: Boolean, var action: () -> Unit)

    private val rappels = ArrayList<Rappel>()
    fun ajouter(r: Rappel) { rappels.add(r) }
    fun enlever(r: Rappel) { rappels.remove(r) }

    /** Revient en arrière. Faux s'il n'y a rien à fermer. */
    fun executer(): Boolean {
        val r = rappels.lastOrNull { it.actif } ?: return false
        r.action()
        return true
    }
}

/** Recherche à la voix : pas encore sur Apple (le micro du clavier fait la même chose). */
@Composable
fun MicroVoix(@Suppress("UNUSED_PARAMETER") prompt: String, @Suppress("UNUSED_PARAMETER") onHeard: (String) -> Unit) = Unit
