package com.razhalpox.iptvtablette.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.view.KeyEvent as AndroidKey
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.ActionRow
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.CAT_ALL
import com.razhalpox.iptvtablette.ui.ChannelLogo
import com.razhalpox.iptvtablette.ui.LiveRed
import com.razhalpox.iptvtablette.ui.LocalIsPhone
import com.razhalpox.iptvtablette.ui.LocalIsTv
import com.razhalpox.iptvtablette.ui.NxChip
import com.razhalpox.iptvtablette.ui.NxDialog
import com.razhalpox.iptvtablette.ui.PrimaryButton
import com.razhalpox.iptvtablette.ui.Surface1
import com.razhalpox.iptvtablette.ui.Surface2
import com.razhalpox.iptvtablette.ui.TextDim
import com.razhalpox.iptvtablette.ui.focusRing
import com.razhalpox.iptvtablette.ui.initialFocus
import com.razhalpox.iptvtablette.ui.keepFocus
import com.razhalpox.iptvtablette.ui.okShowsKeyboard
import com.razhalpox.iptvtablette.ui.requestWhenReady
import com.razhalpox.iptvtablette.ui.tvKeyboard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// ======================= Multi-écrans : jusqu'à 4 chaînes en même temps =======================

private const val MAX_TILES = 4

/** Un des écrans, et la chaîne qu'il montre. */
private class Tile(val id: Int, channel: Channel) {
    var channel by mutableStateOf(channel)
}

/** Ce qu'on est en train de choisir dans la liste des chaînes. */
private sealed class Pick {
    data object Add : Pick()
    class Change(val tile: Int) : Pick()
}

/**
 * Plusieurs chaînes côte à côte. Le son est celui de l'écran entouré. Au doigt : un appui choisit l'écran, un second
 * ouvre son menu, deux appuis rapides le passent en plein écran. À la télécommande : flèches, puis OK pour le menu.
 */
