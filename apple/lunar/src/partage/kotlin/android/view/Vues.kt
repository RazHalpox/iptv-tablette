package android.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.razhalpox.iptvtablette.apple.Plateforme

/** Image d'une vidéo : chaque moteur de lecture dessine la sienne. */
abstract class View {
    @Composable
    abstract fun Affichage(modifier: Modifier)
}

class Window {
    /** Seule la luminosité sert : elle change celle de l'écran, le temps de la lecture. */
    var attributes: WindowManager.LayoutParams = WindowManager.LayoutParams()
        set(value) {
            field = value
            Plateforme.reglerLuminosite(value.screenBrightness)
        }
}

object WindowManager {
    class LayoutParams {
        var screenBrightness: Float = BRIGHTNESS_OVERRIDE_NONE

        companion object {
            const val BRIGHTNESS_OVERRIDE_NONE = -1f
        }
    }
}

/** Touche, sous les numéros d'Android : ceux que l'appli connaît déjà pour les télécommandes. */
class KeyEvent(val keyCode: Int, val action: Int, val repeatCount: Int, val eventTime: Long) {
    companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1

        const val KEYCODE_BACK = 4
        const val KEYCODE_0 = 7
        const val KEYCODE_9 = 16
        const val KEYCODE_DPAD_UP = 19
        const val KEYCODE_DPAD_DOWN = 20
        const val KEYCODE_DPAD_LEFT = 21
        const val KEYCODE_DPAD_RIGHT = 22
        const val KEYCODE_DPAD_CENTER = 23
        const val KEYCODE_A = 29
        const val KEYCODE_SPACE = 62
        const val KEYCODE_ENTER = 66
        const val KEYCODE_MENU = 82
        const val KEYCODE_MEDIA_PLAY_PAUSE = 85
        const val KEYCODE_MEDIA_STOP = 86
        const val KEYCODE_MEDIA_NEXT = 87
        const val KEYCODE_MEDIA_PREVIOUS = 88
        const val KEYCODE_MEDIA_REWIND = 89
        const val KEYCODE_MEDIA_FAST_FORWARD = 90
        const val KEYCODE_PAGE_UP = 92
        const val KEYCODE_PAGE_DOWN = 93
        const val KEYCODE_ESCAPE = 111
        const val KEYCODE_MEDIA_PLAY = 126
        const val KEYCODE_MEDIA_PAUSE = 127
        const val KEYCODE_NUMPAD_0 = 144
        const val KEYCODE_NUMPAD_9 = 153
        const val KEYCODE_NUMPAD_ENTER = 160
        const val KEYCODE_INFO = 165
        const val KEYCODE_CHANNEL_UP = 166
        const val KEYCODE_CHANNEL_DOWN = 167
        const val KEYCODE_GUIDE = 172
        const val KEYCODE_BOOKMARK = 174
        const val KEYCODE_LAST_CHANNEL = 229

        fun keyCodeToString(code: Int): String = "KEYCODE_$code"
    }
}
