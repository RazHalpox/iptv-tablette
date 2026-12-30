package com.razhalpox.iptvtablette.apple

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.razhalpox.iptvtablette.ui.RemoteAction
import android.view.KeyEvent as ToucheAndroid

/** Numéro d'Android de chaque touche du clavier : l'appli sait déjà quoi en faire. */
private val CODES: Map<Key, Int> = buildMap {
    put(Key.DirectionUp, ToucheAndroid.KEYCODE_DPAD_UP)
    put(Key.DirectionDown, ToucheAndroid.KEYCODE_DPAD_DOWN)
    put(Key.DirectionLeft, ToucheAndroid.KEYCODE_DPAD_LEFT)
    put(Key.DirectionRight, ToucheAndroid.KEYCODE_DPAD_RIGHT)
    put(Key.Enter, ToucheAndroid.KEYCODE_ENTER)
    put(Key.NumPadEnter, ToucheAndroid.KEYCODE_NUMPAD_ENTER)
    put(Key.Escape, ToucheAndroid.KEYCODE_ESCAPE)
    put(Key.Spacebar, ToucheAndroid.KEYCODE_SPACE)
    put(Key.PageUp, ToucheAndroid.KEYCODE_PAGE_UP)
    put(Key.PageDown, ToucheAndroid.KEYCODE_PAGE_DOWN)
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .forEachIndexed { i, k -> put(k, ToucheAndroid.KEYCODE_0 + i) }
    listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)
        .forEachIndexed { i, k -> put(k, ToucheAndroid.KEYCODE_NUMPAD_0 + i) }
    listOf(
        Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
        Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
    ).forEachIndexed { i, k -> put(k, ToucheAndroid.KEYCODE_A + i) }
}

/** Ce que font les touches pendant la lecture. */
private val LECTURE: Map<Key, Int> = mapOf(
    Key.Spacebar to ToucheAndroid.KEYCODE_MEDIA_PLAY_PAUSE,
    Key.DirectionUp to ToucheAndroid.KEYCODE_CHANNEL_UP,
    Key.DirectionDown to ToucheAndroid.KEYCODE_CHANNEL_DOWN,
    Key.DirectionLeft to ToucheAndroid.KEYCODE_MEDIA_REWIND,
    Key.DirectionRight to ToucheAndroid.KEYCODE_MEDIA_FAST_FORWARD,
    Key.G to ToucheAndroid.KEYCODE_GUIDE,
    Key.I to ToucheAndroid.KEYCODE_INFO,
    Key.N to ToucheAndroid.KEYCODE_MEDIA_NEXT,
    Key.Backspace to ToucheAndroid.KEYCODE_LAST_CHANNEL,
)

/** Lettres qui ouvrent une fonction du lecteur. */
val ACTIONS_CLAVIER: Map<Int, RemoteAction> = mapOf(
    ToucheAndroid.KEYCODE_A to RemoteAction.FORMAT,
    ToucheAndroid.KEYCODE_A + ('L' - 'A') to RemoteAction.CHANNEL_LIST,
    ToucheAndroid.KEYCODE_A + ('R' - 'A') to RemoteAction.RECORD,
    ToucheAndroid.KEYCODE_A + ('S' - 'A') to RemoteAction.TRACKS,
)

// Touche maintenue : le système renvoie l'appui sans dire que c'est le même
private val tenues = HashMap<Key, Int>()
private var derniere: Any? = null
private var traduite = ToucheAndroid(0, 0, 0, 0L)

/** Cette touche, vue comme sur Android. */
val KeyEvent.touche: ToucheAndroid
    get() {
        val source: Any = nativeKeyEvent
        if (source === derniere) return traduite
        derniere = source
        val appui = type == KeyEventType.KeyDown
        val fois = if (appui) (tenues[key] ?: -1) + 1 else 0
        if (appui) tenues[key] = fois else tenues.remove(key)
        traduite = ToucheAndroid(CODES[key] ?: 0, if (appui) ToucheAndroid.ACTION_DOWN else ToucheAndroid.ACTION_UP, fois, android.os.SystemClock.uptimeMillis())
        return traduite
    }

/** Numéro de la touche dans le lecteur : espace, flèches… y ont leur propre rôle. */
val KeyEvent.toucheLecteur: Int get() = LECTURE[key] ?: touche.keyCode

/** F : plein écran. Vrai si la touche a servi. */
fun touchePleinEcran(e: KeyEvent): Boolean {
    if (e.key != Key.F || !Plateforme.pleinEcranPossible) return false
    if (e.type == KeyEventType.KeyDown && e.touche.repeatCount == 0) Plateforme.pleinEcran()
    return true
}

/** M, + et − : volume. Vrai si la touche a servi. */
fun toucheVolume(e: KeyEvent): Boolean {
    val pas = when (e.key) {
        Key.Plus, Key.Equals, Key.NumPadAdd -> 0.05f
        Key.Minus, Key.NumPadSubtract -> -0.05f
        Key.M -> 0f
        else -> return false
    }
    if (e.type != KeyEventType.KeyDown) return true
    if (pas == 0f) { if (e.touche.repeatCount == 0) Volume.couper() } else Volume.regler(Volume.niveau + pas)
    return true
}
