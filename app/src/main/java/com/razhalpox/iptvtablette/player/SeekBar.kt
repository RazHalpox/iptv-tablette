package com.razhalpox.iptvtablette.player

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.ui.Accent
import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.LocalIsTv
import com.razhalpox.iptvtablette.ui.formatDuration
import kotlin.math.abs

/**
 * Barre de lecture des films, séries et replays. La position change deux fois par seconde, et jusqu'à vingt fois quand on
 * cherche un passage : elle n'est lue qu'au moment de dessiner, si bien que rien d'autre ne se recompose.
 *
 * À la télécommande, un gros point rond apparaît quand la barre est sélectionnée. Au doigt, un petit point est toujours là,
 * et grossit pendant qu'on le déplace.
 */
@Composable
internal fun SeekBar(
    position: () -> Long,
    duration: () -> Long,
    onDrag: (Long) -> Unit,
    onDrop: () -> Unit,
    onArrow: (direction: Int, key: KeyEvent) -> Unit,
    onOk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tv = LocalIsTv.current
    // Les gestes gardent les fonctions reçues la première fois : celles-ci donnent toujours les dernières
    val length by rememberUpdatedState(duration)
    val drag by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val known by remember { derivedStateOf { length() > 0 } }
    var selected by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    val big = animateFloatAsState(if (selected || touched) 1f else 0f, tween(120), label = "point de la barre")

    fun played(): Float = if (duration() > 0) (position().toFloat() / duration()).coerceIn(0f, 1f) else 0f
    fun at(fraction: Float): Long = (fraction.coerceIn(0f, 1f) * length()).toLong()

    Spacer(
        modifier
            .fillMaxWidth()
            .height(if (tv) 44.dp else 48.dp)
            .semantics {
                contentDescription = "Barre de lecture"
                progressBarRangeInfo = ProgressBarRangeInfo(played(), 0f..1f)
                setProgress { f ->
                    drag(at(f))
                    drop()
                    true
                }
            }
            .onKeyEvent { e ->
                val key = e.nativeKeyEvent
                val down = e.type == KeyEventType.KeyDown
                when (key.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down) onArrow(-1, key)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) onArrow(+1, key)
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                        if (down && key.repeatCount == 0) onOk()
                    else -> return@onKeyEvent false
                }
                true
            }
            .onFocusChanged { selected = it.isFocused }
            .focusable(known)
            .pointerInput(known) {
                if (!known) return@pointerInput
                detectTapGestures { finger ->
                    drag(at(finger.x / size.width))
                    drop()
                }
            }
            .pointerInput(known) {
                if (!known) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { finger -> touched = true; drag(at(finger.x / size.width)) },
                    onDragEnd = { touched = false; drop() },
                    onDragCancel = { touched = false; drop() },
                ) { change, _ ->
                    change.consume()
                    drag(at(change.position.x / size.width))
                }
            }
            .drawBehind {
                val grown = big.value
                val x = size.width * played()
                val y = size.height / 2
                val thick = lerp(4.dp, 7.dp, grown).toPx()
                val round = CornerRadius(thick / 2)
                drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(0f, y - thick / 2), Size(size.width, thick), round)
                if (x > 0f) drawRoundRect(Accent, Offset(0f, y - thick / 2), Size(maxOf(x, thick), thick), round)
                val radius = if (!known) 0f else if (tv) 12.dp.toPx() * grown else lerp(7.dp, 12.dp, grown).toPx()
                if (radius > 0.5f) {
                    // Halo : on repère le point d'un coup d'œil, même de loin
                    drawCircle(AccentBright.copy(alpha = 0.4f * grown), radius + 6.dp.toPx() * grown, Offset(x, y))
                    drawCircle(lerp(AccentBright, Color.White, 0.85f), radius, Offset(x, y))
                }
            }
    )
}

/**
 * « 4:41 / 2:09:28 », et pendant les appuis le total du saut : « [−00:30] ». [jump] : ce total, null en dehors d'un saut.
 * Le total passe à la ligne si la place manque (petit téléphone).
 */
@Composable
internal fun SeekTime(position: () -> Long, duration: () -> Long, jump: () -> Long?, modifier: Modifier = Modifier) {
    // Chiffres de même largeur : le total ne tremble pas quand la barre défile
    val style = LocalTextStyle.current.copy(color = Color.White, fontSize = if (LocalIsTv.current) 16.sp else 15.sp, fontFeatureSettings = "tnum")
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val d = duration()
        Text("${formatDuration(position())} / ${if (d > 0) formatDuration(d) else "--:--"}", style = style, maxLines = 1)
        jump()?.let { Text("[${jumpLabel(it)}]", style = style, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
}

/** Total d'un saut : « −00:30 », « +37:00 » ou « +1:12:00 ». */
internal fun jumpLabel(ms: Long): String {
    val s = (abs(ms) + 500) / 1000
    val sign = if (s == 0L) "" else if (ms < 0) "−" else "+"
    return sign + if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}
