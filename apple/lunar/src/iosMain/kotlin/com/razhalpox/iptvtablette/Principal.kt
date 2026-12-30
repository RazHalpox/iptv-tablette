package com.razhalpox.iptvtablette

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Essai
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/** L'écran de Lunar TV, pour l'appli iPhone et iPad (voir apple/ios). */
fun lunarControleur(): UIViewController {
    Appli.preparer()
    // L'appli laisse elle-même la place du clavier : inutile qu'iOS remonte tout l'écran en plus
    return ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) {
        Appli.Ecran()
        LaunchedEffect(Unit) { (NSProcessInfo.processInfo.environment["LUNAR_ESSAI"] as? String)?.let { Essai.jouer(it) } }
    }
}
