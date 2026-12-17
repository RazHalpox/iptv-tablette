package com.razhalpox.iptvtablette.ui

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
private val CHANNEL_COL = 210.dp
private val ROW_H = 70.dp
private const val MIN = 60_000L
private const val HALF_HOUR = 30 * MIN
private const val DAY = 24 * 60 * MIN
private val VIOLET_CHIP = Color(0xFF6B4FD8)

@Composable
fun GuideScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        EmptyMessage("Chargement…")
        return
    }
    val categoriesAll = remember(vm.catalog, vm.favorites, vm.recents, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.liveCategories() }
    val cat = vm.liveCategory.takeIf { id -> categoriesAll.any { it.id == id } } ?: CAT_ALL
    val categories = remember(vm.catalog, vm.favorites, vm.recents, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.liveCategories() }
    val channels = remember(vm.catalog, cat, vm.favorites, vm.recents, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.channelsFor(cat) }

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

    Column(Modifier.fillMaxSize()) {
        // Catégories
        LazyRow(
            Modifier
                .fillMaxWidth()
                .background(Surface1)
                .padding(vertical = 8.dp),
        ) {
            item { Spacer(Modifier.width(12.dp)) }
            item {
                FilterChip(
                    selected = false, onClick = { scrollToNow(true) },
                    label = { Text("Maintenant") },
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(containerColor = LiveRed.copy(alpha = 0.25f)),
                )
            }
            items((-pastDays..2).toList()) { off ->
                FilterChip(
                    selected = off == viewDayOffset, onClick = { scrollToDay(off) },
                    label = { Text(dayLabel(off)) },
                    modifier = Modifier.padding(end = if (off == 2) 16.dp else 8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = VIOLET_CHIP, selectedLabelColor = Color.White),
                )
            }
            items(categories) { c ->
                FilterChip(
                    selected = c.id == cat,
                    onClick = { vm.saveLiveCategory(c.id) },
                    label = { Text(c.name, maxLines = 1) },
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = Color.Black),
                )
            }
        }

        if (vm.epg.isEmpty()) {
            Text(
                if (vm.epgLoading) "Guide TV en cours de chargement… (ça peut prendre une minute la première fois)"
                else "Pas de guide TV pour cette playlist. Tu peux en ajouter un dans Réglages.",
                color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(16.dp),
            )
        }

        // Règle des heures
        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Bg)
        ) {
            Box(Modifier.width(CHANNEL_COL).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                Text(viewDay.replaceFirstChar { it.uppercase() }, color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp))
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
                            label, color = TextDim, fontSize = 13.sp,
                            modifier = Modifier
                                .offset(x = xOf(t))
                                .align(Alignment.CenterStart)
                                .padding(start = 6.dp),
                        )
                        t += HALF_HOUR
                    }
                    NowLine(xOf(vm.now))
                }
            }
        }
        HorizontalDivider(color = Surface3)

        if (channels.isEmpty()) {
            EmptyMessage("Aucune chaîne dans cette catégorie.")
            return@Column
        }

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(channels) { index, ch ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ROW_H)
                ) {
                    Row(
                        Modifier
                            .width(CHANNEL_COL)
                            .fillMaxHeight()
                            .background(Surface1)
                            .clickable { vm.playChannel(channels, index) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(ch.logo, ch.name, 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(ch.name, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Surface1)
                                        .clickable { vm.playChannel(channels, index) },
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        "Pas d'informations — appuie pour regarder", color = TextDim, fontSize = 13.sp,
                                        modifier = Modifier
                                            .offset(x = xOf(maxOf(gridStart, gridStart + viewHour * 60 * MIN)))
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
                                        modifier = Modifier
                                            .offset(x = xOf(s))
                                            .width(DP_PER_MIN * ((e - s).toFloat() / MIN)),
                                        onClick = { selected = index to p },
                                    )
                                }
                            }
                            NowLine(xOf(vm.now))
                        }
                    }
                }
                HorizontalDivider(color = Bg)
            }
        }
    }

    val sel = selected
    if (sel != null) {
        val (index, p) = sel
        val ch = channels.getOrNull(index)
        if (ch == null) {
            selected = null
        } else {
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
private fun NowLine(x: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .offset(x = x)
            .width(2.dp)
            .fillMaxHeight()
            .background(LiveRed)
    )
}

@Composable
private fun ProgrammeCell(p: Programme, now: Long, catchup: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val isNow = p.start <= now && p.stop > now
    val isPast = p.stop <= now
    val bg = when {
        isNow -> Accent.copy(alpha = 0.28f)
        isPast -> Surface1
        else -> Surface2
    }
    Box(
        modifier
            .fillMaxHeight()
            .padding(2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (catchup) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = Accent, modifier = Modifier.height(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    p.title.ifBlank { "Sans titre" }, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                    color = if (isPast) TextDim else Color.White,
                )
            }
            Text("${formatTime(p.start)} – ${formatTime(p.stop)}", fontSize = 12.sp, color = TextDim, maxLines = 1)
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
                Text(p.desc.ifBlank { "Pas de résumé." }, fontSize = 15.sp, color = Color(0xFFDDE3EA))
            }
        },
        confirmButton = {
            Row {
                if (vm.canReplay(ch)) TextButton(onClick = { onDismiss(); vm.navigate(Screen.Replay(ch)) }) { Text("Tout le replay") }
                if (canReplay) TextButton(onClick = onCatchup) { Text("Revoir ce programme") }
                TextButton(onClick = onWatchLive) { Text("Regarder en direct") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
