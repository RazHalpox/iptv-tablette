package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.MovieInfo
import com.razhalpox.iptvtablette.data.Series
import com.razhalpox.iptvtablette.data.SeriesInfo

private fun ratingBadge(r: String): String? {
    val v = r.replace(',', '.').toDoubleOrNull() ?: return null
    if (v <= 0.0) return null
    return "★ " + if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
}

private val yearRegex = Regex("(19|20)\\d{2}")
private fun yearOf(date: String): String? = yearRegex.find(date)?.value

// ===================== Films =====================

@Composable
fun MoviesScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        EmptyMessage("Chargement…"); return
    }
    val categoriesAll = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.movieCategories() }
    val cat = vm.movieCategory.takeIf { id -> categoriesAll.any { it.id == id } } ?: CAT_ALL
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.movieCategories() }
    val movies = remember(vm.catalog, cat, vm.favorites, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.moviesFor(cat) }
    Row(Modifier.fillMaxSize()) {
        var editing by rememberSaveable { mutableStateOf(false) }
        CategoryColumn(categories, cat, { vm.moviesFor(it).size }, { vm.movieCategory = it }, onEdit = { editing = true })
        if (editing) {
            CategoryEditor(vm, TYPE_MOVIE, "Films", { vm.moviesFor(it).size }) {
                editing = false
                if (vm.movieCategories().none { it.id == vm.movieCategory }) vm.movieCategory = CAT_ALL
            }
        }
        if (movies.isEmpty()) {
            EmptyMessage(if (cat == CAT_FAV) "Aucun film en favori." else "Aucun film ici.", Modifier.weight(1f))
        } else {
            val state = rememberLazyGridState()
            var lastCat by rememberSaveable { mutableStateOf(cat) }
            LaunchedEffect(cat) { if (cat != lastCat) { state.scrollToItem(0); lastCat = cat } }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = state,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(movies) { m ->
                    PosterCard(
                        title = m.name, image = m.poster, favorite = vm.isFavorite(m.key),
                        badge = ratingBadge(m.rating),
                        onClick = { vm.navigate(Screen.MovieDetail(m)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun Backdrop(url: String?) {
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.18f),
        )
    }
}

@Composable
fun MovieDetailScreen(vm: AppViewModel, movie: Movie) {
    val info by produceState<MovieInfo?>(initialValue = null, movie.key) {
        value = try {
            vm.config?.let { vm.repo.movieInfo(it, movie) } ?: MovieInfo(poster = movie.poster)
        } catch (e: Exception) {
            MovieInfo(poster = movie.poster)
        }
    }
    // relu à chaque retour du lecteur
    val resume = remember(vm.stack.size) { vm.prefs.getResume(movie.key) }
    val fav = vm.isFavorite(movie.key)

    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop)
        Row(
            Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Column {
                DetailHeader { vm.back() }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .width(260.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Surface2)
                ) {
                    val img = info?.poster ?: movie.poster
                    if (!img.isNullOrBlank()) {
                        AsyncImage(model = img, contentDescription = movie.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.width(32.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(movie.name, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                val i = info
                if (i == null) {
                    CircularProgressIndicator(color = Accent)
                } else {
                    val meta = listOfNotNull(
                        yearOf(i.releaseDate),
                        i.genre.ifBlank { null },
                        i.duration.ifBlank { null },
                        ratingBadge(i.rating.ifBlank { movie.rating }),
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) Text(meta, color = Accent, fontSize = 15.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.playMovie(movie) }, modifier = Modifier.height(52.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (resume > 0) "Reprendre à ${formatDuration(resume)}" else "Lecture", fontSize = 16.sp)
                    }
                    if (resume > 0) {
                        OutlinedButton(
                            onClick = { vm.prefs.setResume(movie.key, 0, 0); vm.playMovie(movie) },
                            modifier = Modifier.height(52.dp),
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Depuis le début")
                        }
                    }
                    IconButton(onClick = { vm.toggleFavorite(movie.key) }) {
                        Icon(
                            if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = "Favori",
                            tint = if (fav) Color(0xFFFFC94D) else TextDim, modifier = Modifier.size(30.dp),
                        )
                    }
                }
                info?.let { i ->
                    if (i.plot.isNotBlank()) Text(i.plot, fontSize = 16.sp, color = Color(0xFFDDE3EA), lineHeight = 23.sp)
                    if (i.director.isNotBlank()) Text("Réalisation : ${i.director}", color = TextDim, fontSize = 14.sp)
                    if (i.cast.isNotBlank()) Text("Avec : ${i.cast}", color = TextDim, fontSize = 14.sp)
                }
            }
        }
    }
}

// ===================== Séries =====================

@Composable
fun SeriesScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        EmptyMessage("Chargement…"); return
    }
    if (vm.config?.isXtream == false) {
        EmptyMessage("Les séries sont disponibles avec un compte Xtream Codes. Avec un lien M3U, les épisodes apparaissent dans Films.")
        return
    }
    val categoriesAll = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesCategories() }
    val cat = vm.seriesCategory.takeIf { id -> categoriesAll.any { it.id == id } } ?: CAT_ALL
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesCategories() }
    val list = remember(vm.catalog, cat, vm.favorites, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesFor(cat) }
    Row(Modifier.fillMaxSize()) {
        var editing by rememberSaveable { mutableStateOf(false) }
        CategoryColumn(categories, cat, { vm.seriesFor(it).size }, { vm.seriesCategory = it }, onEdit = { editing = true })
        if (editing) {
            CategoryEditor(vm, TYPE_SERIES, "Séries", { vm.seriesFor(it).size }) {
                editing = false
                if (vm.seriesCategories().none { it.id == vm.seriesCategory }) vm.seriesCategory = CAT_ALL
            }
        }
        if (list.isEmpty()) {
            EmptyMessage(if (cat == CAT_FAV) "Aucune série en favori." else "Aucune série ici.", Modifier.weight(1f))
        } else {
            val state = rememberLazyGridState()
            var lastCat by rememberSaveable { mutableStateOf(cat) }
            LaunchedEffect(cat) { if (cat != lastCat) { state.scrollToItem(0); lastCat = cat } }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = state,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(list) { s ->
                    PosterCard(
                        title = s.name, image = s.cover, favorite = vm.isFavorite(s.key),
                        badge = ratingBadge(s.rating),
                        onClick = { vm.navigate(Screen.SeriesDetail(s)) },
                    )
                }
            }
        }
    }
}

