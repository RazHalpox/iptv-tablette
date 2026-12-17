package com.razhalpox.iptvtablette.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.razhalpox.iptvtablette.R

// ======================= Charte « Nexora — Cyan Premium » =======================

/** Cyan Nexora, la couleur signature. */
val NexoraCyan = Color(0xFF00C8F0)

/** Couleurs de thème proposées dans Réglages → Apparence. */
val ACCENTS = listOf(
    "Cyan" to NexoraCyan,
    "Bleu" to Color(0xFF4C7DFF),
    "Violet" to Color(0xFFA855F7),
    "Vert" to Color(0xFF22C55E),
    "Orange" to Color(0xFFF59E0B),
    "Rose" to Color(0xFFFF4D8D),
)

private var accentState by mutableStateOf(ACCENTS[0].second)

/** Couleur d'accent actuelle (change dès qu'on la modifie dans les réglages). */
val Accent: Color get() = accentState

/** Bas du dégradé « sélection active » (#005B78 pour le cyan). */
val AccentDeep: Color get() = if (accentState == NexoraCyan) Color(0xFF005B78) else lerp(accentState, Color.Black, 0.55f)

/** Cyan lumineux : contours et effets lumineux (#00E5FF pour le cyan). */
val AccentBright: Color get() = if (accentState == NexoraCyan) Color(0xFF00E5FF) else lerp(accentState, Color.White, 0.2f)

/** Début du dégradé du bouton Lecture (#168BFF pour le cyan). */
val AccentStart: Color get() = if (accentState == NexoraCyan) Color(0xFF168BFF) else lerp(accentState, Color.Black, 0.2f)

fun applyAccent(i: Int) {
    accentState = ACCENTS.getOrElse(i) { ACCENTS[0] }.second
}

/** Facteurs de taille du texte : petite, moyenne, grande, très grande. */
val TEXT_SCALES = listOf(0.9f, 1f, 1.15f, 1.3f)

val Bg = Color(0xFF080A0F)            // Noir cinéma
val RailBg = Color(0xFF10141D)        // Noir graphite (menu latéral)
val Surface1 = Color(0xFF10141D)
val Surface2 = Color(0xFF191F2B)      // Ardoise profonde (cartes)
val Surface3 = Color(0xFF252C38)      // Gris séparateur
val Separator = Color(0xFF252C38)
val Abyss = Color(0xFF020B12)         // Noir abyssal
val Petrol = Color(0xFF071923)        // Bleu pétrole sombre (panneaux)
val PetrolLight = Color(0xFF102B38)   // Bleu pétrole clair (cartes, survol)
val Steel = Color(0xFF344D60)         // Bleu acier (barres inactives)
val TextMain = Color(0xFFF5F7FA)      // Blanc premium
val TextDim = Color(0xFFA1A8B8)       // Gris argent
val OnAccent = Color(0xFF04121A)      // Texte sur fond cyan
val LiveRed = Color(0xFFEF4444)
val Success = Color(0xFF22C55E)
val Warning = Color(0xFFF59E0B)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_extrabold, FontWeight.Black),
)

private fun TextStyle.inter() = copy(fontFamily = Inter)

private val NexoraTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.inter(), displayMedium = displayMedium.inter(), displaySmall = displaySmall.inter(),
        headlineLarge = headlineLarge.inter(), headlineMedium = headlineMedium.inter(), headlineSmall = headlineSmall.inter(),
        titleLarge = titleLarge.inter(), titleMedium = titleMedium.inter(), titleSmall = titleSmall.inter(),
        bodyLarge = bodyLarge.inter(), bodyMedium = bodyMedium.inter(), bodySmall = bodySmall.inter(),
        labelLarge = labelLarge.inter(), labelMedium = labelMedium.inter(), labelSmall = labelSmall.inter(),
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            secondary = Accent,
            onSecondary = OnAccent,
            background = Bg,
            onBackground = TextMain,
            surface = Surface1,
            onSurface = TextMain,
            surfaceVariant = Surface2,
            onSurfaceVariant = TextDim,
            surfaceContainer = Surface2,
            surfaceContainerHigh = Surface2,
            surfaceContainerHighest = Surface3,
            secondaryContainer = AccentDeep,
            onSecondaryContainer = TextMain,
            outline = Color(0xFF4A5566),
            outlineVariant = Separator,
            error = LiveRed,
        ),
        typography = NexoraTypography,
        content = content,
    )
}
