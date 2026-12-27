package com.razhalpox.iptvtablette.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.razhalpox.iptvtablette.R

// ======================= Charte « Nexora — Cyan Premium » =======================

/** Cyan Nexora, la couleur signature. */
val NexoraCyan = Color(0xFF00C8F0)

/** Thème « Cosmos » : les couleurs et dégradés du logo Lunar TV (nuit bleu profond, halos violets, violet → cyan). */
val CosmosViolet = Color(0xFF7C4DFF)

/** Thème « Azur » : bleu roi dominant, touches de jaune or. */
val AzurBlue = Color(0xFF2F6BFF)

/** Thème « Miel » : miel doré sur une nuit violette. */
val MielHoney = Color(0xFFF2A93B)

/** Thèmes « Noir violet » et « Noir bleu » : fond entièrement noir, avec une seule couleur vive. */
val NoirViolet = Color(0xFF8F3DFF)
val NoirBlue = Color(0xFF0F6BFF)

/** Couleurs de thème proposées dans Réglages → Apparence. Le numéro choisi est enregistré : toujours ajouter à la fin. */
val ACCENTS = listOf(
    "Cyan" to NexoraCyan,
    "Bleu" to Color(0xFF4C7DFF),
    "Violet" to Color(0xFFA855F7),
    "Vert" to Color(0xFF22C55E),
    "Orange" to Color(0xFFF59E0B),
    "Rose" to Color(0xFFFF4D8D),
    "Cosmos" to CosmosViolet,
    "Azur" to AzurBlue,
    "Miel" to MielHoney,
    "Noir violet" to NoirViolet,
    "Noir bleu" to NoirBlue,
)

/** Coche posée sur la pastille d'un thème : blanche sur les couleurs foncées. */
fun checkColor(c: Color): Color = if (c == CosmosViolet || c == AzurBlue || c == NoirViolet || c == NoirBlue) Color.White else Color.Black

/** Pastille d'un thème dans les réglages : un dégradé pour les thèmes à deux couleurs, sinon null. */
fun swatchFor(c: Color): androidx.compose.ui.graphics.Brush? = when (c) {
    CosmosViolet -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFB23CFF), Color(0xFF5B5BFF), Color(0xFF00E5FF)))
    AzurBlue -> androidx.compose.ui.graphics.Brush.linearGradient(0.0f to Color(0xFF1E4BDB), 0.6f to AzurBlue, 0.6f to Color(0xFFFFC93C), 1f to Color(0xFFFFC93C))
    MielHoney -> androidx.compose.ui.graphics.Brush.linearGradient(0.0f to Color(0xFF7B3FE4), 0.5f to Color(0xFF7B3FE4), 0.5f to MielHoney, 1f to Color(0xFFFFC861))
    NoirViolet -> androidx.compose.ui.graphics.Brush.linearGradient(0.0f to Color.Black, 0.5f to Color.Black, 0.5f to NoirViolet, 1f to Color(0xFFB06CFF))
    NoirBlue -> androidx.compose.ui.graphics.Brush.linearGradient(0.0f to Color.Black, 0.5f to Color.Black, 0.5f to NoirBlue, 1f to Color(0xFF4A9DFF))
    else -> null
}

/** Vrai quand le thème actif a un fond dessiné en dégradé (Cosmos, Azur, Miel). */
val IsCosmos: Boolean get() = paletteState.backdrop != null

/** Fond dessiné d'un thème : dégradé vertical et halos de couleur (position relative, rayon relatif). */
class Backdrop(val top: Color, val bottom: Color, val glows: List<Glow>)
class Glow(val color: Color, val alpha: Float, val x: Float, val y: Float, val radius: Float)

/**
 * Toutes les couleurs de l'appli pour un thème : accent, fonds, panneaux, halos… Le cyan garde les valeurs
 * de la charte « Cyan Premium » ; les autres thèmes en sont déclinés automatiquement (mêmes contrastes,
 * teintés de la couleur choisie).
 */
