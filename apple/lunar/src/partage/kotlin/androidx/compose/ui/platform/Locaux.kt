package androidx.compose.ui.platform

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Plateforme

val LocalContext = staticCompositionLocalOf<Context> { Appli.activite }

/** Taille de la fenêtre. */
val LocalConfiguration = compositionLocalOf<Configuration> { Plateforme.ecran() }
