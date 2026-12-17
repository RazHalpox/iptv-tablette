package com.razhalpox.iptvtablette.ui

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// ======================= Mode TV (boîtier + télécommande) =======================

/** Vrai sur un boîtier TV (Formuler…) : navigation à la télécommande, pas d'écran tactile. */
val LocalIsTv = staticCompositionLocalOf { false }

fun isTvDevice(context: Context): Boolean {
    val pm = context.packageManager
    val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

/** Largeur « logique » de l'interface : la même que sur la tablette, pour garder les proportions sur la télé. */
private const val TV_WIDTH_DP = 1280f

/**
 * Sur un boîtier TV : met l'interface à l'échelle de la télé et remplace l'effet d'appui par un contour
 * cyan bien visible autour de l'élément sélectionné à la télécommande. Sur la tablette : ne change rien.
 */
@Composable
fun TvAdaptation(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isTv = remember { isTvDevice(context) }
    if (!isTv) {
        content()
        return
    }
    val cfg = LocalConfiguration.current
    val d = LocalDensity.current
    val widthPx = cfg.screenWidthDp * d.density
    val tvDensity = Density(density = widthPx / TV_WIDTH_DP, fontScale = d.fontScale)
    CompositionLocalProvider(
        LocalIsTv provides true,
        LocalDensity provides tvDensity,
        LocalIndication provides TvFocusIndication,
        content = content,
    )
}

/** Effet visuel des éléments cliquables en mode TV : voile clair + contour cyan quand ils ont le focus. */
object TvFocusIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TvFocusNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x7f0c05
}

private class TvFocusNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var focused = 0
    private var pressed = 0

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i ->
                when (i) {
                    is FocusInteraction.Focus -> focused++
                    is FocusInteraction.Unfocus -> focused = (focused - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = (pressed - 1).coerceAtLeast(0)
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (focused > 0) drawFocusRing(this, 12.dp)
        if (pressed > 0) drawRect(Color.White.copy(alpha = 0.14f))
    }
}

private fun drawFocusRing(scope: ContentDrawScope, corner: Dp) = with(scope) {
    val w = 3.dp.toPx()
    val c = corner.toPx()
    drawRect(Color.White.copy(alpha = 0.10f))
    drawRoundRect(
        color = AccentBright,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(c, c),
        style = Stroke(w),
    )
}

/**
 * Contour de focus pour les composants Material (boutons, icônes) qui n'utilisent pas l'effet ci-dessus.
 * À placer avant le composant : il s'allume quand le composant (ou un enfant) a le focus.
 */
fun Modifier.focusRing(corner: Dp = 24.dp): Modifier = composed {
    var has by remember { mutableStateOf(false) }
    this
        .onFocusEvent { has = it.hasFocus }
        .drawWithContent {
            drawContent()
            if (has) drawFocusRing(this, corner)
        }
}