class Palette(
    val accent: Color, val accentDeep: Color, val accentBright: Color, val accentStart: Color,
    val bg: Color, val rail: Color, val surface2: Color, val separator: Color,
    val abyss: Color, val petrol: Color, val petrolLight: Color, val steel: Color, val onAccent: Color,
    val guideSelected: Color, val guideNow: Color, val glowCore: Color,
    val cardTop: Color, val cardBottom: Color, val switchTrack: Color, val mutedBorder: Color, val mutedText: Color,
    /** Rotation de teinte à appliquer au logo cyan (degrés, 0 pour le cyan). */
    val logoHueShift: Float,
    /** Fond dessiné (Cosmos, Azur, Miel) ; null : fond uni. */
    val backdrop: Backdrop? = null,
    /** Dégradé des sélections (menus, catégories) ; null : accent → accent foncé. */
    val selectionColors: List<Color>? = null,
    /** Dégradé du bouton Lecture ; null : accentStart → accentBright. */
    val playColors: List<Color>? = null,
    /** Texte et icône du bouton Lecture. */
    val onPlay: Color = onAccent,
    /** Textes et icônes de la couleur du thème (« Fermer », « Organiser », chaîne en cours) : à éclaircir si l'accent est trop foncé pour être lu. */
    val accentText: Color = accent,
    /** Dégradé derrière le logo d'une chaîne. */
    val logoTile: List<Color> = listOf(Color(0xFF1B2633), Color(0xFF0B1118)),
)

private val COSMOS_PALETTE = Palette(
    accent = CosmosViolet,                 // violet électrique
    accentDeep = Color(0xFF2A1B7A),        // indigo profond
    accentBright = Color(0xFF00E5FF),      // cyan du bouton lecture : titres, contours, reflets
    accentStart = Color(0xFFB23CFF),       // violet-magenta : début du dégradé du bouton Lecture
    bg = Color(0xFF07061C),                // nuit bleu profond
    rail = Color(0xFF0C0A28),
    surface2 = Color(0xFF17133A),
    separator = Color(0xFF27214F),
    abyss = Color(0xFF04031A),
    petrol = Color(0xFF0E0B33),
    petrolLight = Color(0xFF1E1757),
    steel = Color(0xFF4B3F8F),
    onAccent = Color.White,
    guideSelected = Color(0xFF8F6BFF),
    guideNow = Color(0xFF2E2280),
    glowCore = Color(0xFFE6DDFF),          // blanc lavande du croissant
    cardTop = Color(0xFF15123A),
    cardBottom = Color(0xFF0A0822),
    switchTrack = Color(0xFF1C1840),
    mutedBorder = Color(0xFF3B3570),
    mutedText = Color(0xFF9C94C8),
    logoHueShift = 0f,
    backdrop = Backdrop(
        Color(0xFF07061C), Color(0xFF0A0830),
        listOf(
            Glow(Color(0xFF5B1FD6), 0.45f, 1f, 0f, 0.55f),
            Glow(Color(0xFF4A12C8), 0.40f, 0f, 1f, 0.45f),
            Glow(Color(0xFF1A2BD6), 0.18f, 0.35f, 0.55f, 0.5f),
        ),
    ),
    selectionColors = listOf(Color(0xFF9A3CF7), Color(0xFF5B4BFF), Color(0xFF2F5BFF)),
    playColors = listOf(Color(0xFFB23CFF), Color(0xFF5B5BFF), Color(0xFF00C8F0)),
)

