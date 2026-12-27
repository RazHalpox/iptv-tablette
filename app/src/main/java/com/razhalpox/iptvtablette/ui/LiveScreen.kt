@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Recordings

@Composable
fun LiveScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm)
        return
    }
    val categories = remember(vm.catalog, vm.favorites, vm.recents, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.liveHeads, vm.catNames, vm.customGroups) { vm.liveCategories() }
        .let { list ->
            // « Enregistrements » n'apparaît que lorsqu'il y en a (ou un rappel)
            val recordings by Recordings.any.collectAsState(remember { Recordings.list.value.isNotEmpty() || Recordings.reminders.value.isNotEmpty() })
            if (!recordings) list
            else list.toMutableList().apply { add(list.count { it.id == CAT_ALL || it.id == CAT_FAV || it.id == CAT_RECENT }, com.razhalpox.iptvtablette.data.Category(CAT_REC, "Enregistrements")) }
        }
    // Catégorie enregistrée, sinon la première affichée (« Toutes les chaînes » peut être masquée)
    val cat = vm.liveCategory.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id ?: CAT_ALL
    val channels = remember(vm.catalog, cat, vm.favorites, vm.recents, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.customGroups, vm.channelPrefs) { vm.channelsFor(cat) }
    // Menus d'appui long (catégorie, chaîne) et création d'un groupe vide
    var catMenu by remember { mutableStateOf<com.razhalpox.iptvtablette.data.Category?>(null) }
    var chMenu by remember { mutableStateOf<Channel?>(null) }
    var newGroup by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf<com.razhalpox.iptvtablette.data.Category?>(null) } // « Organiser les chaînes »
    catMenu?.let { c -> CategoryActionsDialog(vm, c, { arranging = it }) { catMenu = null } }
    arranging?.let { ChannelEditor(vm, it) { arranging = null } }
    chMenu?.let { ChannelActionsDialog(vm, it) { chMenu = null } }
    if (newGroup) {
        NameDialog("Nouveau groupe", "", "Créer", { newGroup = false }) { name ->
            vm.saveLiveCategory(vm.createGroup(name))
            newGroup = false
        }
    }

    var editing by rememberSaveable { mutableStateOf(false) }
    val catFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, catFocus)
    SplitPane(side = {
        CategoryColumn(
            categories, cat, { vm.saveLiveCategory(it) }, onEdit = { editing = true }, selectedFocus = catFocus,
            onLongPress = { if (it.id != CAT_REC) catMenu = it }, onAddGroup = { newGroup = true }, favorites = vm.favoriteChannels().size,
        )
    }) { paneMod ->
        if (editing) {
            CategoryEditor(vm, TYPE_LIVE, "Chaînes", { vm.channelCount(it) }) {
                editing = false
                if (vm.liveCategories().none { it.id == vm.liveCategory }) vm.saveLiveCategory(CAT_ALL)
            }
        }

        val state = rememberLazyListState()
        var lastCat by rememberSaveable { mutableStateOf(cat) }
        LaunchedEffect(cat) {
            if (cat != lastCat) {
                state.scrollToItem(0)
                lastCat = cat
            }
        }
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        if (LocalIsTv.current) {
            // Boîtier TV : si on a zappé loin dans la liste, elle s'ouvre sur la dernière chaîne regardée
            LaunchedEffect(Unit) {
                val key = vm.returnTo?.takeIf { it.startsWith(FROM_LIVE) }?.removePrefix(FROM_LIVE) ?: return@LaunchedEffect
                val i = channels.indexOfFirst { it.key == key }
                if (i < 0) return@LaunchedEffect
                val first = if (vm.liveGrid) gridState.firstVisibleItemIndex else state.firstVisibleItemIndex
                if (i < first || i > first + 5) {
                    if (vm.liveGrid) gridState.scrollToItem((i - 6).coerceAtLeast(0)) else state.scrollToItem((i - 2).coerceAtLeast(0))
                }
            }
        }
        val ready = rememberContentReady()
        if (!ready) {
            androidx.compose.foundation.layout.Box(paneMod)
        } else if (cat == CAT_REC) {
            RecordingsPane(vm, paneMod)
        } else if (channels.isEmpty()) {
            EmptyMessage(
                when (cat) {
                    CAT_FAV -> "Aucun favori. Appuie sur l'étoile d'une chaîne (ou appui long, puis « Ajouter aux favoris »)."
                    CAT_RECENT -> "Aucune chaîne regardée récemment."
                    else -> if (cat.startsWith(GRP_PREFIX)) "Ce groupe est vide. Fais un appui long sur une chaîne (OK maintenu à la télécommande) puis coche ce groupe." else "Aucune chaîne dans cette catégorie."
                },
                paneMod,
            )
        } else {
            Column(paneMod) {
                // Bascule liste / vignettes (retenue)
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(plural(channels.size, "chaîne"), color = TextDim, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    ViewToggleButton(Icons.AutoMirrored.Filled.ViewList, "Affichage en liste", !vm.liveGrid) { vm.setLiveGridPref(false) }
                    Spacer(Modifier.width(6.dp))
                    ViewToggleButton(Icons.Filled.GridView, "Affichage en vignettes", vm.liveGrid) { vm.setLiveGridPref(true) }
                }
                if (vm.liveGrid) {
                    // Retour en haut seulement quand la catégorie change vraiment (pas en revenant du lecteur)
                    var lastGridCat by rememberSaveable { mutableStateOf(cat) }
                    LaunchedEffect(cat) {
                        if (cat != lastGridCat) {
                            gridState.scrollToItem(0)
                            lastGridCat = cat
                        }
                    }
                    val phone = LocalIsPhone.current
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(if (phone) 118.dp else 168.dp),
                        state = gridState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                    ) {
                        items(channels.size) { index ->
                            val from = FROM_LIVE + channels[index].key
                            ChannelTile(vm, channels[index], Modifier.returnFocus(vm, from), onLongClick = { chMenu = channels[index] }, onClick = { vm.playChannel(channels, index, from) })
                        }
                    }
                } else {
                    LazyColumn(
                        state = state, modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                    ) {
                        itemsIndexed(channels) { index, ch ->
                            val from = FROM_LIVE + ch.key
                            ChannelRow(vm, ch, Modifier.returnFocus(vm, from), onLongClick = { chMenu = ch }, onClick = { vm.playChannel(channels, index, from) })
                        }
                    }
                }
            }
        }
    }
}

