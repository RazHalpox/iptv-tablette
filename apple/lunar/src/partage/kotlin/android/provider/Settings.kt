package android.provider

import android.content.ContentResolver
import com.razhalpox.iptvtablette.apple.Plateforme

object Settings {
    object System {
        const val SCREEN_BRIGHTNESS = "screen_brightness"

        /** Luminosité de l'écran, de 0 à 255. */
        fun getInt(@Suppress("UNUSED_PARAMETER") r: ContentResolver, @Suppress("UNUSED_PARAMETER") name: String): Int = (Plateforme.luminosite() * 255).toInt()
    }
}
