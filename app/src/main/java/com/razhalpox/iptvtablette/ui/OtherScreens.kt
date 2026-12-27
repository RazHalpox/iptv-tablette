package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp))
}

// ===================== Favoris =====================

@Composable
fun FavoritesScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm)
        return
    }
    val k = listOf(vm.catalog, vm.favorites, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.channelPrefs)
    var chMenu by remember { mutableStateOf<com.razhalpox.iptvtablette.data.Channel?>(null) }
    chMenu?.let { ChannelActionsDialog(vm, it) { chMenu = null } }
    val channels = remember(k) { vm.favoriteChannels() }
    val movies = remember(k) { vm.favoriteMovies() }
    val series = remember(k) { vm.favoriteSeries() }
    if (channels.isEmpty() && movies.isEmpty() && series.isEmpty()) {
        EmptyMessage("Pas encore de favoris.\nAppuie sur l'étoile d'une chaîne, d'un film ou d'une série pour retrouver tes préférés ici.")
        return
    }
    // Boîtier TV : en ouvrant la rubrique, la sélection va sur le premier favori
    val firstFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, firstFocus)
    fun first(on: Boolean) = if (on) Modifier.focusRequester(firstFocus) else Modifier
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        if (movies.isNotEmpty()) {
            item { SectionTitle("Films") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                    itemsIndexed(movies) { i, m -> MoviePoster(vm, m, "favm/" + m.key, first(i == 0).width(150.dp), star = false) }
                }
            }
        }
        if (series.isNotEmpty()) {
            item { SectionTitle("Séries") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                    itemsIndexed(series) { i, s -> SeriesPoster(vm, s, "favs/" + s.key, first(i == 0 && movies.isEmpty()).width(150.dp), star = false) }
                }
            }
        }
        if (channels.isNotEmpty()) {
            item { SectionTitle("Chaînes") }
            itemsIndexed(channels) { index, ch ->
                val from = FROM_LIVE + ch.key
                ChannelRow(vm, ch, first(index == 0 && movies.isEmpty() && series.isEmpty()).returnFocus(vm, from), onLongClick = { chMenu = ch }) { vm.playChannel(channels, index, from) }
            }
        }
    }
}
