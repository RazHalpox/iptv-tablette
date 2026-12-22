package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp))
}

// ===================== Favoris =====================

@Composable
fun FavoritesScreen(vm: AppViewModel) {
    val k = listOf(vm.catalog, vm.favorites, vm.catLocked, vm.parentalUnlocked, vm.parentalPin)
    val channels = remember(k) { vm.favoriteChannels() }
    val movies = remember(k) { vm.favoriteMovies() }
    val series = remember(k) { vm.favoriteSeries() }
    if (channels.isEmpty() && movies.isEmpty() && series.isEmpty()) {
        EmptyMessage("Pas encore de favoris.\nAppuie sur l'étoile d'une chaîne, d'un film ou d'une série pour la retrouver ici.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        if (movies.isNotEmpty()) {
            item { SectionTitle("Films") }
            item {
                LazyRow(Modifier.padding(horizontal = 10.dp)) {
                    items(movies) { m ->
                        PosterCard(m.name, m.poster, false, { vm.navigate(Screen.MovieDetail(m)) }, Modifier.width(150.dp))
                    }
                }
            }
        }
        if (series.isNotEmpty()) {
            item { SectionTitle("Séries") }
            item {
                LazyRow(Modifier.padding(horizontal = 10.dp)) {
                    items(series) { s ->
                        PosterCard(s.name, s.cover, false, { vm.navigate(Screen.SeriesDetail(s)) }, Modifier.width(150.dp))
                    }
                }
            }
        }
        if (channels.isNotEmpty()) {
            item { SectionTitle("Chaînes") }
            itemsIndexed(channels) { index, ch ->
                ChannelRow(vm, ch) { vm.playChannel(channels, index) }
                HorizontalDivider(color = Surface2)
            }
        }
    }
}

// ===================== Recherche =====================

@Composable
fun SearchScreen(vm: AppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<SearchResults?>(null) }
    LaunchedEffect(query, vm.catalog, vm.parentalUnlocked, vm.catLocked, vm.parentalPin) {
        delay(300)
        results = if (query.trim().length >= 2) vm.search(query.trim()) else null
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Chercher une chaîne, un film, une série…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(modifier = Modifier.focusRing(100.dp), onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
            },
            singleLine = true,
            keyboardOptions = (KeyboardOptions(imeAction = ImeAction.Search)).tvKeyboard(),
            modifier = Modifier.okShowsKeyboard()
                .fillMaxWidth()
                .padding(16.dp),
        )
        val r = results
        when {
            query.trim().length < 2 -> EmptyMessage("Tape au moins 2 lettres.")
            r == null -> EmptyMessage("Recherche…")
            r.channels.isEmpty() && r.movies.isEmpty() && r.series.isEmpty() -> EmptyMessage("Aucun résultat pour « ${query.trim()} ».")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                if (r.channels.isNotEmpty()) {
                    item { SectionTitle("Chaînes (${r.channels.size})") }
                    itemsIndexed(r.channels) { index, ch ->
                        ChannelRow(vm, ch) { vm.playChannel(r.channels, index) }
                        HorizontalDivider(color = Surface2)
                    }
                }
                if (r.movies.isNotEmpty()) {
                    item { SectionTitle("Films (${r.movies.size})") }
                    item {
                        LazyRow(Modifier.padding(horizontal = 10.dp)) {
                            items(r.movies) { m ->
                                PosterCard(m.name, m.poster, vm.isFavorite(m.key), { vm.navigate(Screen.MovieDetail(m)) }, Modifier.width(150.dp))
                            }
                        }
                    }
                }
                if (r.series.isNotEmpty()) {
                    item { SectionTitle("Séries (${r.series.size})") }
                    item {
                        LazyRow(Modifier.padding(horizontal = 10.dp)) {
                            items(r.series) { s ->
                                PosterCard(s.name, s.cover, vm.isFavorite(s.key), { vm.navigate(Screen.SeriesDetail(s)) }, Modifier.width(150.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
