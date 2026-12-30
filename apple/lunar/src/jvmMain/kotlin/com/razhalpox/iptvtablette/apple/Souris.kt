@file:OptIn(ExperimentalComposeUiApi::class)

package com.razhalpox.iptvtablette.apple

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

private val INVISIBLE by lazy {
    PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "aucune"))
}

/**
 * La souris sur une vidéo : la bouger montre les commandes ([reveiller]), et la flèche disparaît avec elles. La molette change
 * le [volume], sauf au-dessus d'une liste.
 */
fun Modifier.sourisVideo(commandes: Boolean, reveiller: () -> Unit, volume: (Float) -> Unit): Modifier = composed {
    val montrer by rememberUpdatedState(reveiller)
    val changer by rememberUpdatedState(volume)
    // Un clic cache les commandes : le petit tremblement de la main qui suit ne doit pas les ramener
    val depuis = remember(commandes) { System.currentTimeMillis() }
    val dernier = remember { longArrayOf(0L) }
    pointerHoverIcon(if (commandes) PointerIcon.Default else INVISIBLE, overrideDescendants = !commandes)
        .onPointerEvent(PointerEventType.Move) { e ->
            val t = System.currentTimeMillis()
            if (e.changes.none { it.pressed } && t - dernier[0] > 200 && (commandes || t - depuis > 700)) {
                dernier[0] = t
                montrer()
            }
        }
        .onPointerEvent(PointerEventType.Scroll) { e ->
            val dy = e.changes.firstOrNull()?.takeIf { !it.isConsumed }?.scrollDelta?.y ?: 0f
            if (dy != 0f) changer((-dy * 0.02f).coerceIn(-0.1f, 0.1f))
        }
}
