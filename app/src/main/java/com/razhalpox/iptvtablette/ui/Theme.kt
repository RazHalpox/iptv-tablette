package com.razhalpox.iptvtablette.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Couleurs de thème proposées dans Réglages → Apparence. */
val ACCENTS = listOf(
    "Cyan" to Color(0xFF00C6FE),
    "Bleu" to Color(0xFF4C7DFF),
    "Violet" to Color(0xFFA066FF),
    "Vert" to Color(0xFF2ED47A),
    "Orange" to Color(0xFFFF8A3D),
    "Rose" to Color(0xFFFF4D8D),
)

private var accentState by mutableStateOf(ACCENTS[0].second)

/** Couleur d'accent actuelle (change dès qu'on la modifie dans les réglages). */
val Accent: Color get() = accentState

fun applyAccent(i: Int) {
    accentState = ACCENTS.getOrElse(i) { ACCENTS[0] }.second
}

/** Facteurs de taille du texte : petite, moyenne, grande, très grande. */
val TEXT_SCALES = listOf(0.9f, 1f, 1.15f, 1.3f)
val Bg = Color(0xFF070A18)
val Surface1 = Color(0xFF0F1426)
val Surface2 = Color(0xFF182038)
val Surface3 = Color(0xFF232C48)
val TextDim = Color(0xFF9DA6C0)
val LiveRed = Color(0xFFE5484D)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            secondary = Accent,
            onSecondary = Color.Black,
            background = Bg,
            onBackground = Color.White,
            surface = Surface1,
            onSurface = Color.White,
            surfaceVariant = Surface2,
            onSurfaceVariant = TextDim,
            surfaceContainer = Surface1,
            surfaceContainerHigh = Surface2,
            surfaceContainerHighest = Surface3,
            secondaryContainer = Accent.copy(alpha = 0.25f),
            onSecondaryContainer = Color.White,
        ),
        content = content,
    )
}
