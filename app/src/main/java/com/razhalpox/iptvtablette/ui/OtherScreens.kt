package com.razhalpox.iptvtablette.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Mic
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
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
                    itemsIndexed(movies) { i, m ->
                        val from = "favm/" + m.key
                        PosterCard(m.name, m.poster, false, { vm.navigate(Screen.MovieDetail(m), from) }, first(i == 0).returnFocus(vm, from).width(150.dp))
                    }
                }
            }
        }
        if (series.isNotEmpty()) {
            item { SectionTitle("Séries") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                    itemsIndexed(series) { i, s ->
                        val from = "favs/" + s.key
                        PosterCard(s.name, s.cover, false, { vm.navigate(Screen.SeriesDetail(s), from) }, first(i == 0 && movies.isEmpty()).returnFocus(vm, from).width(150.dp))
                    }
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

// ===================== Recherche =====================

/** La recherche s'arrête à 100 résultats par rubrique : « 100+ » dit qu'il y en a d'autres. */
private fun found(n: Int) = if (n >= 100) "100+" else n.toString()

@Composable
fun SearchScreen(vm: AppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<SearchResults?>(null) }
    LaunchedEffect(query, vm.catalog, vm.parentalUnlocked, vm.catLocked, vm.parentalPin, vm.channelPrefs) {
        delay(300)
        results = if (query.trim().length >= 2) vm.search(query.trim()) else null
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val isTv = LocalIsTv.current
    var chMenu by remember { mutableStateOf<com.razhalpox.iptvtablette.data.Channel?>(null) }
    chMenu?.let { ChannelActionsDialog(vm, it) { chMenu = null } }
    // Recherche à la voix, si l'appareil sait reconnaître la parole
    val context = androidx.compose.ui.platform.LocalContext.current
    val speech = remember {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Quelle chaîne, quel film, quelle série ?")
    }
    val canSpeak = remember { speech.resolveActivity(context.packageManager) != null }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { query = it }
    }
    // Boîtier TV : en ouvrant la rubrique, la sélection va dans le champ de recherche
    val fieldFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, fieldFocus)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = {
                    Text(
                        if (LocalIsPhone.current) "Chaîne, film, série…" else "Chercher une chaîne, un film, une série…",
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(modifier = Modifier.focusRing(100.dp), onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search).tvKeyboard(),
                // Touche « loupe » du clavier : le clavier se ferme et laisse voir les résultats
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
                    keyboard?.hide()
                    if (isTv) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) else focusManager.clearFocus()
                }),
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp)
                    .focusRequester(fieldFocus)
                    .okShowsKeyboard(),
            )
            if (canSpeak) {
                IconButton(
                    modifier = Modifier.padding(end = 14.dp).focusRing(100.dp),
                    onClick = { vm.leaving = true; try { listen.launch(speech) } catch (_: android.content.ActivityNotFoundException) { vm.leaving = false } },
                ) { Icon(Icons.Filled.Mic, contentDescription = "Chercher à la voix", tint = AccentBright, modifier = Modifier.size(28.dp)) }
            }
        }
        val r = results
        when {
            query.trim().length < 2 && vm.searches.isNotEmpty() -> Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Dernières recherches", color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    vm.searches.forEach { q -> NxChip(q, { query = q }) }
                    NxChip("Effacer", { vm.clearSearches() }, outlinedAccent = true)
                }
            }
            query.trim().length < 2 -> EmptyMessage("Tape au moins 2 lettres.")
            r == null -> EmptyMessage("Recherche…")
            r.channels.isEmpty() && r.movies.isEmpty() && r.series.isEmpty() -> EmptyMessage("Aucun résultat pour « ${query.trim()} ».")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (r.channels.isNotEmpty()) {
                    item { SectionTitle("Chaînes (${found(r.channels.size)})") }
                    itemsIndexed(r.channels) { index, ch ->
                        val from = FROM_LIVE + ch.key
                        ChannelRow(vm, ch, Modifier.returnFocus(vm, from), onLongClick = { chMenu = ch }) { vm.rememberSearch(query); vm.playChannel(r.channels, index, from) }
                    }
                }
                if (r.movies.isNotEmpty()) {
                    item { SectionTitle("Films (${found(r.movies.size)})") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(r.movies) { m ->
                                val from = "rm/" + m.key
                                PosterCard(m.name, m.poster, vm.isFavorite(m.key), { vm.rememberSearch(query); vm.navigate(Screen.MovieDetail(m), from) }, Modifier.returnFocus(vm, from).width(150.dp))
                            }
                        }
                    }
                }
                if (r.series.isNotEmpty()) {
                    item { SectionTitle("Séries (${found(r.series.size)})") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(r.series) { s ->
                                val from = "rs/" + s.key
                                PosterCard(s.name, s.cover, vm.isFavorite(s.key), { vm.rememberSearch(query); vm.navigate(Screen.SeriesDetail(s), from) }, Modifier.returnFocus(vm, from).width(150.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
