package com.razhalpox.iptvtablette.player

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Programme
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.ui.Accent
import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.P
import com.razhalpox.iptvtablette.ui.OnAccent
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.Bg
import com.razhalpox.iptvtablette.ui.ChannelLogo
import com.razhalpox.iptvtablette.ui.GlowProgress
import com.razhalpox.iptvtablette.ui.LiveRed
import com.razhalpox.iptvtablette.ui.ProgrammeDialog
import com.razhalpox.iptvtablette.ui.Separator
import com.razhalpox.iptvtablette.ui.TextDim
import com.razhalpox.iptvtablette.ui.covers
import com.razhalpox.iptvtablette.ui.formatDay
import com.razhalpox.iptvtablette.ui.formatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ======================= Guide TV dans le lecteur (OK / touche Guide) =======================

/** Emplacement de la vidéo réduite, en haut à gauche, pendant que le guide est ouvert. */
val GUIDE_VIDEO_PAD: Dp @Composable get() = if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 12.dp else 22.dp
val GUIDE_VIDEO_W: Dp @Composable get() = if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 288.dp else 440.dp
val GUIDE_VIDEO_H: Dp @Composable get() = if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 162.dp else 248.dp

private val G_DP_PER_MIN = 6.dp
private val G_CHANNEL_COL = 320.dp
private val G_ROW_H = 54.dp
private const val MIN = 60_000L
private const val HALF_HOUR = 30 * MIN

/**
 * Sélection du guide : une chaîne (ligne) et un instant. Le programme sélectionné est celui qui couvre
 * cet instant sur la ligne. Elle est gérée par le guide lui-même (pas par le système de focus d'Android) :
 * chaque appui déplace d'une case, instantanément, sans recherche ni animation.
 */
private class GuideSel(row: Int, time: Long) {
    var row by mutableIntStateOf(row)
    var time by mutableLongStateOf(time)
}

private fun progAt(progs: List<Programme>, t: Long): Programme? = progs.firstOrNull { it.start <= t && it.stop > t }

private val GUIDE_OK = setOf(AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER)
private val GUIDE_KEYS = setOf(
    AndroidKey.KEYCODE_MENU,
    AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_DPAD_DOWN, AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_DPAD_RIGHT,
    AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
    AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_UP, AndroidKey.KEYCODE_PAGE_DOWN,
)

/**
 * Guide façon TiviMate : la chaîne continue en petit en haut à gauche, la fiche du programme sélectionné
 * à droite, la grille des chaînes en dessous. La zone de la vidéo est laissée transparente.
 */
