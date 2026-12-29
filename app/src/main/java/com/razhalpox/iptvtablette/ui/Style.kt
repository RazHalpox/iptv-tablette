package com.razhalpox.iptvtablette.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.pow

// ======================= Effets de la charte « Cyan Premium » =======================

/** Dégradé « sélection active » : #00C8F0 en haut → #005B78 en bas. */
val SelectionBrush: Brush get() =
    P.selectionColors?.let { Brush.horizontalGradient(it) } ?: Brush.verticalGradient(listOf(Accent, AccentDeep))

/** Dégradé « panneau premium » : #102B38 → #020B12. */
val PanelBrush: Brush get() = Brush.verticalGradient(listOf(PetrolLight, Abyss))

/** Dégradé des cartes (chaînes, réglages). */
val CardBrush: Brush get() = Brush.verticalGradient(listOf(P.cardTop, P.cardBottom))

/** Dégradé du bouton Lecture : #168BFF → #00E5FF. */
val PlayBrush: Brush get() =
    Brush.horizontalGradient(P.playColors ?: listOf(AccentStart, AccentBright))

/** Bordure discrète des panneaux : plus claire en haut. */
private val PanelBorder: Brush get() = Brush.verticalGradient(listOf(Steel, Separator))

/**
 * Halo lumineux autour d'un élément (glow #00C8F0, 25 à 40 %, flou 12 à 24 dp).
 * Dessiné en couches successives : fonctionne sur toutes les versions d'Android.
 */
fun Modifier.glow(
    color: Color = Accent,
    radius: Dp = 18.dp,
    corner: Dp = 12.dp,
    alpha: Float = 0.32f,
): Modifier = drawBehind { drawGlow(color, radius.toPx(), corner.toPx(), alpha) }

private fun DrawScope.drawGlow(color: Color, r: Float, c: Float, alpha: Float) {
    val steps = 12
    // chaque couche est très légère : leur cumul donne « alpha » au bord de l'élément et s'estompe vers l'extérieur
    val layer = 1f - (1f - alpha).toDouble().pow(1.0 / steps).toFloat()
    for (i in steps downTo 1) {
        val spread = r * i / steps
        drawRoundRect(
            color = color.copy(alpha = layer),
            topLeft = Offset(-spread, -spread),
            size = Size(size.width + 2 * spread, size.height + 2 * spread),
            cornerRadius = CornerRadius(c + spread, c + spread),
        )
    }
}

/** Panneau premium (catégories, rubriques des réglages). */
fun Modifier.panel(corner: Dp = 18.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return this
        .clip(shape)
        .background(PanelBrush)
        .border(1.dp, PanelBorder, shape)
}

/** Carte (chaîne, réglage). */
fun Modifier.card(corner: Dp = 14.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return this
        .clip(shape)
        .background(CardBrush)
        .border(1.dp, Separator, shape)
}

/** Sélection active : dégradé cyan, bordure lumineuse 1,5 dp et halo. */
fun Modifier.selection(corner: Dp = 14.dp, glowRadius: Dp = 16.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return this
        .glow(Accent, glowRadius, corner, 0.30f)
        .clip(shape)
        .background(SelectionBrush)
        .border(1.5.dp, AccentBright.copy(alpha = 0.9f), shape)
}

/**
 * Clic d'une pastille : sur boîtier TV, le contour de sélection est dessiné par focusRing (placé avant
 * le découpage arrondi, donc il épouse la forme) au lieu de l'effet standard, qui se faisait rogner aux bouts.
 */
internal fun Modifier.pillClickable(onClick: () -> Unit): Modifier = composed {
    val tv = LocalIsTv.current
    clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = if (tv) null else androidx.compose.foundation.LocalIndication.current,
        onClick = onClick,
    )
}

/** Un texte trop long pour son bouton rétrécit jusqu'à cette part de sa taille ; au-delà, il défile. */
private const val TEXT_MIN_FIT = 0.9f

/**
 * Texte d'un bouton, sur une ligne, qu'on peut toujours lire jusqu'au bout. S'il dépasse de peu, il rétrécit à peine pour
 * tenir ; sinon il glisse jusqu'à la fin, s'y arrête le temps de la lire, puis revient. Tant que [moving] est faux (bouton
 * pas sélectionné à la télécommande), il ne bouge pas et finit par « … ».
 */