/** Azur : bleu roi dominant (fonds, sélections), jaune or pour le bouton Lecture, les titres et les contours. */
private val AZUR_PALETTE = Palette(
    accent = AzurBlue,
    accentDeep = Color(0xFF0B2A7A),
    accentBright = Color(0xFFFFC93C),      // jaune or : titres, contours, reflets
    accentStart = Color(0xFFFFB300),
    bg = Color(0xFF050B1E),
    rail = Color(0xFF0A1430),
    surface2 = Color(0xFF13204A),
    separator = Color(0xFF1F2F5E),
    abyss = Color(0xFF030816),
    petrol = Color(0xFF0A1A3F),
    petrolLight = Color(0xFF16306B),
    steel = Color(0xFF3A5598),
    onAccent = Color.White,
    guideSelected = Color(0xFF5B8CFF),
    guideNow = Color(0xFF1D3C8F),
    glowCore = Color(0xFFFFF1C2),
    cardTop = Color(0xFF11204A),
    cardBottom = Color(0xFF080F26),
    switchTrack = Color(0xFF15224A),
    mutedBorder = Color(0xFF34477A),
    mutedText = Color(0xFF93A3C8),
    logoHueShift = 0f,
    backdrop = Backdrop(
        Color(0xFF040A1C), Color(0xFF071538),
        listOf(
            Glow(Color(0xFF1F5BFF), 0.38f, 1f, 0f, 0.55f),
            Glow(Color(0xFF0E3BB0), 0.30f, 0f, 1f, 0.45f),
            Glow(Color(0xFFFFB300), 0.08f, 0.35f, 0.6f, 0.45f),
        ),
    ),
    selectionColors = listOf(Color(0xFF3A78FF), Color(0xFF1E4BDB), Color(0xFF1638A8)),
    playColors = listOf(Color(0xFFFFB300), Color(0xFFFFD54A)),
    onPlay = Color(0xFF0A1430),
)

/** Miel : miel doré (accent, bouton Lecture, contours) sur une nuit violette (fonds, sélections). */
private val MIEL_PALETTE = Palette(
    accent = MielHoney,
    accentDeep = Color(0xFF7A4A0E),
    accentBright = Color(0xFFFFC861),      // miel clair : titres, contours, reflets
    accentStart = Color(0xFFE8912A),
    bg = Color(0xFF0E0818),
    rail = Color(0xFF170C28),
    surface2 = Color(0xFF24143D),
    separator = Color(0xFF34204F),
    abyss = Color(0xFF08040F),
    petrol = Color(0xFF1A0E2E),
    petrolLight = Color(0xFF2E1A4D),
    steel = Color(0xFF5A3F85),
    onAccent = Color(0xFF1A0B2E),          // texte sombre sur le miel
    guideSelected = Color(0xFFF5B54E),
    guideNow = Color(0xFF4A2A7A),
    glowCore = Color(0xFFFFF0D2),
    cardTop = Color(0xFF20123A),
    cardBottom = Color(0xFF110A20),
    switchTrack = Color(0xFF22143A),
    mutedBorder = Color(0xFF4A3670),
    mutedText = Color(0xFFA898C4),
    logoHueShift = 0f,
    backdrop = Backdrop(
        Color(0xFF0C0716), Color(0xFF160A2A),
        listOf(
            Glow(Color(0xFF7B2FE0), 0.40f, 1f, 0f, 0.55f),
            Glow(Color(0xFF4A1FA0), 0.32f, 0f, 1f, 0.45f),
            Glow(Color(0xFFF2A93B), 0.12f, 0.3f, 0.6f, 0.45f),
        ),
    ),
    selectionColors = listOf(Color(0xFF8E4BF0), Color(0xFF6A2FD0), Color(0xFF4A1FA0)),
    playColors = listOf(Color(0xFFE8912A), Color(0xFFFFC861)),
)

