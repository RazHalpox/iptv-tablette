package android.content.res

import com.razhalpox.iptvtablette.apple.Plateforme

/** Taille de l'écran ou de la fenêtre, en points. */
data class Configuration(val screenWidthDp: Int, val screenHeightDp: Int) {
    val smallestScreenWidthDp: Int get() = minOf(screenWidthDp, screenHeightDp)

    companion object {
        const val UI_MODE_TYPE_TELEVISION = 4
    }
}

class Resources {
    val configuration: Configuration get() = Plateforme.ecran()
}