@Composable
fun MultiScreen(vm: AppViewModel, first: Channel) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val tiles = remember { mutableStateListOf(Tile(0, first)) }
    var nextId by remember { mutableIntStateOf(1) }
    var selected by remember { mutableIntStateOf(0) }
    var big by remember { mutableStateOf(false) } // l'écran choisi en grand, les autres à côté
    var pick by remember { mutableStateOf<Pick?>(Pick.Add) } // on arrive en choisissant la deuxième chaîne
    var menu by remember { mutableStateOf(false) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    var labels by remember { mutableStateOf(true) } // noms des chaînes et barre du haut
    val root = remember { FocusRequester() }

    ImmersiveVideo()
    // Une seule demande de son pour tous les écrans : chacun la sienne, ils se couperaient l'un l'autre
    DisposableEffect(Unit) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .build()
        audio.requestAudioFocus(request)
        onDispose { audio.abandonAudioFocusRequest(request) }
    }
    fun touch() { labels = true; touchedAt = System.currentTimeMillis() }
    LaunchedEffect(touchedAt, pick, menu) {
        if (pick == null && !menu) { delay(4000); labels = false }
    }
    LaunchedEffect(pick == null, menu) { if (pick == null && !menu) { delay(60); try { root.requestFocus() } catch (_: IllegalStateException) { } } }
    BackHandler(enabled = pick != null) { pick = null; if (tiles.isEmpty()) vm.back() }

    fun choose(ch: Channel) {
        val p = pick
        pick = null
        touch()
        // Déjà à l'écran : on y va, au lieu d'ouvrir deux fois la même chaîne
        tiles.firstOrNull { it.channel.key == ch.key }?.let { selected = it.id; return }
        when (p) {
            is Pick.Change -> tiles.firstOrNull { it.id == p.tile }?.channel = ch
            else -> if (tiles.size < MAX_TILES) { tiles.add(Tile(nextId, ch)); selected = nextId; nextId++ }
        }
    }

    fun remove(id: Int) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return
        tiles.removeAt(i)
        if (tiles.isEmpty()) vm.back() else selected = tiles[i.coerceAtMost(tiles.lastIndex)].id
        if (tiles.size < 2) big = false
        touch()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value
            val h = maxHeight.value
            val rects = tileRects(tiles.size, w, h, if (big) tiles.indexOfFirst { it.id == selected }.coerceAtLeast(0) else -1)

            /** Écran voisin dans cette direction. */
            fun move(dx: Int, dy: Int) {
                val i = tiles.indexOfFirst { it.id == selected }
                val from = rects.getOrNull(i)?.center ?: return
                rects.indices.filter { k ->
                    val c = rects[k].center
                    if (dx != 0) (c.x - from.x) * dx > 1f && abs(c.x - from.x) >= abs(c.y - from.y) * 0.5f else (c.y - from.y) * dy > 1f
                }.minByOrNull { k -> (rects[k].center - from).getDistance() }?.let { selected = tiles[it].id }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .focusRequester(root)
                    .onKeyEvent { e ->
                        if (pick != null || menu) return@onKeyEvent false
                        val down = e.nativeKeyEvent.action == AndroidKey.ACTION_DOWN
                        when (e.nativeKeyEvent.keyCode) {
                            AndroidKey.KEYCODE_DPAD_LEFT -> if (down) { move(-1, 0); touch() }
                            AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) { move(1, 0); touch() }
                            AndroidKey.KEYCODE_DPAD_UP -> if (down) { move(0, -1); touch() }
                            AndroidKey.KEYCODE_DPAD_DOWN -> if (down) { move(0, 1); touch() }
                            // Au relâchement : sinon le même appui validerait la première ligne du menu
                            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> if (!down) { menu = true; touch() }
                            AndroidKey.KEYCODE_MENU -> if (!down) { if (tiles.size < MAX_TILES) pick = Pick.Add else menu = true }
                            else -> return@onKeyEvent false
                        }
                        true
                    }
                    .focusable(),
            ) {
                tiles.forEachIndexed { i, t ->
                    key(t.id) {
                        val r = rects[i]
                        MultiTile(
                            vm, t.channel, selected = t.id == selected, alone = tiles.size == 1, labels = labels,
                            Modifier.offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp),
                            onTap = { if (selected == t.id) menu = true else selected = t.id; touch() },
                            onDoubleTap = { vm.fullScreenFromMulti(t.channel) },
                        )
                    }
                }
            }
        }

        // Barre du haut (tactile) : retour et ajout d'une chaîne
        if (!isTv) AnimatedVisibility(labels && pick == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White) }
                Text("Multi-écrans", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 6.dp))
                if (tiles.size < MAX_TILES) PrimaryButton("Ajouter une chaîne", { pick = Pick.Add }, icon = Icons.Filled.Add, height = 42.dp)
            }
        } else if (labels && pick == null && !menu) {
            Text(
                "Flèches : choisir l'écran et le son · OK : menu" + if (tiles.size < MAX_TILES) " · ☰ : ajouter une chaîne" else "",
                color = Color(0xFFC9D1DC), fontSize = 14.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        pick?.let { p ->
            ChannelPicker(
                vm, if (p is Pick.Change) "Changer de chaîne" else "Ajouter une chaîne",
                vm.account?.maxConnections?.trim()?.toIntOrNull()?.takeIf { it > 0 && p is Pick.Add && tiles.size >= it }
                    ?.let { "Ton abonnement permet $it lecture" + (if (it > 1) "s" else "") + " à la fois : une chaîne de plus risque de couper les autres." },
                onPick = { choose(it) }, onClose = { pick = null },
            )
        }
    }

    val current = tiles.firstOrNull { it.id == selected }
    if (menu && current != null) {
        fun act(action: () -> Unit) { menu = false; touch(); action() }
        NxDialog(
            onDismissRequest = { menu = false; touch() },
            title = { Text(current.channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    ActionRow(Icons.Filled.Fullscreen, "Plein écran", modifier = Modifier.initialFocus()) { act { vm.fullScreenFromMulti(current.channel) } }
                    if (tiles.size < MAX_TILES) ActionRow(Icons.Filled.Add, "Ajouter une chaîne…") { act { pick = Pick.Add } }
                    ActionRow(Icons.Filled.SwapHoriz, "Changer de chaîne…") { act { pick = Pick.Change(current.id) } }
                    if (tiles.size > 1) {
                        ActionRow(if (big) Icons.Filled.GridView else Icons.Filled.ZoomOutMap, if (big) "Remettre tous les écrans à égalité" else "Agrandir l'écran choisi") { act { big = !big } }
                    }
                    ActionRow(Icons.Filled.Close, "Retirer cet écran", LiveRed) { act { remove(current.id) } }
                }
            },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { menu = false; touch() }) { Text("Fermer") } },
        )
    }
}

