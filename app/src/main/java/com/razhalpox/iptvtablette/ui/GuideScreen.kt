package com.razhalpox.iptvtablette.ui

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Programme
import kotlinx.coroutines.launch

private val DP_PER_MIN = 5.dp
private val CHANNEL_COL = 230.dp
private val ROW_H = 78.dp
private const val MIN = 60_000L
private const val HALF_HOUR = 30 * MIN
private const val DAY = 24 * 60 * MIN

@Composable
fun GuideScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm)
        return
    }
    val categories = remember(vm.catalog, vm.favorites, vm.recents, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.liveHeads, vm.catNames, vm.customGroups) { vm.liveCategories() }
    // Catégorie enregistrée, sinon la première affichée (« Toutes les chaînes » peut être masquée)
    val cat = vm.liveCategory.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id ?: CAT_ALL
    val channels = remember(vm.catalog, cat, vm.favorites, vm.recents, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.customGroups) { vm.channelsFor(cat) }

    // La grille couvre tous les jours passés gardés (replay) et 3 jours à venir
    val pastDays = vm.epgPastDays.coerceAtLeast(1)
    val gridStart = remember(pastDays) { (System.currentTimeMillis() - pastDays * DAY) / HALF_HOUR * HALF_HOUR }
    val gridEnd = remember(pastDays) { (System.currentTimeMillis() + 3 * DAY) / HALF_HOUR * HALF_HOUR }
    val totalWidth = DP_PER_MIN * ((gridEnd - gridStart) / MIN).toFloat()
    val hScroll = rememberScrollState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    fun xOf(t: Long) = DP_PER_MIN * ((t - gridStart).toFloat() / MIN)
    fun scrollToNow(animate: Boolean) {
        val px = with(density) { xOf(System.currentTimeMillis() - HALF_HOUR).roundToPx() }.coerceAtLeast(0)
        scope.launch { if (animate) hScroll.animateScrollTo(px) else hScroll.scrollTo(px) }
    }
    LaunchedEffect(gridStart) { scrollToNow(false) }

    // On ne dessine que les programmes autour de la partie visible (la grille fait plusieurs jours de large)
    val pxPerMin = with(density) { DP_PER_MIN.toPx() }
    val viewHour by remember(gridStart) { derivedStateOf { (hScroll.value / pxPerMin / 60f).toLong() } }
    val visFrom = gridStart + (viewHour - 3) * 60 * MIN
    val visTo = gridStart + (viewHour + 9) * 60 * MIN
    val viewDay by remember(gridStart) {
        derivedStateOf { formatDay(gridStart + (hScroll.value / pxPerMin).toLong() * MIN + 60 * MIN) }
    }
    // Jour actuellement affiché (0 = aujourd'hui, -1 = hier…)
    val viewDayOffset by remember(gridStart) {
        derivedStateOf {
            val t = gridStart + (hScroll.value / pxPerMin).toLong() * MIN + 60 * MIN
            val today = dayStart(0)
            Math.floorDiv(t - today, DAY).toInt()
        }
    }
    fun scrollToDay(off: Int) {
        // aujourd'hui : maintenant ; autres jours : début de soirée (19:30)
        val target = if (off == 0) System.currentTimeMillis() - HALF_HOUR else dayStart(off) + 19 * 60 * MIN + HALF_HOUR
        val px = with(density) { xOf(target.coerceIn(gridStart, gridEnd)).roundToPx() }
        scope.launch { hScroll.animateScrollTo(px.coerceIn(0, hScroll.maxValue)) }
    }

    var selected by remember { mutableStateOf<Pair<Int, Programme>?>(null) }
    val nowFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, nowFocus)

    Column(Modifier.fillMaxSize()) {
        // Jours et catégories
        LazyRow(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item { NxChip("Maintenant", { scrollToNow(true) }, filled = true, modifier = Modifier.focusRequester(nowFocus)) }
            items((-pastDays..2).toList()) { off ->
                NxChip(dayLabel(off), { scrollToDay(off) }, filled = off == viewDayOffset)
            }
            item {
                Box(
                    Modifier
                        .padding(horizontal = 6.dp)
                        .width(1.dp)
                        .height(28.dp)
                        .background(Separator)
                )
            }
            items(categories) { c ->
                NxChip(c.name, { vm.saveLiveCategory(c.id) }, outlinedAccent = c.id == cat)
            }
        }

        if (vm.epg.isEmpty()) {
            Text(
                if (vm.epgLoading) "Guide TV en cours de chargement… (ça peut prendre une minute la première fois)"
                else "Pas de guide TV pour cette playlist. Tu peux en ajouter un dans Réglages.",
                color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(16.dp),
            )
        }

        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
        // Règle des heures
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(40.dp)
        ) {
            Box(Modifier.width(CHANNEL_COL).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                Text(viewDay.replaceFirstChar { it.uppercase() }, color = AccentBright, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
            }
            Box(
                Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            ) {
                Box(Modifier.width(totalWidth).fillMaxHeight()) {
                    var t = maxOf(gridStart, visFrom / HALF_HOUR * HALF_HOUR)
                    while (t < minOf(gridEnd, visTo)) {
                        val label = if (formatTime(t) == "00:00") formatDay(t) else formatTime(t)
                        Text(
                            label, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .offset(x = xOf(t))
                                .align(Alignment.CenterStart)
                                .padding(start = 6.dp, bottom = 8.dp),
                        )
                        Box(
                            Modifier
                                .offset(x = xOf(t))
                                .align(Alignment.BottomStart)
                                .width(1.dp)
                                .height(6.dp)
                                .background(TextDim.copy(alpha = 0.6f))
                        )
                        t += HALF_HOUR
                    }
                }
            }
        }
        if (channels.isEmpty()) {
            EmptyMessage("Aucune chaîne dans cette catégorie.")
            return@Column
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
            itemsIndexed(channels) { index, ch ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ROW_H)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(P.cardBottom)
                        .border(1.dp, Separator.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        Modifier
                            .width(CHANNEL_COL)
                            .fillMaxHeight()
                            .background(Brush.horizontalGradient(listOf(P.cardTop, P.cardBottom)))
                            .clickable { vm.playChannel(channels, index) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(ch.logo, ch.name, 54.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(ch.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .horizontalScroll(hScroll)
                    ) {
                        Box(Modifier.width(totalWidth).fillMaxHeight()) {
                            val progs = vm.programmes(ch)
                            if (progs.isEmpty()) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(P.cardTop.copy(alpha = 0.5f))
                                        .clickable { vm.playChannel(channels, index) },
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        "Pas d'informations — appuie pour regarder", color = TextDim, fontSize = 13.sp,
                                        modifier = Modifier
                                            .offset { IntOffset(hScroll.value, 0) }
                                            .padding(start = 12.dp),
                                    )
                                }
                            } else {
                                for (p in progs) {
                                    if (p.stop <= maxOf(gridStart, visFrom) || p.start >= minOf(gridEnd, visTo)) continue
                                    val s = maxOf(p.start, gridStart)
                                    val e = minOf(p.stop, gridEnd)
                                    ProgrammeCell(
                                        p = p,
                                        now = vm.now,
                                        catchup = vm.canCatchup(ch, p),
                                        startPx = with(density) { xOf(s).toPx() },
                                        widthPx = with(density) { (DP_PER_MIN * ((e - s).toFloat() / MIN)).toPx() },
                                        scroll = hScroll,
                                        modifier = Modifier
                                            .offset(x = xOf(s))
                                            .width(DP_PER_MIN * ((e - s).toFloat() / MIN)),
                                        onClick = { selected = index to p },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Ligne « maintenant » : un seul trait rouge continu sur toute la grille, avec sa pastille
        val nowPx = with(density) { xOf(vm.now).toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = 8.dp + CHANNEL_COL, end = 8.dp)
                .clipToBounds()
        ) {
            val top = 34.dp
            Box(
                Modifier
                    .offset { IntOffset((nowPx - hScroll.value - 5.dp.toPx()).roundToInt(), top.roundToPx()) }
                    .width(10.dp)
                    .fillMaxHeight()
                    .background(LiveRed.copy(alpha = 0.16f))
            )
            Box(
                Modifier
                    .offset { IntOffset((nowPx - hScroll.value - 1.dp.toPx()).roundToInt(), top.roundToPx()) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(LiveRed)
            )
            Box(
                Modifier
                    .offset { IntOffset((nowPx - hScroll.value - 7.dp.toPx()).roundToInt(), (top - 7.dp).roundToPx()) }
                    .size(14.dp)
                    .glow(LiveRed, 8.dp, 7.dp, 0.5f)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(LiveRed)
            )
        }
        }
    }

    // Si la liste des chaînes change pendant que la fiche est ouverte, on la referme (hors composition)
    LaunchedEffect(channels) { if (selected?.let { channels.getOrNull(it.first) } == null) selected = null }
    val sel = selected
    if (sel != null) {
        val (index, p) = sel
        val ch = channels.getOrNull(index)
        if (ch != null) {
            ProgrammeDialog(
                vm = vm, ch = ch, p = p,
                onDismiss = { selected = null },
                onWatchLive = { selected = null; vm.playChannel(channels, index) },
                onCatchup = { selected = null; vm.playCatchup(ch, p) },
            )
        }
    }
}

@Composable
private fun ProgrammeCell(
    p: Programme,
    now: Long,
    catchup: Boolean,
    startPx: Float,
    widthPx: Float,
    scroll: androidx.compose.foundation.ScrollState,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val isNow = p.start <= now && p.stop > now
    val isPast = p.stop <= now
    val shape = RoundedCornerShape(10.dp)
    val look = when {
        isNow -> Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Accent.copy(alpha = 0.92f), AccentDeep)))
            .border(1.5.dp, AccentBright.copy(alpha = 0.9f), shape)
        isPast -> Modifier
            .clip(shape)
            .background(P.cardTop.copy(alpha = 0.5f))
        else -> Modifier
            .clip(shape)
            .background(CardBrush)
            .border(1.dp, Separator, shape)
    }
    Box(
        modifier
            .fillMaxHeight()
            .padding(3.dp)
            .then(look)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Le titre suit le bord gauche de l'écran tant que le programme est visible
        Column(
            Modifier.offset {
                val maxShift = (widthPx - 110.dp.toPx()).coerceAtLeast(0f)
                IntOffset((scroll.value - startPx).coerceIn(0f, maxShift).roundToInt(), 0)
            }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (catchup) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = if (isNow) Color.White else AccentBright, modifier = Modifier.height(15.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    p.title.ifBlank { "Sans titre" }, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isPast) TextDim else Color.White,
                )
            }
            Text(
                "${formatTime(p.start)} – ${formatTime(p.stop)}", fontSize = 13.sp, maxLines = 1,
                color = if (isNow) Color.White.copy(alpha = 0.85f) else TextDim,
            )
        }
    }
}

@Composable
private fun ProgrammeDialog(
    vm: AppViewModel,
    ch: Channel,
    p: Programme,
    onDismiss: () -> Unit,
    onWatchLive: () -> Unit,
    onCatchup: () -> Unit,
) {
    val canReplay = vm.canCatchup(ch, p)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(p.title.ifBlank { "Sans titre" }) },
        text = {
            Column {
                Text(
                    "${ch.name} · ${formatDay(p.start)} · ${formatTime(p.start)} – ${formatTime(p.stop)}",
                    color = Accent, fontSize = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                // Résumé long : il défile (la fin était coupée)
                ScrollText(p.desc.ifBlank { "Pas de résumé." }, maxHeight = 260.dp)
            }
        },
        confirmButton = {
            // Les boutons passent à la ligne s'ils ne tiennent pas (téléphone)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.End) {
                if (vm.canReplay(ch)) TextButton(modifier = Modifier.focusRing(100.dp), onClick = { onDismiss(); vm.navigate(Screen.Replay(ch)) }) { Text("Tout le replay") }
                if (canReplay) TextButton(modifier = Modifier.focusRing(100.dp), onClick = onCatchup) { Text("Revoir ce programme") }
                TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onWatchLive) { Text("Regarder en direct") }
            }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}