@Composable
fun GuideOverlay(
    vm: AppViewModel,
    channels: List<Channel>,
    playingIndex: Int,
    onZap: (Int) -> Unit,
    onCatchup: (Channel, Programme) -> Unit,
    onClose: () -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val now = vm.now
    // Tablette : on fait défiler les heures au doigt ; boîtier : uniquement à la télécommande
    val touch = !com.razhalpox.iptvtablette.ui.LocalIsTv.current
    // Opacité réglable (Réglages → Lecteur → Guide TV) : en dessous de 100 %, la vidéo plein écran se voit derrière
    val op = (vm.guideOpacity / 100f).coerceIn(0.3f, 1f)
    val seeThrough = op < 1f
    // Grille : 2 h de passé (replay) et 12 h à venir
    val gridStart = remember { (System.currentTimeMillis() - 2 * 60 * MIN) / HALF_HOUR * HALF_HOUR }
    val gridEnd = remember { gridStart + 14 * 60 * MIN }
    fun xOf(t: Long): Dp = G_DP_PER_MIN * ((t - gridStart).toFloat() / MIN)
    val totalWidth = xOf(gridEnd)
    val hScroll = rememberScrollState()
    val pxPerMin = with(density) { G_DP_PER_MIN.toPx() }
    LaunchedEffect(Unit) {
        hScroll.scrollTo(with(density) { xOf(System.currentTimeMillis() - HALF_HOUR).roundToPx() }.coerceAtLeast(0))
    }
    // On ne dessine que les programmes autour de la partie visible
    val viewHour by remember { derivedStateOf { (hScroll.value / pxPerMin / 60f).toLong() } }
    val visFrom = gridStart + (viewHour - 1) * 60 * MIN
    val visTo = gridStart + (viewHour + 4) * 60 * MIN

    // Menu d'un programme (rappel, enregistrement, début) : OK sur un programme à venir, OK maintenu ou ☰ sur les autres
    var menu by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    var okDown by remember { mutableStateOf(false) }
    val recordings by Recordings.active.collectAsState(emptyList())
    val reminders by Recordings.reminders.collectAsState()

    val categoryNames = remember(vm.catalog, vm.catNames, vm.customGroups) { vm.liveCategories().associate { it.id to it.name } }
    val sel = remember { GuideSel(playingIndex, System.currentTimeMillis()) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (playingIndex - 3).coerceAtLeast(0))
    val keyFocus = remember { FocusRequester() }
    // À l'ouverture, et en refermant le menu d'un programme
    LaunchedEffect(menu == null) {
        if (menu != null) return@LaunchedEffect
        delay(60)
        try { keyFocus.requestFocus() } catch (_: IllegalStateException) { }
    }

    /** Garde la ligne sélectionnée visible, sans animation. */
    fun keepRowVisible() {
        val first = listState.firstVisibleItemIndex
        val count = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(3)
        val target = when {
            sel.row <= first -> (sel.row - 1).coerceAtLeast(0)
            sel.row >= first + count - 2 -> (sel.row - count + 3).coerceAtLeast(0)
            else -> return
        }
        scope.launch { listState.scrollToItem(target) }
    }

    /** Garde le programme sélectionné visible horizontalement, sans animation. */
    fun keepProgVisible(p: Programme) {
        val startPx = with(density) { xOf(maxOf(p.start, gridStart)).toPx() }
        val view = hScroll.viewportSize.toFloat()
        val margin = with(density) { 60.dp.toPx() }
        if (startPx >= hScroll.value && startPx <= hScroll.value + view - margin * 2) return
        scope.launch { hScroll.scrollTo((startPx - margin).roundToInt().coerceIn(0, hScroll.maxValue)) }
    }

    fun moveRow(delta: Int) {
        if (channels.isEmpty()) return
        sel.row = (sel.row + delta).coerceIn(0, channels.lastIndex)
        keepRowVisible()
    }

    fun moveProg(dir: Int) {
        val progs = vm.programmes(channels.getOrNull(sel.row) ?: return)
        val cur = progAt(progs, sel.time)
        val next = if (dir > 0) progs.firstOrNull { it.start >= (cur?.stop ?: sel.time) && it.start < gridEnd }
        else progs.lastOrNull { it.stop <= (cur?.start ?: sel.time) && it.stop > gridStart }
        if (next != null) {
            // Instant de référence : maintenant si le programme est en cours, sinon son début
            val t = System.currentTimeMillis()
            sel.time = if (next.start <= t && next.stop > t) t else maxOf(next.start, gridStart)
            keepProgVisible(next)
        }
    }

    /** En cours : la chaîne. Passé : le replay. À venir : le rappel et l'enregistrement. */
    fun activate() {
        val ch = channels.getOrNull(sel.row) ?: return
        val p = progAt(vm.programmes(ch), sel.time)
        val t = System.currentTimeMillis()
        when {
            p != null && p.stop <= t && vm.canCatchup(ch, p) -> onCatchup(ch, p)
            p != null && p.start > t -> menu = ch to p
            else -> onZap(sel.row)
        }
    }

    fun openMenu() {
        val ch = channels.getOrNull(sel.row) ?: return
        progAt(vm.programmes(ch), sel.time)?.let { menu = ch to it }
    }
    menu?.let { (ch, p) ->
        ProgrammeDialog(vm, ch, p, onWatch = { onZap(channels.indexOfFirst { it.key == ch.key }.coerceAtLeast(0)) }) { menu = null }
    }

    Column(
        Modifier
            .fillMaxSize()
            .focusRequester(keyFocus)
            .onKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                if (e.nativeKeyEvent.action != AndroidKey.ACTION_DOWN) {
                    // OK agit quand on le relâche : maintenu, il ouvre le menu du programme
                    if (code in GUIDE_OK && okDown) { okDown = false; activate() }
                    return@onKeyEvent code in GUIDE_KEYS
                }
                when (code) {
                    AndroidKey.KEYCODE_DPAD_UP -> moveRow(-1)
                    AndroidKey.KEYCODE_DPAD_DOWN -> moveRow(+1)
                    AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_PAGE_UP -> moveRow(-8)
                    AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_DOWN -> moveRow(+8)
                    AndroidKey.KEYCODE_DPAD_LEFT -> moveProg(-1)
                    AndroidKey.KEYCODE_DPAD_RIGHT -> moveProg(+1)
                    AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> {
                        if (e.nativeKeyEvent.repeatCount == 0) okDown = true
                        else if (okDown) { okDown = false; openMenu() }
                    }
                    AndroidKey.KEYCODE_MENU -> openMenu()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .then(if (seeThrough) Modifier.background(Bg.copy(alpha = op)) else Modifier)
    ) {
        // ---- Haut : vidéo (transparent) + fiche du programme sélectionné ----
        Row(
            Modifier
                .fillMaxWidth()
                .height(GUIDE_VIDEO_H + GUIDE_VIDEO_PAD * 2)
        ) {
            // Zone de la vidéo : un appui ferme le guide et revient sur la chaîne en cours (plein écran)
            Box(
                Modifier
                    .width(GUIDE_VIDEO_W + GUIDE_VIDEO_PAD * 2)
                    .fillMaxHeight()
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
            ) {
                // Flèche seulement au doigt : à la télécommande, c'est la touche Retour
                if (touch) Box(
                    Modifier
                        .padding(start = GUIDE_VIDEO_PAD + 10.dp, top = GUIDE_VIDEO_PAD + 10.dp)
                        .size(44.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .pointerInput(Unit) { detectTapGestures { onClose() } },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à la chaîne",
                        tint = Color.White, modifier = Modifier.size(26.dp),
                    )
                }
            }
            GuideDetails(vm, channels, { sel.row }, { sel.time }, categoryNames, now, Modifier.weight(1f))
        }

        // ---- Grille ----
        Column(
            Modifier
                .fillMaxSize()
                .then(if (seeThrough) Modifier else Modifier.background(Bg))
        ) {
            // Règle des heures
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Box(Modifier.width(G_CHANNEL_COL).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    Text(
                        "${formatDay(now).replaceFirstChar { it.uppercase() }}, ${formatTime(now)}",
                        color = AccentBright, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                        .horizontalScroll(hScroll, enabled = touch)
                ) {
                    Box(Modifier.width(totalWidth).fillMaxHeight()) {
                        var t = maxOf(gridStart, visFrom / HALF_HOUR * HALF_HOUR)
                        while (t < minOf(gridEnd, visTo)) {
                            Text(
                                formatTime(t), color = Color.White, fontSize = 14.sp,
                                modifier = Modifier
                                    .offset(x = xOf(t))
                                    .align(Alignment.CenterStart)
                                    .padding(start = 4.dp),
                            )
                            t += HALF_HOUR
                        }
                    }
                }
            }

            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(channels) { index, ch ->
                        val isSelRow by remember(index) { derivedStateOf { sel.row == index } }
                        val playing = index == playingIndex
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(G_ROW_H)
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background((if (isSelRow) lerp(P.cardTop, Accent, 0.16f) else P.cardBottom).copy(alpha = op)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Chaîne : numéro, logo, nom, lecture en cours, replay
                            Row(
                                Modifier
                                    .width(G_CHANNEL_COL)
                                    .fillMaxHeight()
                                    .pointerInput(index) { detectTapGestures { onZap(index) } }
                                    .padding(start = 8.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (vm.showChannelNumbers) Text(ch.num.toString(), color = if (playing) AccentBright else Color.White, fontSize = 17.sp, modifier = Modifier.width(44.dp))
                                ChannelLogo(ch.logo, ch.name, 42.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    ch.name, color = if (playing) AccentBright else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                )
                                if (playing) Icon(Icons.Filled.PlayArrow, contentDescription = "En cours", tint = AccentBright, modifier = Modifier.size(20.dp))
                                if (ch.hasArchive) Icon(Icons.Filled.History, contentDescription = "Replay", tint = Color(0xFFDCE3EC), modifier = Modifier.size(18.dp))
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .horizontalScroll(hScroll, enabled = touch)
                            ) {
                                Box(Modifier.width(totalWidth).fillMaxHeight()) {
                                    val progs = vm.programmes(ch)
                                    val shown = progs.filter { it.stop > maxOf(gridStart, visFrom) && it.start < minOf(gridEnd, visTo) }
                                    // Programme sélectionné sur cette ligne (l'instant n'est lu que par la ligne sélectionnée)
                                    val selProg = if (isSelRow) progAt(progs, sel.time) else null
                                    if (shown.isEmpty()) {
                                        // Pas de guide pour cette chaîne : une seule case, qui lance la chaîne
                                        GuideCell(
                                            title = "Pas d'information", now = false, past = false,
                                            selected = isSelRow,
                                            modifier = Modifier
                                                .offset { IntOffset(hScroll.value, 0) }
                                                .width(with(density) { hScroll.viewportSize.coerceAtLeast(1).toDp() }),
                                            cellAlpha = op, hidden = { 0 },
                                            onTap = { onZap(index) },
                                        )
                                    } else {
                                        for (p in shown) {
                                            val s = maxOf(p.start, gridStart)
                                            val e = minOf(p.stop, gridEnd)
                                            val startPx = with(density) { xOf(s).toPx() }
                                            val recorded = recordings.any { it.covers(ch.key, p) }
                                            GuideCell(
                                                mark = if (recorded) 2 else if (reminders.any { it.channelKey == ch.key && it.start == p.start }) 1 else 0,
                                                onLongTap = { menu = ch to p },
                                                title = p.title.ifBlank { "Sans titre" },
                                                now = p.start <= now && p.stop > now, past = p.stop <= now,
                                                selected = selProg === p,
                                                modifier = Modifier
                                                    .offset(x = xOf(s))
                                                    .width(G_DP_PER_MIN * ((e - s).toFloat() / MIN)),
                                                cellAlpha = op, hidden = { (hScroll.value - startPx).roundToInt() },
                                                onTap = {
                                                    val already = sel.row == index && progAt(progs, sel.time) === p
                                                    if (touch && !already) {
                                                        // Tablette : 1er appui = afficher la fiche du programme, 2e appui = lancer
                                                        val t = System.currentTimeMillis()
                                                        sel.row = index
                                                        sel.time = if (p.start <= t && p.stop > t) t else maxOf(p.start, gridStart)
                                                    } else if (p.stop <= System.currentTimeMillis() && vm.canCatchup(ch, p)) onCatchup(ch, p)
                                                    else if (p.start > System.currentTimeMillis()) menu = ch to p else onZap(index)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Ligne « maintenant »
                val nowPx = with(density) { xOf(now).toPx() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp + G_CHANNEL_COL, end = 16.dp)
                        .clipToBounds()
                ) {
                    Box(
                        Modifier
                            .offset { IntOffset((nowPx - hScroll.value - 1.dp.toPx()).roundToInt(), 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(LiveRed)
                    )
                }
            }
        }
    }
}

/** Fiche du programme sélectionné (en haut à droite). Seule elle se redessine quand la sélection bouge. */
@Composable
private fun GuideDetails(
    vm: AppViewModel,
    channels: List<Channel>,
    rowProvider: () -> Int,
    timeProvider: () -> Long,
    categoryNames: Map<String, String>,
    now: Long,
    modifier: Modifier,
) {
    Box(
        modifier
            .fillMaxHeight()
            .then(if (vm.guideOpacity < 100) Modifier else Modifier.background(Bg))
            .padding(top = GUIDE_VIDEO_PAD, end = 28.dp, bottom = 12.dp)
    ) {
        val ch = channels.getOrNull(rowProvider())
        val p = ch?.let { progAt(vm.programmes(it), timeProvider()) }
        Column {
            Text(
                p?.title ?: ch?.name.orEmpty(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (p != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        "${formatDay(p.start).replaceFirstChar { it.uppercase() }}, ${formatTime(p.start)} – ${formatTime(p.stop)}",
                        color = Color(0xFFDCE3EC), fontSize = 16.sp,
                    )
                    if (p.start <= now && p.stop > now) {
                        Spacer(Modifier.width(14.dp))
                        GlowProgress(((now - p.start).toFloat() / (p.stop - p.start)), Modifier.width(90.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("${((p.stop - now) / MIN).coerceAtLeast(1)} min", color = Color(0xFFDCE3EC), fontSize = 16.sp)
                    }
                }
                if (p.desc.isNotBlank()) {
                    Text(
                        p.desc, color = Color(0xFFC9D1DC), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 6,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            } else {
                Text("Pas d'informations de programme.", color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (ch != null) {
            Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                if (vm.isFavorite(ch.key)) Icon(Icons.Filled.Star, contentDescription = "Favori", tint = Color(0xFFFFC94D), modifier = Modifier.size(22.dp))
                Text(categoryNames[ch.categoryId].orEmpty(), color = Color(0xFFDCE3EC), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GuideCell(
    title: String,
    now: Boolean,
    past: Boolean,
    selected: Boolean,
    modifier: Modifier,
    cellAlpha: Float = 1f,
    hidden: () -> Int,
    /** 1 : rappel, 2 : enregistrement prévu ou en cours. */
    mark: Int = 0,
    onLongTap: () -> Unit = {},
    onTap: () -> Unit,
) {
    val fill = when {
        selected -> P.guideSelected
        now -> P.guideNow
        past -> lerp(P.cardBottom, P.cardTop, 0.35f).copy(alpha = cellAlpha)
        else -> P.cardTop.copy(alpha = cellAlpha)
    }
    val line = if (selected) AccentBright else Separator
    val tap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val longTap by androidx.compose.runtime.rememberUpdatedState(onLongTap)
    Box(
        modifier
            .fillMaxHeight()
            .padding(horizontal = 1.dp, vertical = 2.dp)
            .drawBehind {
                val r = CornerRadius(6.dp.toPx())
                drawRoundRect(fill, cornerRadius = r)
                drawRoundRect(line, cornerRadius = r, style = Stroke(if (selected) 2.dp.toPx() else 1.dp.toPx()))
            }
            .pointerInput(Unit) { detectTapGestures(onLongPress = { longTap() }) { tap() } }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (mark != 0) Icon(
            if (mark == 2) Icons.Filled.FiberManualRecord else Icons.Filled.Notifications,
            contentDescription = if (mark == 2) "Enregistrement prévu" else "Rappel prévu",
            tint = if (mark == 2) LiveRed else Color(0xFFFFC94D), modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp).size(14.dp),
        )
        Text(
            title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when {
                selected -> OnAccent
                past -> TextDim
                else -> Color.White
            },
            fontWeight = if (now || selected) FontWeight.SemiBold else FontWeight.Normal,
            // Programme commencé avant la partie visible : le titre reste collé au bord gauche de la grille
            // (sa case paraissait vide). Lu au placement seulement : rien n'est recalculé pendant le défilement.
            modifier = Modifier.layout { m, c ->
                val shift = hidden().coerceIn(0, (c.maxWidth - 60.dp.roundToPx()).coerceAtLeast(0))
                val t = m.measure(c.copy(minWidth = 0, maxWidth = c.maxWidth - shift))
                layout(shift + t.width, t.height) { t.place(shift, 0) }
            },
        )
    }
}
