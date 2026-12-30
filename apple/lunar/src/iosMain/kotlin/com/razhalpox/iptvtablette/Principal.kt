@file:OptIn(ExperimentalComposeUiApi::class)

package com.razhalpox.iptvtablette

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIViewController
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Essai
import com.razhalpox.iptvtablette.apple.Retour
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/** L'écran de Lunar TV, pour l'appli iPhone et iPad (voir apple/ios). */
fun lunarControleur(): UIViewController {
    Appli.preparer()
    return ComposeUIViewController {
        GesteRetour()
        Appli.Ecran()
        LaunchedEffect(Unit) { (NSProcessInfo.processInfo.environment["LUNAR_ESSAI"] as? String)?.let { Essai.jouer(it) } }
    }
}

/** Glisser depuis le bord gauche de l'écran : revenir en arrière. */
@Suppress("DEPRECATION")
@Composable
private fun GesteRetour() = androidx.compose.ui.backhandler.BackHandler(enabled = Retour.possible) { Retour.executer() }
