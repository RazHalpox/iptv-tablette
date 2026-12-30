package com.razhalpox.iptvtablette.apple

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.razhalpox.iptvtablette.ui.LocalIsPhone

/** Téléphone, iPad tenu debout ou petite fenêtre. */
@Composable
fun ecranEtroit(): Boolean = LocalIsPhone.current || LocalConfiguration.current.screenWidthDp < 1000

/** iPhone tenu couché : le contenu évite l'encoche, sur le côté de l'écran. */
@Composable
fun Modifier.sansEncoche(): Modifier = windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

/** L'écran entier en pixels, et ce que les barres, l'encoche et le clavier en cachent (tenu à jour par Appli.Ecran). */
internal object PlaceEcran {
    var taille by mutableStateOf(IntSize.Zero)
    var marges by mutableStateOf<WindowInsets?>(null)
}

/**
 * Fenêtre jamais plus grande que la place libre. Sur iPhone et iPad, Compose oublie parfois cette limite pour la première
 * fenêtre ouverte après une rotation : le texte du milieu n'avait alors plus aucune place, et disparaissait.
 * [normale] : largeur habituelle d'une petite fenêtre ; sinon, tout l'écran est permis.
 */
fun Modifier.dansLEcran(normale: Boolean = false): Modifier = layout { contenu, c ->
    val marges = PlaceEcran.marges
    val ecran = PlaceEcran.taille
    val limites = if (marges == null || ecran == IntSize.Zero) c else {
        val petit = minOf(ecran.width, ecran.height).toDp()
        val largeur = minOf(
            ecran.width - marges.getLeft(this, layoutDirection) - marges.getRight(this, layoutDirection),
            if (!normale) Int.MAX_VALUE else (if (petit >= 600.dp) 580.dp else if (petit >= 480.dp) 440.dp else 320.dp).roundToPx(),
        ).coerceAtLeast(1)
        val hauteur = (ecran.height - marges.getTop(this) - marges.getBottom(this)).coerceAtLeast(1)
        c.copy(
            minWidth = minOf(c.minWidth, largeur), maxWidth = minOf(c.maxWidth, largeur),
            minHeight = minOf(c.minHeight, hauteur), maxHeight = minOf(c.maxHeight, hauteur),
        )
    }
    val p = contenu.measure(limites)
    layout(p.width, p.height) { p.place(0, 0) }
}