/** Noir violet : fond noir pur, panneaux anthracite, tout le reste en violet. */
private val NOIR_VIOLET_PALETTE = Palette(
    accent = NoirViolet,
    accentDeep = Color(0xFF3B0F7A),
    accentBright = Color(0xFFC491FF),      // violet clair : titres, icônes, contour de la sélection à la télécommande
    accentStart = Color(0xFF6A1FE0),
    bg = Color.Black,
    rail = Color(0xFF08070B),
    surface2 = Color(0xFF1A1722),
    separator = Color(0xFF2C2836),
    abyss = Color(0xFF030204),
    petrol = Color(0xFF0C0A12),
    petrolLight = Color(0xFF1D1828),
    steel = Color(0xFF514A66),
    onAccent = Color.White,
    guideSelected = NoirViolet,
    guideNow = Color(0xFF3A1A78),
    glowCore = Color(0xFFF1E6FF),
    cardTop = Color(0xFF16131D),
    cardBottom = Color(0xFF08070A),
    switchTrack = Color(0xFF1F1B28),
    mutedBorder = Color(0xFF423C50),
    mutedText = Color(0xFFA29CB2),
    logoHueShift = 0f,
    selectionColors = listOf(Color(0xFF8433F5), Color(0xFF5E1DD0), Color(0xFF3F1190)),
    playColors = listOf(Color(0xFF6A1FE0), Color(0xFF9D42FF)),
    accentText = Color(0xFFC491FF),
    logoTile = listOf(Color(0xFF211D2B), Color(0xFF0D0B12)),
)

/** Noir bleu : la même chose en bleu électrique. */
private val NOIR_BLUE_PALETTE = Palette(
    accent = NoirBlue,
    accentDeep = Color(0xFF0A2F7A),
    accentBright = Color(0xFF66B5FF),      // bleu clair : titres, icônes, contour de la sélection à la télécommande
    accentStart = Color(0xFF0B4FE0),
    bg = Color.Black,
    rail = Color(0xFF07080B),
    surface2 = Color(0xFF151A23),
    separator = Color(0xFF272D39),
    abyss = Color(0xFF020304),
    petrol = Color(0xFF090C12),
    petrolLight = Color(0xFF141C29),
    steel = Color(0xFF485368),
    onAccent = Color.White,
    guideSelected = NoirBlue,
    guideNow = Color(0xFF123B80),
    glowCore = Color(0xFFE3F1FF),
    cardTop = Color(0xFF12161E),
    cardBottom = Color(0xFF07080B),
    switchTrack = Color(0xFF1A1F29),
    mutedBorder = Color(0xFF3A4252),
    mutedText = Color(0xFF98A1B3),
    logoHueShift = 0f,
    selectionColors = listOf(Color(0xFF1262F0), Color(0xFF0C45BE), Color(0xFF082C80)),
    playColors = listOf(Color(0xFF0B4FE0), Color(0xFF1473FF)),
    accentText = Color(0xFF66B5FF),
    logoTile = listOf(Color(0xFF1B212C), Color(0xFF0A0D12)),
)

private val CYAN_PALETTE = Palette(
    accent = NexoraCyan, accentDeep = Color(0xFF005B78), accentBright = Color(0xFF00E5FF), accentStart = Color(0xFF168BFF),
    bg = Color(0xFF080A0F), rail = Color(0xFF10141D), surface2 = Color(0xFF191F2B), separator = Color(0xFF252C38),
    abyss = Color(0xFF020B12), petrol = Color(0xFF071923), petrolLight = Color(0xFF102B38), steel = Color(0xFF344D60),
    onAccent = Color(0xFF04121A), guideSelected = Color(0xFF5DB6E0), guideNow = Color(0xFF1D4A66), glowCore = Color(0xFFD6FBFF),
    cardTop = Color(0xFF14222E), cardBottom = Color(0xFF0A121A), switchTrack = Color(0xFF1A2330),
    mutedBorder = Color(0xFF3A4555), mutedText = Color(0xFF8A96A6),
    logoHueShift = 0f,
)

