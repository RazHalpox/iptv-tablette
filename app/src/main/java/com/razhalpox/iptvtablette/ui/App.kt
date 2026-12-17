package com.razhalpox.iptvtablette.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.razhalpox.iptvtablette.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.player.PlayerScreen

@Composable
fun AppRoot(vm: AppViewModel) {
    val screen = vm.current
    val holder = rememberSaveableStateHolder()

    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    // Sur l'écran principal, « retour » ramène d'abord à l'accueil
    BackHandler(enabled = vm.stack.size <= 1 && screen is Screen.Main && vm.tab != Tab.HOME) { vm.tab = Tab.HOME }

    // Chaque écran ouvert a sa propre mémoire : relancer le lecteur ou rouvrir un écran repart toujours de zéro
    val key = screenKey(screen)
    val openKeys = vm.stack.map { screenKey(it) }
    val knownKeys = remember { mutableSetOf<String>() }
    DisposableEffect(openKeys) {
        (knownKeys - openKeys.toSet()).forEach { holder.removeState(it) }
        knownKeys.retainAll(openKeys.toSet())
        knownKeys.addAll(openKeys)
        onDispose { }
    }

    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * TEXT_SCALES.getOrElse(vm.textScale) { 1f })
    CompositionLocalProvider(LocalDensity provides scaled) {
    Surface(color = Bg, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
        holder.SaveableStateProvider(key) {
            when (screen) {
                is Screen.Setup -> Box(Modifier.safeDrawingPadding()) { SetupScreen(vm, screen.editIndex) }
                Screen.Main -> Box(Modifier.safeDrawingPadding()) { MainScreen(vm) }
                is Screen.Player -> PlayerScreen(vm, screen.request)
                is Screen.MovieDetail -> Box(Modifier.safeDrawingPadding()) { MovieDetailScreen(vm, screen.movie) }
                is Screen.SeriesDetail -> Box(Modifier.safeDrawingPadding()) { SeriesDetailScreen(vm, screen.series) }
                is Screen.Replay -> Box(Modifier.safeDrawingPadding()) { ReplayScreen(vm, screen.channel) }
            }
        }
    }
    }
}

private fun screenKey(s: Screen): String = when (s) {
    Screen.Main -> "main"
    else -> s.javaClass.simpleName + "@" + System.identityHashCode(s)
}

private fun iconFor(t: Tab): ImageVector = when (t) {
    Tab.HOME -> Icons.Filled.Home
    Tab.LIVE -> Icons.Filled.LiveTv
    Tab.GUIDE -> Icons.Filled.DateRange
    Tab.MOVIES -> Icons.Filled.Movie
    Tab.SERIES -> Icons.Filled.Tv
    Tab.FAVORITES -> Icons.Filled.Star
    Tab.SEARCH -> Icons.Filled.Search
    Tab.SETTINGS -> Icons.Filled.Settings
}

@Composable
fun MainScreen(vm: AppViewModel) {
    val tabHolder = rememberSaveableStateHolder()
    Row(Modifier.fillMaxSize()) {
        NavigationRail(
            containerColor = Surface1,
            modifier = Modifier.fillMaxHeight(),
            header = {
                Image(
                    painter = painterResource(R.drawable.logo_nexora),
                    contentDescription = "Nexora",
                    modifier = Modifier.size(60.dp),
                )
            },
        ) {
            Spacer(Modifier.height(8.dp))
            Tab.entries.forEach { t ->
                NavigationRailItem(
                    selected = vm.tab == t,
                    onClick = { vm.tab = t },
                    icon = { Icon(iconFor(t), contentDescription = t.label, modifier = Modifier.size(26.dp)) },
                    label = { Text(t.label, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = Color.Black,
                        selectedTextColor = Accent,
                        indicatorColor = Accent,
                        unselectedIconColor = TextDim,
                        unselectedTextColor = TextDim,
                    ),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            if (vm.parentalPin.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                var askPin by remember { mutableStateOf(false) }
                IconButton(onClick = { if (vm.parentalUnlocked) vm.relockParental() else askPin = true }) {
                    Icon(
                        if (vm.parentalUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = if (vm.parentalUnlocked) "Reverrouiller" else "Déverrouiller le contrôle parental",
                        tint = if (vm.parentalUnlocked) LiveRed else TextDim,
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (askPin) {
                    PinDialog(
                        title = "Déverrouiller le contrôle parental",
                        onDismiss = { askPin = false },
                        onPin = { pin -> vm.unlockParental(pin).also { if (it) askPin = false } },
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            val msg = vm.loadingMessage
            if (msg != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
                Text(msg, color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            UpdateBanner(vm)
            val err = vm.error
            if (err != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(LiveRed.copy(alpha = 0.2f))
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(err, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.error = null }) { Icon(Icons.Filled.Close, contentDescription = "Fermer") }
                }
            }
            Box(Modifier.weight(1f)) {
                tabHolder.SaveableStateProvider(vm.tab.name) {
                    when (vm.tab) {
                        Tab.HOME -> HomeScreen(vm)
                        Tab.LIVE -> LiveScreen(vm)
                        Tab.GUIDE -> GuideScreen(vm)
                        Tab.MOVIES -> MoviesScreen(vm)
                        Tab.SERIES -> SeriesScreen(vm)
                        Tab.FAVORITES -> FavoritesScreen(vm)
                        Tab.SEARCH -> SearchScreen(vm)
                        Tab.SETTINGS -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}
