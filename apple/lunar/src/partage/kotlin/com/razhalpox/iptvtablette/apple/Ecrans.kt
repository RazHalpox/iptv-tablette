package com.razhalpox.iptvtablette.apple

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.razhalpox.iptvtablette.ui.LocalIsPhone

/** Téléphone, iPad tenu debout ou petite fenêtre. */
@Composable
fun ecranEtroit(): Boolean = LocalIsPhone.current || LocalConfiguration.current.screenWidthDp < 1000

/** iPhone tenu couché : le contenu évite l'encoche, sur le côté de l'écran. */
@Composable
fun Modifier.sansEncoche(): Modifier = windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
