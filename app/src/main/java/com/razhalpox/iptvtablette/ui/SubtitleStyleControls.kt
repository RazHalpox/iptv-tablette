package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.SubtitleStyle

val SUB_SIZE_FACTORS = listOf(0.8f, 1f, 1.25f, 1.5f, 1.8f)
val SUB_COLORS = listOf(Color.White, Color(0xFFFFE14D), Color(0xFF6FE7FF))

fun subBackground(i: Int): Color = when (i) {
    1 -> Color.Black.copy(alpha = 0.55f)
    2 -> Color.Black
    else -> Color.Transparent
}

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, focus: FocusRequester? = null, onSelect: (Int) -> Unit) {
    if (LocalIsPhone.current) {
        // Téléphone : le nom au-dessus, les choix ont toute la largeur
        Column(Modifier.padding(vertical = 5.dp)) {
            Text(label, color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 6.dp))
            ChoiceBar(options, selected, onSelect, fontSize = 14.sp, focus = focus)
        }
    } else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, color = TextDim, fontSize = 15.sp, modifier = Modifier.width(110.dp))
        ChoiceBar(options, selected, onSelect, Modifier.weight(1f), fontSize = 14.sp, focus = focus)
    }
}

/** Aperçu approximatif, sur un fond d'image sombre. */
@Composable
fun SubtitlePreview(s: SubtitleStyle) {
    val size = (22f * SUB_SIZE_FACTORS[s.size]).sp
    val weight = if (s.bold) FontWeight.Bold else FontWeight.Normal
    val color = SUB_COLORS[s.color]
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF6B7F4A), Color(0xFFDDE7C8), Color(0xFF3A4A2A)))),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .padding(bottom = if (s.raised) 30.dp else 12.dp)
                .background(subBackground(s.background))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            if (s.edge == 0) {
                Text(
                    "… nos souvenirs de jeunesse !", fontSize = size, fontWeight = weight, color = Color.Black,
                    style = TextStyle(drawStyle = Stroke(width = 6f)),
                )
            }
            Text(
                "… nos souvenirs de jeunesse !", fontSize = size, fontWeight = weight, color = color,
                style = if (s.edge == 1) TextStyle(shadow = Shadow(Color.Black, Offset(3f, 3f), 6f)) else TextStyle.Default,
            )
        }
    }
}

/** [firstFocus] : première ligne, où commence la sélection de la télécommande quand ces réglages s'ouvrent dans une fenêtre. */
@Composable
fun SubtitleStyleControls(vm: AppViewModel, showPreview: Boolean, firstFocus: FocusRequester? = null) {
    val s = vm.subtitleStyle
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (showPreview) SubtitlePreview(s)
        Choice("Fond", listOf("Aucun", "Transparent", "Noir"), s.background, firstFocus) { vm.updateSubtitleStyle(s.copy(background = it)) }
        Choice("Taille", listOf("Petit", "Normal", "Grand", "Très grand", "Énorme"), s.size) { vm.updateSubtitleStyle(s.copy(size = it)) }
        Choice("Couleur", listOf("Blanc", "Jaune", "Cyan"), s.color) { vm.updateSubtitleStyle(s.copy(color = it)) }
        Choice("Bordure", listOf("Contour", "Ombre", "Aucune"), s.edge) { vm.updateSubtitleStyle(s.copy(edge = it)) }
        Choice("Écriture", listOf("Normale", "Grasse"), if (s.bold) 1 else 0) { vm.updateSubtitleStyle(s.copy(bold = it == 1)) }
        Choice("Position", listOf("En bas", "Plus haut"), if (s.raised) 1 else 0) { vm.updateSubtitleStyle(s.copy(raised = it == 1)) }
    }
}