/** Petit bouton de la bascule liste / vignettes. */
@Composable
private fun ViewToggleButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .focusRing(22.dp)
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(Accent.copy(alpha = 0.25f)) else Modifier),
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) AccentBright else TextDim, modifier = Modifier.size(26.dp))
    }
}

/** Vignette d'une chaîne : grand logo, nom, programme en cours. Appui long = menu (ou favori). */
@Composable
fun ChannelTile(vm: AppViewModel, ch: Channel, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val now = vm.now
    val prog = vm.nowProgramme(ch, now)
    val fav = vm.isFavorite(ch.key)
    val phone = LocalIsPhone.current
    androidx.compose.foundation.layout.Box {
        Column(
            Modifier
                .fillMaxWidth()
                .card(16.dp)
                .onPreviewKeyEvent { e ->
                    if (!vm.isFavKey(e.nativeKeyEvent.keyCode)) return@onPreviewKeyEvent false
                    if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) vm.toggleFavorite(ch.key)
                    true
                }
                .then(modifier)
                .okPress(onClick, onLongClick ?: { vm.toggleFavorite(ch.key) })
                .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { vm.toggleFavorite(ch.key) })
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ChannelLogo(ch.logo, ch.name, if (phone) 64.dp else 88.dp)
            Text(
                ch.name, fontSize = if (phone) 13.sp else 15.sp, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, lineHeight = if (phone) 16.sp else 19.sp,
                overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            // Toutes les vignettes ont la même hauteur : la place du programme est gardée même sans guide TV
            Text(
                prog?.title ?: "", color = TextDim, fontSize = if (phone) 11.sp else 13.sp, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 2.dp),
            )
            val f = prog?.let { ((now - it.start).toFloat() / (it.stop - it.start).toFloat()).coerceIn(0f, 1f) }
            GlowProgress(
                f ?: 0f,
                Modifier
                    .fillMaxWidth(0.8f)
                    .padding(top = 2.dp)
                    .then(if (f == null) Modifier.alpha(0f) else Modifier),
            )
        }
        if (fav) {
            Icon(
                Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFC94D),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp),
            )
        }
    }
}

@Composable
fun ChannelRow(vm: AppViewModel, ch: Channel, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val now = vm.now
    val prog = vm.nowProgramme(ch, now)
    val next = vm.nextProgramme(ch, now)
    val fav = vm.isFavorite(ch.key)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .card(16.dp)
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
    // Zone principale (lancer la chaîne) séparée des boutons replay et favori :
    // à la télécommande, droite / gauche passe de l'une à l'autre
    Row(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            // Touche Favoris de la télécommande sur la chaîne sélectionnée
            .onPreviewKeyEvent { e ->
                if (!vm.isFavKey(e.nativeKeyEvent.keyCode)) return@onPreviewKeyEvent false
                if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) vm.toggleFavorite(ch.key)
                true
            }
            .then(modifier)
            .okPress(onClick, onLongClick ?: { vm.toggleFavorite(ch.key) })
            .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { vm.toggleFavorite(ch.key) })
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.showChannelNumbers) {
            Text(
                ch.num.toString(), color = TextDim, fontSize = 14.sp,
                modifier = Modifier.width(48.dp),
            )
        }
        val phone = LocalIsPhone.current
        ChannelLogo(ch.logo, ch.name, if (phone) 52.dp else 68.dp)
        Spacer(Modifier.width(if (phone) 12.dp else 18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ch.name, fontSize = if (phone) 16.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (prog != null) {
                Text(
                    "${formatTime(prog.start)} – ${formatTime(prog.stop)}  ${prog.title}",
                    color = Color(0xFFE6EBF2), fontSize = if (phone) 14.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                val f = ((now - prog.start).toFloat() / (prog.stop - prog.start).toFloat()).coerceIn(0f, 1f)
                GlowProgress(
                    f,
                    Modifier
                        .fillMaxWidth(0.62f)
                        .padding(vertical = 3.dp),
                )
                if (next != null && vm.showNextProgramme) {
                    Text(
                        "Ensuite : ${formatTime(next.start)}  ${next.title}",
                        color = TextDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (vm.epgLoading) {
                Text("Guide TV en cours de chargement…", color = TextDim, fontSize = 13.sp)
            }
        }
    }
        if (vm.canReplay(ch)) {
            val from = "replay/" + ch.key
            IconButton(onClick = { vm.navigate(Screen.Replay(ch), from) }, modifier = Modifier.returnFocus(vm, from).focusRing(24.dp)) {
                Icon(Icons.Filled.History, contentDescription = "Replay de la chaîne", tint = AccentBright, modifier = Modifier.size(28.dp))
            }
        }
        IconButton(onClick = { vm.toggleFavorite(ch.key) }, modifier = Modifier.focusRing(24.dp)) {
            Icon(
                if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = if (fav) "Retirer des favoris" else "Ajouter aux favoris",
                tint = if (fav) Color(0xFFFFC94D) else Color(0xFFDCE3EC),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
