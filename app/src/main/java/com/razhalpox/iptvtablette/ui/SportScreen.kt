package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsRugby
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.SportsMotorsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * (aujourd'hui, demain), filtrables par discipline. Un appui lance la chaîne qui diffuse, ou propose un rappel et
 * l'enregistrement si ça n'a pas commencé.
 */
@Composable
fun SportScreen(vm: AppViewModel) {
    // Recalcul quand le guide ou les verrous changent, et chaque minute pour « en direct »
    val events by produceState<List<SportEvent>?>(null, vm.epg, vm.catalog, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.channelPrefs, vm.now / 60_000) {
        value = withContext(Dispatchers.Default) { vm.sportEvents() }
    }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var choose by remember { mutableStateOf<SportEvent?>(null) }
    var plan by remember { mutableStateOf<Pair<SportEvent, Int>?>(null) } // match à venir, et la chaîne choisie
    plan?.let { (e, i) -> ProgrammeDialog(vm, e.channels[i], e.programme, onWatch = { vm.playChannel(e.channels, i, sportFrom(e)) }) { plan = null } }
    choose?.let { e ->
        NxDialog(
            onDismissRequest = { choose = null },
            title = { Text(if (e.live) "Regarder sur…" else "Sur quelle chaîne ?") },
            text = {
                // La liste défile : un grand match peut passer sur plus de chaînes que la fenêtre ne peut en montrer
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(e.channels.size) { i ->
                        val ch = e.channels[i]
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .initialFocus(i == 0)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { choose = null; if (e.live) vm.playChannel(e.channels, i, sportFrom(e)) else plan = e to i }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelLogo(ch.logo, ch.name, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(ch.name, color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { choose = null }) { Text("Fermer") } },
        )
    }

    val all = events
    if (all == null) {
        EmptyMessage("Recherche des matchs et des courses dans le guide TV…")
        return
    }
    if (all.isEmpty()) {
        EmptyMessage(
            if (vm.epg.isEmpty()) "Le guide TV n'est pas encore chargé. Ouvre « TV en direct », puis reviens ici."
            else "Aucun événement sportif trouvé dans le guide TV de tes chaînes pour les prochaines 36 heures."
        )
        return
    }
    // tab : 0 = Disciplines, 1 = En direct, 2 = À venir ; filter = discipline ouverte depuis une tuile
    var tab by rememberSaveable { mutableStateOf(0) }
    val sel = Sport.entries.firstOrNull { it.name == filter }
    androidx.activity.compose.BackHandler(enabled = sel != null) { filter = null; vm.focusContent++ }

    val now = System.currentTimeMillis()
    val endOfToday = remember(now / 3_600_000) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
    }
    val phone = LocalIsPhone.current
    val open: (SportEvent) -> Unit = { e -> if (e.channels.size > 1) choose = e else if (e.live) vm.playChannel(e.channels, 0, sportFrom(e)) else plan = e to 0 }
    val firstFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, firstFocus)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(sel?.label ?: "Sport", fontSize = if (phone) 26.sp else 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (sel != null) NxChip("← Toutes les disciplines", { filter = null; vm.focusContent++ }, Modifier.initialFocus(vm.returnTo == null), filled = false)
        }
        if (sel == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val liveCount = all.count { it.live }
                item { NxChip("Disciplines", { tab = 0 }, Modifier.focusRequester(firstFocus), filled = tab == 0) }
                item { NxChip("En direct ($liveCount)", { tab = 1 }, filled = tab == 1) }
                item { NxChip("À venir (${all.size - liveCount})", { tab = 2 }, filled = tab == 2) }
            }
        }
        when {
            sel != null -> EventList(vm, all.filter { it.sport == sel }, now, endOfToday, open)
            tab == 1 -> EventList(vm, all.filter { it.live }, now, endOfToday, open, empty = "Aucun match ni course en direct en ce moment.")
            tab == 2 -> EventList(vm, all.filter { !it.live }, now, endOfToday, open)
            else -> {
                val present = Sport.entries.filter { s -> all.any { it.sport == s } }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(if (phone) 150.dp else 230.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(present.size) { i ->
                        val s = present[i]
                        val list = all.filter { it.sport == s }
                        SportTile(s, list.count { it.live }, list.count { !it.live }) { filter = s.name }
                    }
                }
            }
        }
    }
}