/** Place des écrans, en 16:9. [big] : rang de l'écran agrandi, -1 si tous ont la même taille. */
private fun tileRects(n: Int, w: Float, h: Float, big: Int): List<Rect> {
    fun fit(x: Float, y: Float, cw: Float, ch: Float): Rect {
        val tw = minOf(cw, ch * 16f / 9f) - 4f
        val th = tw * 9f / 16f
        return Rect(x + (cw - tw) / 2, y + (ch - th) / 2, x + (cw + tw) / 2, y + (ch + th) / 2)
    }
    if (n <= 1) return listOf(Rect(0f, 0f, w, h))
    if (big >= 0) {
        // Le grand à gauche, les autres empilés à droite
        val side = w * 0.26f
        val slot = minOf(h / (n - 1), side * 9f / 16f + 10f)
        val top = (h - slot * (n - 1)) / 2
        var k = 0
        return List(n) { i -> if (i == big) fit(0f, 0f, w - side, h) else fit(w - side, top + slot * k++, side, slot) }
    }
    if (n == 2) return listOf(fit(0f, 0f, w / 2, h), fit(w / 2, 0f, w / 2, h))
    // Deux rangées serrées, au milieu de l'écran
    val tw = minOf(w / 2, h / 2 * 16f / 9f)
    val th = tw * 9f / 16f
    return List(n) { i ->
        val x = if (n == 3 && i == 2) (w - tw) / 2 else w / 2 - tw + (i % 2) * tw
        fit(x, h / 2 - th + (i / 2) * th, tw, th)
    }
}