private fun hsv(h: Float, s: Float, v: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

private fun hueOf(c: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return hsv[0]
}

private fun paletteFor(accent: Color): Palette {
    if (accent == NexoraCyan) return CYAN_PALETTE
    if (accent == CosmosViolet) return COSMOS_PALETTE
    if (accent == AzurBlue) return AZUR_PALETTE
    if (accent == MielHoney) return MIEL_PALETTE
    if (accent == NoirViolet) return NOIR_VIOLET_PALETTE
    if (accent == NoirBlue) return NOIR_BLUE_PALETTE
    val h = hueOf(accent)
    return Palette(
        accent = accent,
        accentDeep = lerp(accent, Color.Black, 0.6f),
        accentBright = lerp(accent, Color.White, 0.22f),
        accentStart = lerp(hsv(h - 18f, 0.85f, 1f), accent, 0.35f),
        bg = hsv(h, 0.48f, 0.06f),
        rail = hsv(h, 0.42f, 0.115f),
        surface2 = hsv(h, 0.38f, 0.17f),
        separator = hsv(h, 0.30f, 0.22f),
        abyss = hsv(h, 0.85f, 0.07f),
        petrol = hsv(h, 0.75f, 0.135f),
        petrolLight = hsv(h, 0.66f, 0.22f),
        steel = hsv(h, 0.42f, 0.38f),
        onAccent = hsv(h, 0.85f, 0.10f),
        guideSelected = lerp(accent, Color.White, 0.35f),
        guideNow = hsv(h, 0.70f, 0.40f),
        glowCore = lerp(accent, Color.White, 0.82f),
        cardTop = hsv(h, 0.55f, 0.18f),
        cardBottom = hsv(h, 0.60f, 0.10f),
        switchTrack = hsv(h, 0.35f, 0.19f),
        mutedBorder = hsv(h, 0.25f, 0.33f),
        mutedText = hsv(h, 0.15f, 0.65f),
        logoHueShift = h - hueOf(NexoraCyan),
    )
}

private var paletteState by mutableStateOf(CYAN_PALETTE)

/** Thème actuel (change dès qu'on le modifie dans les réglages). */
val P: Palette get() = paletteState

/** Couleur d'accent actuelle. */
val Accent: Color get() = paletteState.accent

/** Bas du dégradé « sélection active » (#005B78 pour le cyan). */
val AccentDeep: Color get() = paletteState.accentDeep

/** Accent lumineux : contours et effets lumineux (#00E5FF pour le cyan). */
val AccentBright: Color get() = paletteState.accentBright

/** Accent des textes et des icônes : le même, sauf sur les thèmes où il serait trop foncé pour être lu. */
val AccentText: Color get() = paletteState.accentText

/** Début du dégradé du bouton Lecture (#168BFF pour le cyan). */
val AccentStart: Color get() = paletteState.accentStart

fun applyAccent(i: Int) {
    paletteState = paletteFor(ACCENTS.getOrElse(i) { ACCENTS[0] }.second)
}

/** Facteurs de taille du texte : petite, moyenne, grande, très grande. */
val TEXT_SCALES = listOf(0.9f, 1f, 1.15f, 1.3f)

// Fonds et panneaux : suivent le thème choisi
val Bg: Color get() = paletteState.bg                   // Noir cinéma
val RailBg: Color get() = paletteState.rail             // Noir graphite (menu latéral)
val Surface1: Color get() = paletteState.rail
val Surface2: Color get() = paletteState.surface2       // Ardoise profonde (cartes)
val Surface3: Color get() = paletteState.separator      // Gris séparateur
val Separator: Color get() = paletteState.separator
val Abyss: Color get() = paletteState.abyss             // Noir abyssal
val Petrol: Color get() = paletteState.petrol           // Pétrole sombre (panneaux)
val PetrolLight: Color get() = paletteState.petrolLight // Pétrole clair (cartes, survol)
val Steel: Color get() = paletteState.steel             // Acier (barres inactives)
val TextMain = Color(0xFFF5F7FA)      // Blanc premium
val TextDim = Color(0xFFA1A8B8)       // Gris argent
val OnAccent: Color get() = paletteState.onAccent // Texte sur fond d'accent
/** Étoile des favoris. */
val Gold = Color(0xFFFFC94D)
val LiveRed = Color(0xFFEF4444)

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
            primary = AccentText, // liens, champs de texte, boutons ronds ; les boutons pleins gardent l'accent (FilledButton)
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
            outline = lerp(Separator, Color.White, 0.18f),
            outlineVariant = Separator,
            error = LiveRed,
        ),
        typography = NexoraTypography,
        content = content,
    )
}
