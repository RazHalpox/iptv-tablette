package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.razhalpox.iptvtablette.data.Sport
import com.razhalpox.iptvtablette.data.SportEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Rubrique Sport : les matchs et courses repérés dans le guide TV de tes chaînes, en direct et à venir
 * (aujourd'hui, demain), filtrables par discipline. Un appui lance la chaîne qui diffuse.
 */
@Composable
fun SportScreen(vm: AppViewModel) {
    // Recalcul quand le guide ou les verrous changent, et chaque minute pour « en direct »
    val events by produceState<List<SportEvent>?>(null, vm.epg, vm.catalog, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.now / 60_000) {
        value = withContext(Dispatchers.Default) { vm.sportEvents() }
    }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var choose by remember { mutableStateOf<SportEvent?>(null) }
    choose?.let { e ->
        AlertDialog(
            onDismissRequest = { choose = null },
            title = { Text("Regarder sur…") },
            text = {
                Column {
                    e.channels.forEachIndexed { i, ch ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { choose = null; vm.playChannel(e.channels, i) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelLogo(ch.logo, ch.name, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(ch.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choose = null }) { Text("Fermer") } },
        )
    }

    val all = events
    if (all == null) {
        EmptyMessage("Recherche des matchs et des courses dans le guide TV…")
        return
    }
    if (all.isEmpty()) {
        EmptyMessage(
            if (vm.epg.isEmpty()) "Le guide TV n'est pas encore chargé. Ouvre « TV en direct », puis reviens ici."
            else "Aucun événement sportif trouvé dans le guide TV de tes chaînes pour les prochaines 36 heures."
        )
        return
    }
    val sel = Sport.entries.firstOrNull { it.name == filter }
    val shown = if (sel == null) all else all.filter { it.sport == sel }
    val present = remember(all) { Sport.entries.filter { s -> all.any { it.sport == s } } }

    val now = System.currentTimeMillis()
    val endOfToday = remember(now / 3_600_000) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
    }
    val live = shown.filter { it.live }
    val today = shown.filter { !it.live && it.programme.start < endOfToday }
    val tomorrow = shown.filter { !it.live && it.programme.start >= endOfToday }
    val phone = LocalIsPhone.current

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(
                "Sport", fontSize = if (phone) 26.sp else 32.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp),
            )
            Text(
                "Matchs et courses trouvés dans le guide TV de tes chaînes.",
                color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            )
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { NxChip("Tout (${all.size})", { filter = null }, filled = sel == null) }
                items(present) { s ->
                    val n = all.count { it.sport == s }
                    NxChip("${s.label} ($n)", { filter = s.name }, filled = sel == s)
                }
            }
        }
        if (shown.isEmpty()) item {
            Text("Rien dans cette discipline pour le moment.", color = TextDim, modifier = Modifier.padding(24.dp))
        }
        fun section(title: String, list: List<SportEvent>) {
            if (list.isEmpty()) return
            item { SectionTitle(title) }
            items(list, key = { it.programme.start.toString() + it.programme.title + it.channels.first().key }) { e ->
                SportRow(vm, e, now) {
                    if (e.channels.size == 1) vm.playChannel(e.channels, 0) else choose = e
                }
            }
        }
        section("En direct", live)
        section("Aujourd'hui", today)
        section("Demain", tomorrow)
    }
}

@Composable
private fun SportRow(vm: AppViewModel, e: SportEvent, now: Long, onClick: () -> Unit) {
    val p = e.programme
    val phone = LocalIsPhone.current
    Row(
        Modifier
            .padding(horizontal = if (phone) 12.dp else 20.dp, vertical = 5.dp)
            .fillMaxWidth()
            .card(14.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Heure (ou « EN DIRECT » avec la progression)
        Column(Modifier.width(if (phone) 74.dp else 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (e.live) {
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 6.dp, vertical = 2.dp),
                ) { Text("DIRECT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                val f = ((now - p.start).toFloat() / (p.stop - p.start).toFloat()).coerceIn(0f, 1f)
                GlowProgress(f, Modifier.fillMaxWidth().padding(top = 6.dp))
            } else {
                Text(formatTime(p.start), fontSize = if (phone) 18.sp else 22.sp, fontWeight = FontWeight.Bold)
            }
            Text(e.sport.label, color = AccentBright, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, fontSize = if (phone) 15.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (p.desc.isNotBlank()) {
                Text(p.desc, color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            Text(
                "${formatTime(p.start)} – ${formatTime(p.stop)} · " + e.channels.first().name +
                    if (e.channels.size > 1) " (+${e.channels.size - 1})" else "",
                color = TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        ChannelLogo(e.channels.first().logo, e.channels.first().name, if (phone) 40.dp else 52.dp)
    }
}
