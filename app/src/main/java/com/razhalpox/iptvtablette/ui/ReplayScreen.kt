package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Programme
import java.time.LocalDate
import java.time.ZoneId

/** Début de la journée (minuit, heure locale) décalée de [offset] jours par rapport à aujourd'hui. */
fun dayStart(offset: Int): Long =
    LocalDate.now(ZoneId.systemDefault()).plusDays(offset.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun dayLabel(offset: Int): String = when (offset) {
    0 -> "Aujourd'hui"
    -1 -> "Hier"
    1 -> "Demain"
    else -> formatDay(dayStart(offset)).replaceFirstChar { it.uppercase() }
}

/** Replay d'une chaîne : on choisit le jour, puis le programme. */
@Composable
fun ReplayScreen(vm: AppViewModel, ch: Channel) {
    var progs by remember { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(ch.key) { progs = vm.archiveFor(ch) }
    val days = if (ch.archiveDays > 0) ch.archiveDays else 7
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Surface1)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(8.dp))
            ChannelLogo(ch.logo, ch.name, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Replay · ${ch.name}", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Disponible sur les $days derniers jours", color = TextDim, fontSize = 14.sp)
            }
        }

        // Jours : aujourd'hui en premier, puis on remonte
        LazyRow(Modifier.padding(vertical = 10.dp)) {
            item { Spacer(Modifier.width(12.dp)) }
            items((0 downTo -days).toList()) { off ->
                FilterChip(
                    selected = off == dayOffset, onClick = { dayOffset = off },
                    label = { Text(dayLabel(off)) },
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = Color.Black),
                )
            }
        }

        val all = progs
        if (all == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            return@Column
        }
        val from = dayStart(dayOffset)
        val to = dayStart(dayOffset + 1)
        val list = remember(all, dayOffset) { all.filter { it.stop > from && it.start < to } }
        if (list.isEmpty()) {
            EmptyMessage("Pas de programme enregistré pour ce jour.")
            return@Column
        }
        val now = vm.now
        val state = rememberLazyListState()
        LaunchedEffect(dayOffset, list) {
            val idx = if (dayOffset == 0) list.indexOfFirst { it.stop > now }.coerceAtLeast(0) else list.indexOfFirst {
                java.time.Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).hour >= 20
            }.coerceAtLeast(0)
            state.scrollToItem((idx - 2).coerceAtLeast(0))
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            items(list) { p ->
                val isNow = p.start <= now && p.stop > now
                val past = p.stop <= now
                val playable = past && vm.canCatchup(ch, p)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = playable || isNow) {
                            if (isNow) vm.playChannel(listOf(ch), 0) else vm.playCatchup(ch, p)
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${formatTime(p.start)}\n${formatTime(p.stop)}", fontSize = 15.sp, lineHeight = 20.sp,
                        color = if (past || isNow) Color.White else TextDim, modifier = Modifier.width(70.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            p.title.ifBlank { "Sans titre" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            color = if (past || isNow) Color.White else TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (p.desc.isNotBlank()) {
                            Text(p.desc, color = TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    when {
                        isNow -> Text(
                            "EN DIRECT", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(LiveRed)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        playable -> Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.PlayArrow, contentDescription = "Revoir", tint = Color.Black) }
                        past -> Text("Indisponible", color = TextDim, fontSize = 12.sp)
                        else -> Text("À venir", color = TextDim, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Surface2)
            }
        }
    }
}