/** Identifiant d'un événement, pour y ramener la sélection en quittant la chaîne. */
private fun sportFrom(e: SportEvent) = "sport/" + e.programme.start + e.programme.title + e.channels.first().key

/** Liste d'événements : En direct, Aujourd'hui, Demain. */
@Composable
private fun EventList(
    vm: AppViewModel, shown: List<SportEvent>, now: Long, endOfToday: Long, open: (SportEvent) -> Unit,
    empty: String = "Rien de prévu pour le moment.",
) {
    if (shown.isEmpty()) {
        EmptyMessage(empty)
        return
    }
    val live = shown.filter { it.live }
    val today = shown.filter { !it.live && it.programme.start < endOfToday }
    val tomorrow = shown.filter { !it.live && it.programme.start >= endOfToday }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        fun section(title: String, list: List<SportEvent>) {
            if (list.isEmpty()) return
            item {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp))
            }
            items(list, key = { it.programme.start.toString() + it.programme.title + it.channels.first().key }) { e ->
                SportRow(vm, e, now) { open(e) }
            }
        }
        section("En direct", live)
        section("Aujourd'hui", today)
        section("Demain", tomorrow)
    }
}

/** Tuile d'une discipline (dégradé et grande icône, façon appli de sport). */
@Composable
private fun SportTile(sport: Sport, live: Int, upcoming: Int, onClick: () -> Unit) {
    val (icon, c1, c2) = when (sport) {
        Sport.FOOT -> Triple(androidx.compose.material.icons.Icons.Filled.SportsSoccer, Color(0xFF1B7F3A), Color(0xFF0B3D1C))
        Sport.F1 -> Triple(androidx.compose.material.icons.Icons.Filled.SportsMotorsports, Color(0xFFD7262E), Color(0xFF4A0B10))
        Sport.ENDURANCE -> Triple(androidx.compose.material.icons.Icons.Filled.Timer, Color(0xFF1E5BD6), Color(0xFF0B1F4D))
        Sport.MOTO -> Triple(androidx.compose.material.icons.Icons.Filled.TwoWheeler, Color(0xFFE07A10), Color(0xFF4D2604))
        Sport.AUTO -> Triple(androidx.compose.material.icons.Icons.Filled.DirectionsCar, Color(0xFF8A3BD6), Color(0xFF2A0F4D))
        Sport.RUGBY -> Triple(androidx.compose.material.icons.Icons.Filled.SportsRugby, Color(0xFF6B8E23), Color(0xFF22300A))
        Sport.TENNIS -> Triple(androidx.compose.material.icons.Icons.Filled.SportsTennis, Color(0xFFB8A800), Color(0xFF3D3800))
        Sport.BASKET -> Triple(androidx.compose.material.icons.Icons.Filled.SportsBasketball, Color(0xFFE0561B), Color(0xFF4D1A06))
        Sport.AUTRE -> Triple(androidx.compose.material.icons.Icons.Filled.EmojiEvents, Color(0xFF3B6E8F), Color(0xFF0F2433))
    }
    val shape = RoundedCornerShape(18.dp)
    val phone = LocalIsPhone.current
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.25f)
            .focusRing(18.dp)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c1, c2)))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .pillClickable(onClick),
    ) {
        androidx.compose.material3.Icon(
            icon, contentDescription = null, tint = Color.White.copy(alpha = 0.22f),
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(if (phone) 72.dp else 110.dp),
        )
        if (live > 0) {
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(6.dp)).background(LiveRed)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) { Text("$live EN DIRECT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(sport.label, fontSize = if (phone) 18.sp else 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                when {
                    upcoming == 0 -> "Rien d'autre à venir"
                    upcoming == 1 -> "1 à venir"
                    else -> "$upcoming à venir"
                },
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f),
            )
        }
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
            .returnFocus(vm, sportFrom(e))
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
            Text(
                e.sport.label, color = AccentBright, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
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