@Composable
private fun ButtonText(text: String, color: Color, fontSize: TextUnit, fontWeight: FontWeight, moving: () -> Boolean) {
    var hidden by remember { mutableIntStateOf(0) } // largeur cachée d'un texte qui défile, en pixels
    val shift = remember { Animatable(0f) }
    val speed = with(LocalDensity.current) { 40.dp.toPx() } // par seconde
    LaunchedEffect(text, speed) {
        snapshotFlow { hidden }.collectLatest { h ->
            shift.snapTo(0f)
            val slide = tween<Float>((h * 1000 / speed).toInt())
            while (h > 0) {
                delay(1_500)
                shift.animateTo(h.toFloat(), slide)
                delay(2_500)
                shift.animateTo(0f, slide)
            }
        }
    }
    Text(
        text, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer {
                clip = hidden > 0
                compositingStrategy = if (hidden > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                if (hidden > 0) fadeText(shift.value, hidden - shift.value)
            }
            .layout { m, c ->
                val full = m.maxIntrinsicWidth(c.maxHeight)
                val fit = if (full > c.maxWidth) c.maxWidth.toFloat() / full else 1f
                val slides = fit < TEXT_MIN_FIT && moving()
                hidden = if (slides) full - c.maxWidth else 0
                if (slides || fit in TEXT_MIN_FIT..<1f) {
                    val p = m.measure(c.copy(minWidth = 0, maxWidth = full))
                    layout(c.maxWidth, p.height) {
                        p.placeWithLayer(0, 0) {
                            if (slides) translationX = -shift.value else {
                                scaleX = fit
                                scaleY = fit
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                        }
                    }
                } else {
                    val p = m.measure(c)
                    layout(p.width, p.height) { p.place(0, 0) }
                }
            },
    )
}

/** Efface en douceur les bords d'un texte qui défile, là où il en reste à lire : [before] pixels cachés à gauche, [after] à droite. */
private fun DrawScope.fadeText(before: Float, after: Float) {
    val edge = 18.dp.toPx()
    val w = (edge / size.width).coerceAtMost(0.5f)
    fun side(hidden: Float) = Color.Black.copy(alpha = 1f - (hidden / edge).coerceAtMost(1f))
    drawRect(Brush.horizontalGradient(0f to side(before), w to Color.Black, 1f - w to Color.Black, 1f to side(after)), blendMode = BlendMode.DstIn)
}

/** Bouton principal (Lecture) : dégradé bleu électrique → cyan lumineux. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 54.dp,
) {
    val shape = RoundedCornerShape(height / 2)
    val tv = LocalIsTv.current
    var selected by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(height)
            .glow(Accent, 16.dp, height / 2, 0.30f)
            .focusRing(height / 2)
            .clip(shape)
            .background(PlayBrush)
            .onFocusChanged { selected = it.isFocused }
            .pillClickable(onClick)
            .padding(horizontal = if (height < 52.dp) 20.dp else 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        // Centré, y compris quand le bouton prend toute la largeur (fiche série)
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = P.onPlay, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
        }
        ButtonText(text, P.onPlay, if (height < 52.dp) 17.sp else 18.sp, FontWeight.SemiBold) { !tv || selected }
    }
}

/** Bouton plein de la couleur vive du thème (celui de Material prendrait la couleur des textes). */
@Composable
fun FilledButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) = Button(
    onClick = onClick, modifier = modifier, enabled = enabled,
    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent), content = content,
)

/** Bouton secondaire en verre sombre (Plus d'infos, Depuis le début). */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 54.dp,
    accent: Boolean = false,
) {
    val shape = RoundedCornerShape(height / 2)
    val fg = if (accent) AccentBright else TextMain
    val tv = LocalIsTv.current
    var selected by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(height)
            .focusRing(height / 2)
            .clip(shape)
            .background(if (accent) Accent.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f))
            .border(if (accent) 1.5.dp else 1.dp, if (accent) AccentBright.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.22f), shape)
            .onFocusChanged { selected = it.isFocused }
            .pillClickable(onClick)
            .padding(horizontal = if (height < 46.dp) 15.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (height < 46.dp) 20.dp else 24.dp))
            Spacer(Modifier.width(if (height < 46.dp) 7.dp else 10.dp))
        }
        ButtonText(text, fg, if (height < 46.dp) 15.sp else 17.sp, FontWeight.Medium) { !tv || selected }
    }
}

/** Pastille (jours du guide, filtres, saisons). */
@Composable
fun NxChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    outlinedAccent: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    val m = when {
        filled -> Modifier.selection(22.dp, 12.dp)
        outlinedAccent -> Modifier
            .clip(shape)
            .background(Accent.copy(alpha = 0.08f))
            .border(1.5.dp, AccentBright.copy(alpha = 0.85f), shape)
        else -> Modifier
            .clip(shape)
            .border(1.dp, P.mutedBorder, shape)
    }
    Box(
        modifier
            .focusRing(100.dp)
            .then(m)
            .clip(shape)
            .pillClickable(onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when {
                filled -> Color.White
                outlinedAccent -> AccentBright
                else -> Color(0xFFE3E8EF)
            },
            fontWeight = if (filled || outlinedAccent) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Barre de progression lumineuse (programme en cours). */
@Composable
fun GlowProgress(fraction: Float, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    Box(modifier.height(10.dp), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Steel.copy(alpha = 0.7f))
        )
        if (f > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(f)
                    .height(4.dp)
                    .glow(Accent, 5.dp, 2.dp, 0.45f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Brush.horizontalGradient(listOf(AccentDeep, Accent, AccentBright)))
            )
        }
    }
}

/**
 * Arc lumineux en bas du menu latéral (bord d'une grande sphère éclairée),
 * comme sur les maquettes.
 */
fun Modifier.railArc(): Modifier = drawBehind {
    val h = size.height
    val r = h * 1.17f
    val center = Offset(h * 0.9f, h * 1.7f)
    val g = 46.dp.toPx()
    val rt = r + g
    fun s(x: Float) = (x / rt).coerceIn(0f, 1f)
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.Transparent,
            s(r - 260.dp.toPx()) to Color.Transparent,
            s(r - g) to Accent.copy(alpha = 0.07f),
            s(r - 10.dp.toPx()) to Accent.copy(alpha = 0.22f),
            s(r - 1.5f.dp.toPx()) to AccentBright.copy(alpha = 0.95f),
            s(r) to P.glowCore,
            s(r + 2.dp.toPx()) to Accent.copy(alpha = 0.40f),
            s(r + 14.dp.toPx()) to Accent.copy(alpha = 0.08f),
            1f to Color.Transparent,
            center = center,
            radius = rt,
        ),
        radius = rt,
        center = center,
    )
}

