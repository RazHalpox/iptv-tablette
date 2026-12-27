package com.razhalpox.iptvtablette.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.razhalpox.iptvtablette.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.razhalpox.iptvtablette.player.PlayerScreen

@Composable
fun AppRoot(vm: AppViewModel) {
    val screen = vm.current
    val holder = rememberSaveableStateHolder()

    BackHandler(enabled = vm.stack.size > 1) { if (screen is Screen.Setup) vm.cancelConnect(); vm.back() }
    // Sur l'écran principal, « retour » ramène d'abord à l'accueil
    BackHandler(enabled = vm.stack.size <= 1 && screen is Screen.Main && vm.tab != Tab.HOME) { vm.tab = Tab.HOME }
    // Sur l'accueil, il quitte l'appli : un premier appui prévient, le second ferme (réglage)
    val activity = LocalContext.current.findActivityOrNull() as? com.razhalpox.iptvtablette.MainActivity
    var leaveAsked by remember { mutableStateOf(false) }
    LaunchedEffect(leaveAsked) { if (leaveAsked) { kotlinx.coroutines.delay(3000); leaveAsked = false } }
    BackHandler(enabled = vm.confirmExit && vm.stack.size <= 1 && screen is Screen.Main && vm.tab == Tab.HOME) {
        if (leaveAsked) { leaveAsked = false; activity?.leave() } else leaveAsked = true
    }
    // Minuterie de veille arrivée au bout : l'appli se ferme, l'appareil peut s'endormir
    LaunchedEffect(vm.sleepNow) {
        if (vm.sleepNow) { vm.sleepNow = false; activity?.finishAndRemoveTask() }
    }
    // Retour d'une autre appli (fichier, voix…). Le lecteur, lui, s'en occupe au moment de reprendre la chaîne
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (vm.current !is Screen.Player) vm.leaving = false }
    var okHeld by remember { mutableStateOf(false) } // OK qui vient de répondre à « Continuer » : son relâchement ne doit rien faire d'autre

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

    TvAdaptation {
    PhoneAdaptation {
    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * TEXT_SCALES.getOrElse(vm.textScale) { 1f })
    CompositionLocalProvider(LocalDensity provides scaled) {
    Surface(
        color = if (IsCosmos) Color.Transparent else Bg, contentColor = TextMain,
        modifier = Modifier
            .fillMaxSize()
            // Thème Cosmos : nuit bleu profond avec des halos violets dans les coins, comme le logo
            .then(if (IsCosmos) Modifier.drawBehind { drawCosmos() } else Modifier)
            .imePadding() // le clavier réduit la zone affichée au lieu de cacher les champs
            .onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
                if (code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER) {
                    if (okHeld) { if (!down) okHeld = false; return@onPreviewKeyEvent true }
                    if (down && vm.sleepSoon) { okHeld = true; vm.setSleep(0); return@onPreviewKeyEvent true }
                }
                // Touche « Guide » de la télécommande : guide TV, depuis n'importe quel écran (le lecteur s'arrête)
                if (!vm.isGuideKey(e.nativeKeyEvent.keyCode) || vm.current is Screen.Setup) return@onPreviewKeyEvent false
                // En direct, c'est le lecteur qui ouvre son guide (la chaîne continue en petit)
                val cur = vm.current
                if (cur is Screen.Player && cur.request is com.razhalpox.iptvtablette.data.PlayRequest.Live) return@onPreviewKeyEvent false
                if (down) vm.openGuide()
                true
            },
    ) {
        holder.SaveableStateProvider(key) {
            when (screen) {
                is Screen.Setup -> Box(Modifier.safeDrawingPadding()) { SetupScreen(vm, screen.editIndex) }
                // Tablette / TV : le menu de gauche descend jusqu'en bas de l'écran (sous la barre de gestes),
                // seul le contenu évite les barres système
                Screen.Main -> Box(if (LocalIsPhone.current) Modifier.safeDrawingPadding() else Modifier) { MainScreen(vm) }
                is Screen.Player -> PlayerScreen(vm, screen.request)
                is Screen.MovieDetail -> Box(Modifier.safeDrawingPadding()) { MovieDetailScreen(vm, screen.movie) }
                is Screen.SeriesDetail -> Box(Modifier.safeDrawingPadding()) { SeriesDetailScreen(vm, screen.series) }
                is Screen.Replay -> Box(Modifier.safeDrawingPadding()) { ReplayScreen(vm, screen.channel) }
                is Screen.Actor -> Box(Modifier.safeDrawingPadding()) { ActorScreen(vm, screen.person) }
                is Screen.Multi -> com.razhalpox.iptvtablette.player.MultiScreen(vm, screen.channel)
                is Screen.Similar -> Box(Modifier.safeDrawingPadding()) { SimilarScreen(vm, screen.movie, screen.series) }
            }
        }
        // Nouvelle version. Dessinée ici, dans l'adaptation TV : sinon la fenêtre ne sait pas qu'elle est sur un
        // boîtier et n'affiche aucun contour de sélection.
        // Aussi sur l'écran d'ajout de playlist : un nouvel utilisateur bloqué là reçoit quand même les correctifs
        // Un rappel passe avant : la fenêtre de mise à jour, arrivée quelques secondes après, le cachait
        val due by com.razhalpox.iptvtablette.data.Recordings.due.collectAsState()
        val reminder = due?.takeIf { !vm.inPip && it.stop > System.currentTimeMillis() }
        if ((screen is Screen.Main || screen is Screen.Setup) && vm.sortWizard == 0 && reminder == null) UpdateDialog(vm)
        if (reminder != null) ReminderDialog(vm, reminder) { com.razhalpox.iptvtablette.data.Recordings.due.value = null }
        if (leaveAsked) BottomNotice("Appuie encore sur Retour pour quitter")
        else vm.notice?.let { BottomNotice(it, bottom = if (LocalIsPhone.current && screen is Screen.Main) 92.dp else 34.dp) } // au-dessus du menu du téléphone
        LaunchedEffect(vm.notice) { if (vm.notice != null) { kotlinx.coroutines.delay(4000); vm.notice = null } }
        if (vm.sleepSoon && !vm.inPip) {
            BottomNotice(
                if (LocalIsTv.current) "Minuterie : Lunar TV se ferme dans moins d'une minute. OK pour continuer." else "Minuterie : Lunar TV se ferme dans moins d'une minute.",
                "Continuer".takeIf { !LocalIsTv.current }, bottom = if (screen is Screen.Player) 124.dp else 34.dp, // au-dessus des commandes du lecteur
            ) { vm.setSleep(0) }
        }
        // Assistant de tri après l'ajout d'une playlist
        if (vm.sortWizard > 0 && vm.catalog != null && vm.stack.lastOrNull() is Screen.Main) SortWizard(vm)
        vm.crashMessage?.let { msg ->
            NxDialog(
                onDismissRequest = { vm.crashMessage = null },
                containerColor = Surface2,
                title = { Text("Lunar TV s'est fermé de façon inattendue") },
                text = {
                    ScrollText(msg, fontSize = 13.sp, lineHeight = 18.sp)
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { vm.crashMessage = null }, modifier = Modifier.initialFocus().focusRing(20.dp)) { Text("Fermer") }
                },
            )
        }
    }
    }
    }
    }
}

