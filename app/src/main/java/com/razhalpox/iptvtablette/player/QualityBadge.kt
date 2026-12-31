package com.razhalpox.iptvtablette.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.R

/**
 * Qualité d'une image de cette taille (vide si elle est inconnue). La largeur compte autant que la hauteur : un film au format
 * cinéma est moins haut, car ses bandes noires ne font pas partie de l'image (3840×1740 en 4K, 1920×800 en Full HD).
 */
internal fun qualityLabel(width: Int, height: Int): String {
    val lines = maxOf(height, width * 9 / 16) // hauteur de la même image en 16/9
    return when {
        lines >= 2000 -> "4K"
        lines >= 1000 -> "FHD"
        lines >= 700 -> "HD"
        lines > 0 -> "SD"
        else -> ""
    }
}

/**
 * Vignette de qualité du lecteur : une plaque de verre, dont le halo déborde de la place qu'elle occupe, et son texte. Elle ne
 * grandit pas avec la taille du texte de l'appli : les lettres tiennent toujours dedans.
 */
@Composable
internal fun QualityBadge(label: String, modifier: Modifier = Modifier) {
    Box(modifier.size(42.dp, 36.dp), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.quality_badge), contentDescription = null, modifier = Modifier.requiredSize(56.6.dp, 50.4.dp))
        Text(
            label, color = Color(0xFFF5F8FF), fontWeight = FontWeight.Bold, letterSpacing = 0.sp,
            fontSize = with(LocalDensity.current) { (if (label.length > 2) 15.5.dp else 18.5.dp).toSp() },
        )
    }
}
