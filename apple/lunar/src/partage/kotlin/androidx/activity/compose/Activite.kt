package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import com.razhalpox.iptvtablette.apple.Fichiers
import com.razhalpox.iptvtablette.apple.Retour

/** Ce que fait « Retour » : Échap sur Mac, glisser depuis le bord gauche sur iPhone et iPad. Le dernier affiché passe en premier. */
@Suppress("DEPRECATION")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    androidx.compose.ui.backhandler.BackHandler(enabled, onBack)
    // Le même, pour les essais automatiques
    val rappel = remember { Retour.Rappel(enabled, onBack) }
    SideEffect {
        rappel.actif = enabled
        rappel.action = onBack
    }
    DisposableEffect(rappel) {
        Retour.ajouter(rappel)
        onDispose { Retour.enlever(rappel) }
    }
}

/** Fenêtre du système pour choisir un fichier. */
class ManagedActivityResultLauncher<I>(private val ouvrir: (I) -> Unit) {
    fun launch(input: I) = ouvrir(input)
}

@Composable
fun rememberLauncherForActivityResult(contract: ActivityResultContracts.CreateDocument, onResult: (Uri?) -> Unit): ManagedActivityResultLauncher<String> {
    val suite by rememberUpdatedState(onResult)
    return remember(contract.mime) { ManagedActivityResultLauncher { nom -> Fichiers.enregistrerSous(nom) { suite(it) } } }
}

@Composable
fun rememberLauncherForActivityResult(@Suppress("UNUSED_PARAMETER") contract: ActivityResultContracts.OpenDocument, onResult: (Uri?) -> Unit): ManagedActivityResultLauncher<Array<String>> {
    val suite by rememberUpdatedState(onResult)
    return remember { ManagedActivityResultLauncher { _ -> Fichiers.choisir { suite(it) } } }
}