/** Message en bas de l'écran, par-dessus tout le reste, avec un bouton facultatif. */
@Composable
private fun BottomNotice(text: String, action: String? = null, bottom: androidx.compose.ui.unit.Dp = 34.dp, onAction: () -> Unit = {}) {
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(start = 24.dp, end = 24.dp, bottom = bottom),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val shape = RoundedCornerShape(16.dp)
        Row(
            Modifier
                .clip(shape)
                .background(Color(0xF2101722))
                .border(1.dp, AccentBright.copy(alpha = 0.6f), shape)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = Color.White, fontSize = 17.sp, lineHeight = 23.sp, modifier = Modifier.weight(1f, fill = false))
            if (action != null) {
                Spacer(Modifier.width(18.dp))
                PrimaryButton(action, onAction, height = 42.dp)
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
    Tab.SPORT -> Icons.Filled.EmojiEvents
    Tab.MOVIES -> Icons.Filled.Movie
    Tab.SERIES -> Icons.Filled.Tv
    Tab.FAVORITES -> Icons.Filled.Star
    Tab.SEARCH -> Icons.Filled.Search
    Tab.SETTINGS -> Icons.Filled.Settings
}

@Composable
fun MainScreen(vm: AppViewModel) {
    val tabHolder = rememberSaveableStateHolder()
    if (LocalIsPhone.current) {
        // Téléphone : le contenu au-dessus, le menu en bas
        Column(Modifier.fillMaxSize()) {
            MainContent(vm, tabHolder, Modifier.weight(1f))
            CapTextScale { PhoneTabBar(vm) }
        }
    } else {
        // Façon TiviMate : dans TV en direct, Films et Séries, le menu s'efface et les catégories prennent sa place.
        // Retour (ou Gauche à la télécommande, ou le bouton menu) le fait revenir.
        val collapsed = vm.tab in COLLAPSING_TABS && vm.railCollapsed
        if (LocalIsTv.current) {
            // Retour d'une fiche ou du lecteur : la sélection revient sur l'élément ouvert (returnFocus).
            // S'il n'est plus à l'écran (liste modifiée…), elle va dans le contenu plutôt que nulle part.
            LaunchedEffect(vm.returnTo) {
                if (vm.returnTo == null) return@LaunchedEffect
                kotlinx.coroutines.delay(1600)
                vm.returnTo = null
                vm.focusContent++
            }
            // Menu effacé et rien à retrouver : sélection sur les catégories
            LaunchedEffect(Unit) { if (vm.returnTo == null && collapsed) vm.focusContent++ }
        }
        BackHandler(enabled = collapsed && vm.stack.size <= 1) { vm.railCollapsed = false }
        // Animation légère : la mise en page change une seule fois, le glissement est fait par la carte graphique
        // (aucun recalcul de l'écran à chaque image, indispensable sur les boîtiers TV peu puissants)
        val isTv = LocalIsTv.current
        val progressState = androidx.compose.animation.core.animateFloatAsState(
            if (collapsed) 1f else 0f,
            androidx.compose.animation.core.tween(if (isTv) 200 else 260, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "menu",
        )
        val railW = RAIL_WIDTH
        val railPx = with(LocalDensity.current) { railW.toPx() }
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                if (!collapsed) Spacer(Modifier.width(railW))
                val menu = if (collapsed) RailMenu(vm.tab.label) { vm.railCollapsed = false } else null
                androidx.compose.runtime.CompositionLocalProvider(LocalRailMenu provides menu) {
                    MainContent(
                        vm, tabHolder,
                        Modifier
                            .weight(1f)
                            .graphicsLayer {
                                val progress = progressState.value
                                translationX = if (collapsed) (1f - progress) * railPx else -progress * railPx
                            },
                    )
                }
            }
            // Le menu reste affiché le temps de glisser hors de l'écran
            // La position de l'animation n'est lue qu'au dessin (graphicsLayer) : l'écran n'est pas
            // recomposé à chaque image du glissement, seulement quand le menu finit de sortir.
            val railGone by remember { androidx.compose.runtime.derivedStateOf { progressState.value >= 1f } }
            if (!collapsed || !railGone) {
                Box(
                    Modifier
                        .width(railW)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val progress = progressState.value
                            translationX = -progress * railPx
                            alpha = 1f - progress * 0.5f
                        }
                ) { CapTextScale { SideRail(vm) } }
            }
        }
    }
}

