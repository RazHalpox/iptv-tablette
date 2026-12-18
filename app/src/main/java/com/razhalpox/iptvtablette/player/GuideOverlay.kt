package com.razhalpox.iptvtablette.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Programme
import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.Bg
import com.razhalpox.iptvtablette.ui.ChannelLogo
import com.razhalpox.iptvtablette.ui.GlowProgress
import com.razhalpox.iptvtablette.ui.LiveRed
import com.razhalpox.iptvtablette.ui.Separator
import com.razhalpox.iptvtablette.ui.TextDim
import com.razhalpox.iptvtablette.ui.formatDay
import com.razhalpox.iptvtablette.ui.formatTime
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ======================= Guide TV dans le lecteur (touche Guide) =======================

/** Emplacement de la vidéo réduite, en haut à gauche, pendant que le guide est ouvert. */
val GUIDE_VIDEO_PAD = 22.dp
val GUIDE_VIDEO_W = 440.dp
val GUIDE_VIDEO_H = 248.dp

private val G_DP_PER_MIN = 6.dp
private val G_CHANNEL_COL = 320.dp
private val G_ROW_H = 54.dp
private const val MIN = 60_000L
private const val HALF_HOUR = 30 * MIN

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
) {
    val density = LocalDensity.current
    val now = vm.now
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

    val categoryNames = remember(vm.catalog) { vm.liveCategories().associate { it.id to it.name } }
    // Lu uniquement par la fiche du haut : bouger la sélection ne redessine pas toute la grille
    val focused = remember { mutableStateOf(playingIndex to vm.nowProgramme(channels[playingIndex])) }
    // Touche maintenue : on limite la cadence, sinon les déplacements s'accumulent et le guide décroche
    var lastMove by remember { mutableStateOf(0L) }
    val startFocus = remember { FocusRequester() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (playingIndex - 3).coerceAtLeast(0))
    LaunchedEffect(Unit) {
        delay(120)
        try { startFocus.requestFocus() } catch (_: IllegalStateException) { }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- Haut : vidéo (transparent) + fiche du programme sélectionné ----
        Row(
            Modifier
                .fillMaxWidth()
                .height(GUIDE_VIDEO_H + GUIDE_VIDEO_PAD * 2)
        ) {
            Spacer(Modifier.width(GUIDE_VIDEO_W + GUIDE_VIDEO_PAD * 2))
            GuideDetails(vm, channels, focused, categoryNames, now, Modifier.weight(1f))
        }

        // ---- Grille ----
        Column(
            Modifier
                .fillMaxSize()
                .background(Bg)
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
                        .horizontalScroll(hScroll)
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

            Box(
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { e ->
                        val code = e.nativeKeyEvent.keyCode
                        if (code != android.view.KeyEvent.KEYCODE_DPAD_UP && code != android.view.KeyEvent.KEYCODE_DPAD_DOWN) return@onPreviewKeyEvent false
                        if (e.nativeKeyEvent.action != android.view.KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        val t = android.os.SystemClock.uptimeMillis()
                        if (e.nativeKeyEvent.repeatCount > 0 && t - lastMove < 110) return@onPreviewKeyEvent true
                        lastMove = t
                        false
                    }
            ) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(channels) { index, ch ->
                        var rowFocused by remember { mutableStateOf(false) }
                        val playing = index == playingIndex
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(G_ROW_H)
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (rowFocused) Color(0xFF16324A) else Color(0xFF0D1620))
                                .onFocusChanged { rowFocused = it.hasFocus },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Chaîne : numéro, logo, nom, lecture en cours, replay
                            Row(
                                Modifier
                                    .width(G_CHANNEL_COL)
                                    .fillMaxHeight()
                                    .padding(start = 8.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(ch.num.toString(), color = if (playing) AccentBright else Color.White, fontSize = 17.sp, modifier = Modifier.width(44.dp))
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
                                    .horizontalScroll(hScroll)
                            ) {
                                Box(Modifier.width(totalWidth).fillMaxHeight()) {
                                    val progs = vm.programmes(ch)
                                    val shown = progs.filter { it.stop > maxOf(gridStart, visFrom) && it.start < minOf(gridEnd, visTo) }
                                    if (shown.isEmpty()) {
                                        // Pas de guide pour cette chaîne : une seule case, qui lance la chaîne
                                        GuideCell(
                                            title = "Pas d'information", now = false, past = false,
                                            modifier = Modifier
                                                .offset { IntOffset(hScroll.value, 0) }
                                                .width(with(density) { (hScroll.viewportSize.coerceAtLeast(1)).toDp() })
                                                .then(if (playing) Modifier.focusRequester(startFocus) else Modifier),
                                            onFocus = { focused.value = index to null },
                                            onClick = { onZap(index) },
                                        )
                                    } else {
                                        for (p in shown) {
                                            val s = maxOf(p.start, gridStart)
                                            val e = minOf(p.stop, gridEnd)
                                            val isNow = p.start <= now && p.stop > now
                                            GuideCell(
                                                title = p.title.ifBlank { "Sans titre" }, now = isNow, past = p.stop <= now,
                                                modifier = Modifier
                                                    .offset(x = xOf(s))
                                                    .width(G_DP_PER_MIN * ((e - s).toFloat() / MIN))
                                                    .then(if (playing && isNow) Modifier.focusRequester(startFocus) else Modifier),
                                                onFocus = { focused.value = index to p },
                                                onClick = {
                                                    when {
                                                        p.stop <= now && vm.canCatchup(ch, p) -> onCatchup(ch, p)
                                                        else -> onZap(index)
                                                    }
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
    focused: androidx.compose.runtime.State<Pair<Int, Programme?>>,
    categoryNames: Map<String, String>,
    now: Long,
    modifier: Modifier,
) {
    Box(
        modifier
            .fillMaxHeight()
            .background(Bg)
            .padding(top = GUIDE_VIDEO_PAD, end = 28.dp, bottom = 12.dp)
    ) {
        val (ci, p) = focused.value
        val ch = channels.getOrNull(ci)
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
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val fill = when {
        isFocused -> Color(0xFF5DB6E0)
        now -> Color(0xFF1D4A66)
        past -> Color(0xFF111B25)
        else -> Color(0xFF16222E)
    }
    val line = if (isFocused) AccentBright else Separator
    Box(
        modifier
            .fillMaxHeight()
            .padding(horizontal = 1.dp, vertical = 2.dp)
            .drawBehind {
                val r = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
                drawRoundRect(fill, cornerRadius = r)
                drawRoundRect(line, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when {
                isFocused -> Color(0xFF04121A)
                past -> TextDim
                else -> Color.White
            },
            fontWeight = if (now || isFocused) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
