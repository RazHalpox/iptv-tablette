package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow

// ======================= Effets de la charte « Cyan Premium » =======================

/** Dégradé « sélection active » : #00C8F0 en haut → #005B78 en bas. */
val SelectionBrush: Brush get() =
    if (IsCosmos) Brush.horizontalGradient(listOf(Color(0xFF9A3CF7), Color(0xFF5B4BFF), Color(0xFF2F5BFF)))
    else Brush.verticalGradient(listOf(Accent, AccentDeep))

/** Dégradé « panneau premium » : #102B38 → #020B12. */
val PanelBrush: Brush get() = Brush.verticalGradient(listOf(PetrolLight, Abyss))

/** Dégradé des cartes (chaînes, réglages). */
val CardBrush: Brush get() = Brush.verticalGradient(listOf(P.cardTop, P.cardBottom))

/** Dégradé du bouton Lecture : #168BFF → #00E5FF. */
val PlayBrush: Brush get() =
    if (IsCosmos) Brush.horizontalGradient(listOf(Color(0xFFB23CFF), Color(0xFF5B5BFF), Color(0xFF00C8F0)))
    else Brush.horizontalGradient(listOf(AccentStart, AccentBright))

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
    Row(
        modifier
            .height(height)
            .glow(Accent, 16.dp, height / 2, 0.30f)
            .focusRing(height / 2)
            .clip(shape)
            .background(PlayBrush)
            .pillClickable(onClick)
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = OnAccent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = OnAccent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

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
    Row(
        modifier
            .height(height)
            .focusRing(height / 2)
            .clip(shape)
            .background(if (accent) Accent.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f))
            .border(if (accent) 1.5.dp else 1.dp, if (accent) AccentBright.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.22f), shape)
            .pillClickable(onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = fg, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
            label, fontSize = 15.sp, maxLines = 1,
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

/** Ligne verticale lumineuse (« maintenant » dans le guide). */
@Composable
fun GlowLine(modifier: Modifier = Modifier) {
    Box(modifier.width(8.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
        Box(Modifier.width(8.dp).fillMaxHeight().background(Accent.copy(alpha = 0.16f)))
        Box(Modifier.width(2.dp).fillMaxHeight().background(AccentBright))
    }
}