/** Largeur du menu de gauche. */
val RAIL_WIDTH = 168.dp

/** Rubriques où le menu de gauche s'efface au profit des catégories. */
val COLLAPSING_TABS = setOf(Tab.LIVE, Tab.MOVIES, Tab.SERIES)

@Composable
private fun MainContent(vm: AppViewModel, tabHolder: androidx.compose.runtime.saveable.SaveableStateHolder, modifier: Modifier) {
    run {
        Column(modifier) {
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
                    IconButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.error = null }) { Icon(Icons.Filled.Close, contentDescription = "Fermer") }
                }
            }
            Box(Modifier.weight(1f)) {
                tabHolder.SaveableStateProvider(vm.tab.name) {
                    when (vm.tab) {
                        Tab.HOME -> HomeScreen(vm)
                        Tab.LIVE -> LiveScreen(vm)
                        Tab.MOVIES -> MoviesScreen(vm)
                        Tab.SERIES -> SeriesScreen(vm)
                        Tab.SPORT -> SportScreen(vm)
                        Tab.FAVORITES -> FavoritesScreen(vm)
                        Tab.SEARCH -> SearchScreen(vm)
                        Tab.SETTINGS -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}

/** Téléphone : menu des rubriques en bas de l'écran. */
@Composable
private fun PhoneTabBar(vm: AppViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(RailBg)
            .drawBehind { drawLine(Separator, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.5f) }
            .padding(horizontal = 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val sel = vm.tab == t
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { vm.tab = t }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .then(if (sel) Modifier.selection(14.dp, 8.dp) else Modifier)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(iconFor(t), contentDescription = t.label, tint = if (sel) Color.White else Color(0xFFB8C1CF), modifier = Modifier.size(22.dp))
                }
                Text(
                    PHONE_TAB_LABELS[t] ?: t.label, fontSize = 10.sp, maxLines = 1,
                    color = if (sel) AccentBright else TextDim,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private val PHONE_TAB_LABELS = mapOf(Tab.LIVE to "TV", Tab.SEARCH to "Chercher")

/** Menu latéral : logo, rubriques en pastilles, arc lumineux en bas. */
@Composable
private fun SideRail(vm: AppViewModel) {
    Box(
        Modifier
            .width(RAIL_WIDTH)
            .fillMaxHeight()
            .background(RailBg)
            .clipToBounds()
            .railArc()
            .drawBehind {
                // filet de séparation à droite
                drawLine(Separator, androidx.compose.ui.geometry.Offset(size.width - 1f, 0f), androidx.compose.ui.geometry.Offset(size.width - 1f, size.height), 1.5f)
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.logo_lunar),
                contentDescription = "Lunar TV",
                modifier = Modifier.padding(top = 18.dp, bottom = 10.dp).width(150.dp).height(58.dp),
            )
            val isTv = LocalIsTv.current
            val tabFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            // Au lancement, la sélection est sur la rubrique en cours (en revenant d'une fiche, elle retourne sur la fiche)
            LaunchedEffect(Unit) { if (isTv && vm.returnTo == null) tabFocus.requestWhenReady() }
            // Les rubriques défilent si l'écran est peu haut (petite tablette, texte très grand)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(top = 18.dp, bottom = 12.dp)
            ) {
            Tab.entries.forEach { t ->
                val sel = vm.tab == t
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .fillMaxWidth()
                        .then(if (sel) Modifier.focusRequester(tabFocus) else Modifier)
                        .then(if (sel) Modifier.selection(14.dp) else Modifier.clip(shape))
                        .clickable {
                            vm.tab = t
                            if (t in COLLAPSING_TABS) vm.railCollapsed = true
                            if (isTv) vm.focusContent++
                        }
                        .padding(start = 12.dp, end = 4.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        iconFor(t), contentDescription = null,
                        tint = if (sel) Color.White else Color(0xFFDCE3EC),
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        t.label, fontSize = 14.sp, maxLines = 2, lineHeight = 17.sp,
                        color = if (sel) Color.White else TextMain,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
            }
            if (vm.playlists.size > 1) {
                var choosing by remember { mutableStateOf(false) }
                Row(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { choosing = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = "Changer de playlist", tint = TextDim, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(vm.config?.displayName().orEmpty(), color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (choosing) PlaylistDialog(vm) { choosing = false }
            }
            if (vm.parentalPin.isNotEmpty()) {
                var askPin by remember { mutableStateOf(false) }
                IconButton(modifier = Modifier.focusRing(100.dp), onClick = { if (vm.parentalUnlocked) vm.relockParental() else askPin = true }) {
                    Icon(
                        if (vm.parentalUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = if (vm.parentalUnlocked) "Reverrouiller" else "Déverrouiller le contrôle parental",
                        tint = if (vm.parentalUnlocked) LiveRed else TextDim,
                    )
                }
                if (askPin) {
                    PinDialog(
                        title = "Déverrouiller le contrôle parental",
                        onDismiss = { askPin = false },
                        onPin = { pin -> vm.unlockParental(pin).also { if (it) askPin = false } },
                    )
                }
            }
        }
    }
}

/** Changement rapide de playlist, sans passer par les réglages. */
@Composable
private fun PlaylistDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Changer de playlist") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                vm.playlists.forEachIndexed { i, p ->
                    val on = i == vm.activeIndex
                    ActionRow(
                        if (on) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked, p.displayName(), modifier = Modifier.initialFocus(on),
                    ) { vm.setActivePlaylist(i); onDismiss() }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Fond des thèmes Cosmos, Azur et Miel (dessiné par la carte graphique, sans image). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCosmos() {
    val b = P.backdrop ?: return
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(b.top, b.bottom)))
    val r = maxOf(size.width, size.height)
    for (g in b.glows) {
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(g.color.copy(alpha = g.alpha), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * g.x, size.height * g.y), radius = r * g.radius,
            )
        )
    }
}