@Composable
fun SeriesDetailScreen(vm: AppViewModel, series: Series) {
    var failed by remember { mutableStateOf(false) }
    val info by produceState<SeriesInfo?>(initialValue = null, series.key) {
        value = try {
            vm.config?.let { vm.repo.seriesInfo(it, series) }
        } catch (e: Exception) {
            failed = true
            null
        }
    }
    val fav = vm.isFavorite(series.key)
    var seasonIdx by rememberSaveable { mutableIntStateOf(0) }
    val refreshKey = vm.stack.size

    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: series.cover)
        Row(
            Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Column(Modifier.width(260.dp)) {
                DetailHeader { vm.back() }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Surface2)
                ) {
                    val img = info?.cover ?: series.cover
                    if (!img.isNullOrBlank()) {
                        AsyncImage(model = img, contentDescription = series.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { vm.toggleFavorite(series.key) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = null,
                        tint = if (fav) Color(0xFFFFC94D) else TextDim,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (fav) "Dans mes favoris" else "Ajouter aux favoris")
                }
            }
            Spacer(Modifier.width(32.dp))
            Column(
                Modifier
                    .weight(1f)
                    .padding(top = 48.dp)
            ) {
                Text(series.name, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                val i = info
                when {
                    failed -> Text("Impossible de charger les épisodes.", color = LiveRed)
                    i == null -> CircularProgressIndicator(color = Accent, modifier = Modifier.padding(16.dp))
                    else -> {
                        val meta = listOfNotNull(
                            yearOf(i.releaseDate), i.genre.ifBlank { null }, ratingBadge(i.rating),
                        ).joinToString("  ·  ")
                        if (meta.isNotBlank()) Text(meta, color = Accent, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                        if (i.plot.isNotBlank()) {
                            Text(
                                i.plot, fontSize = 15.sp, color = Color(0xFFDDE3EA), maxLines = 4,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 10.dp),
                            )
                        }
                        val seasons = i.seasons.keys.toList()
                        if (seasons.isEmpty()) {
                            Text("Aucun épisode disponible.", color = TextDim)
                        } else {
                            val idx = seasonIdx.coerceIn(0, seasons.lastIndex)
                            LazyRow(Modifier.padding(vertical = 6.dp)) {
                                items(seasons.size) { k ->
                                    FilterChip(
                                        selected = k == idx, onClick = { seasonIdx = k },
                                        label = { Text("Saison ${seasons[k]}") },
                                        modifier = Modifier.padding(end = 8.dp),
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = Color.Black),
                                    )
                                }
                            }
                            val episodes = i.seasons[seasons[idx]] ?: emptyList()
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(episodes) { e ->
                                    val resume = remember(refreshKey, e.id) { vm.prefs.getResume("ep:${e.id}") }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { vm.playEpisode(series, e) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .width(180.dp)
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Surface2),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = TextDim, modifier = Modifier.size(36.dp))
                                            if (!e.image.isNullOrBlank()) {
                                                AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                        Spacer(Modifier.width(16.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "${e.number}. ${e.title.ifBlank { "Épisode ${e.number}" }}",
                                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                            if (e.duration.isNotBlank()) Text(e.duration, color = TextDim, fontSize = 13.sp)
                                            if (resume > 0) Text("Reprendre à ${formatDuration(resume)}", color = Accent, fontSize = 13.sp)
                                            if (e.plot.isNotBlank()) {
                                                Text(e.plot, color = TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = Surface2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