/** Une chaîne dans son écran. Elle réessaie toute seule, avec l'autre format une fois sur deux. */
@Composable
private fun MultiTile(
    vm: AppViewModel, ch: Channel, selected: Boolean, alone: Boolean, labels: Boolean, modifier: Modifier, onTap: () -> Unit, onDoubleTap: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attempt by remember(ch.key) { mutableIntStateOf(0) }
    var ready by remember(ch.key) { mutableStateOf(false) }
    var error by remember(ch.key) { mutableStateOf<String?>(null) }
    val vlc = remember(ch.key) { vm.manualEngineFor(ch) ?: (vm.liveEngine == "vlc" || (vm.liveEngine == "auto" && vm.channelNeedsVlc(ch))) }
    val engine: Engine = remember(vlc) {
        // Petite mémoire tampon, et aucun filtre : plusieurs images se décodent en même temps
        if (vlc) VlcEngine(context, vm.userAgent(), vm.subtitleStyle, 0, vm.vlcHardware, 0, false, vm.audioDelayMs)
        else ExoEngine(context, vm.userAgent(), PlayerOptions(0, vm.softAudio, vm.softVideo, vm.soundOutput != 2, vm.audioDelayMs, audioFocus = false))
    }
    fun failed() {
        if (error != null) return
        if (attempt < 3) scope.launch { delay(1500); attempt++ }
        else error = if (alone) "Cette chaîne ne répond pas." else "Pas d'image : trop de lectures à la fois pour ton abonnement ou pour cet appareil."
    }
    // Remis à chaque changement de chaîne : le lecteur, lui, reste le même
    SideEffect {
        engine.callbacks.onReady = { ready = true; error = null }
        engine.callbacks.onError = { ready = false; failed() }
        engine.callbacks.onEnded = { engine.restart() }
    }
    DisposableEffect(engine) { onDispose { engine.release() } }
    LaunchedEffect(engine, ch.key, attempt) {
        engine.load(vm.liveUrl(ch, vm.prefersAltFormat(ch) != (attempt % 2 == 1)), 0L)
        delay(14_000)
        if (!ready) failed()
    }
    LaunchedEffect(engine, selected, ready) { engine.setVolume(if (selected) 1f else 0f) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { engine.stopStream() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (ready) engine.restart() }

    val shape = RoundedCornerShape(if (alone) 0.dp else 6.dp)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    Box(modifier.clip(shape).background(Color(0xFF0B0F16)).pointerInput(Unit) { detectTapGestures(onDoubleTap = { doubleTap() }) { tap() } }) {
        key(engine) {
            AndroidView(
                factory = { engine.createView(it) }, update = { engine.configureView(it, 0, vm.subtitleStyle) }, onRelease = { engine.releaseView(it) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        when {
            error != null -> Text(error.orEmpty(), color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(20.dp))
            !ready -> CircularProgressIndicator(color = AccentBright, modifier = Modifier.align(Alignment.Center).size(38.dp))
        }
        if (labels) Row(
            Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected && !alone) Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Son de cet écran", tint = AccentBright, modifier = Modifier.padding(end = 6.dp).size(18.dp))
            Text(ch.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected && !alone) Box(Modifier.fillMaxSize().border(3.dp, AccentBright, shape))
    }
}

/** Liste des chaînes à droite, par catégorie ou par nom. */
@Composable
private fun ChannelPicker(vm: AppViewModel, title: String, warning: String?, onPick: (Channel) -> Unit, onClose: () -> Unit) {
    val categories = remember(vm.catalog) { vm.liveCategories() }
    var cat by remember { mutableStateOf(vm.liveCategory.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id ?: CAT_ALL) }
    var query by remember { mutableStateOf("") }
    val channels = remember(vm.catalog, cat, query) { if (query.trim().length >= 2) vm.findChannels(query) else vm.channelsFor(cat) }
    val phone = LocalIsPhone.current
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        Column(
            Modifier
                .widthIn(max = if (phone) 380.dp else 460.dp)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .keepFocus()
                .background(Surface1.copy(alpha = 0.97f)),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = if (phone) 6.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(modifier = Modifier.focusRing(100.dp), onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = Color.White) }
            }
            if (warning != null) Text(warning, color = Color(0xFFFFC94D), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Nom de la chaîne") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done).tvKeyboard(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (phone) 2.dp else 8.dp).okShowsKeyboard(),
            )
            if (query.trim().length < 2) {
                LazyRow(
                    state = rememberLazyListState((categories.indexOfFirst { it.id == cat } - 1).coerceAtLeast(0)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { itemsIndexed(categories) { _, c -> NxChip(c.name, { cat = c.id }, filled = c.id == cat) } }
            }
            HorizontalDivider(color = Surface2)
            // À la télécommande, on arrive directement sur les chaînes
            val firstChannel = remember { FocusRequester() }
            LaunchedEffect(Unit) { firstChannel.requestWhenReady() }
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(channels, key = { _, c -> c.key }) { i, c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (i == 0) Modifier.focusRequester(firstChannel) else Modifier)
                            .clickable { onPick(c) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(c.logo, c.name, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            vm.nowProgramme(c)?.let { Text(it.title, color = TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
    }
}
