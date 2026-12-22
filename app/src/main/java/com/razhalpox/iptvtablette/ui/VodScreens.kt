@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.material.icons.automirrored.filled.Sort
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
import androidx.compose.ui.draw.drawBehind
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
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.movieCategories() }
    val cat = vm.movieCategory.takeIf { id -> categories.any { it.id == id } } ?: CAT_ALL
    val raw = remember(vm.catalog, cat, vm.favorites, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.moviesFor(cat) }
    val movies = remember(raw, vm.movieSort) { vm.sortMovies(raw, vm.movieSort) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val catFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, catFocus)
    SplitPane(side = {
        CategoryColumn(categories, cat, { vm.moviesFor(it).size }, { vm.movieCategory = it }, onEdit = { editing = true }, selectedFocus = catFocus)
    }) { paneMod ->
        if (editing) {
            CategoryEditor(vm, TYPE_MOVIE, "Films", { vm.moviesFor(it).size }) {
                editing = false
                if (vm.movieCategories().none { it.id == vm.movieCategory }) vm.movieCategory = CAT_ALL
            }
        }
        val ready = rememberContentReady()
        if (!ready) {
            Box(paneMod)
        } else if (movies.isEmpty()) {
            EmptyMessage(if (cat == CAT_FAV) "Aucun film en favori." else "Aucun film ici.", paneMod)
        } else {
            val state = rememberLazyGridState()
            var lastCat by rememberSaveable { mutableStateOf(cat) }
            LaunchedEffect(cat) { if (cat != lastCat) { state.scrollToItem(0); lastCat = cat } }
            LaunchedEffect(vm.movieSort) { state.scrollToItem(0) }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalIsPhone.current) 120.dp else 168.dp),
                state = state,
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 16.dp),
                modifier = paneMod,
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "tri") {
                    SortBar(vm.movieSort) { vm.setMovieSortPref(it) }
                }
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

/** Barre de tri au-dessus des affiches : par défaut, ajout récent, note, année, A → Z. */
@Composable
private fun SortBar(current: SortMode, onPick: (SortMode) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 10.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = TextDim, modifier = Modifier.size(22.dp))
        Text("Trier", color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SortMode.entries) { m -> NxChip(m.label, { onPick(m) }, filled = m == current) }
        }
    }
}

@Composable
private fun DetailHeader(onBack: () -> Unit) {
    IconButton(modifier = Modifier.focusRing(100.dp), onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun Backdrop(url: String?) {
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.92f),
        )
        // Fondus vers le fond : texte lisible à gauche, image visible à droite
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Bg.copy(alpha = 0.96f), 0.38f to Bg.copy(alpha = 0.82f),
                        0.7f to Bg.copy(alpha = 0.35f), 1f to Bg.copy(alpha = 0.2f),
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Bg))
        )
    }
}

/** Grande affiche avec contour cyan lumineux. */
@Composable
private fun GlowPoster(img: String?, title: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .glow(Accent, 22.dp, 18.dp, 0.36f)
            .clip(shape)
            .background(Surface2)
            .border(2.dp, AccentBright, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(12.dp))
        if (!img.isNullOrBlank()) {
            AsyncImage(model = img, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun MovieDetailScreen(vm: AppViewModel, movie: Movie) {
    val info by produceState<MovieInfo?>(initialValue = null, movie.key) {
        value = try {
            vm.config?.let { vm.repo.movieInfo(it, movie) } ?: MovieInfo(poster = movie.poster)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            MovieInfo(poster = movie.poster)
        }
    }
    // Casting, bande-annonce, résumé et image de TMDB
    val extra by produceState<com.razhalpox.iptvtablette.data.TmdbDetails?>(initialValue = null, movie.key) { value = vm.tmdbDetails(movie, null) }
    // Autres versions du même film (1080p, 4K, 4K Light…) : on choisit celle à lancer
    val versions by produceState(initialValue = emptyList<AppViewModel.MovieVersion>(), movie.key) { value = vm.movieVersions(movie) }
    var chosen by remember(movie.key) { mutableStateOf(movie) }
    // relu à chaque retour du lecteur
    val resume = remember(vm.stack.size, chosen.key) { vm.prefs.getResume(chosen.key) }
    val fav = vm.isFavorite(movie.key)

    val phone = LocalIsPhone.current
    val details: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                Text(movie.name, fontSize = if (phone) 26.sp else 36.sp, lineHeight = if (phone) 32.sp else 42.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
                    if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                if (versions.size > 1) {
                    Text("Version", color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(versions) { v ->
                            NxChip(
                                v.label, { chosen = v.movie },
                                filled = v.movie.key == chosen.key,
                            )
                        }
                    }
                }
                // Les boutons passent à la ligne s'ils ne tiennent pas (téléphone)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    val isTv = LocalIsTv.current
                    LaunchedEffect(Unit) {
                        if (isTv) {
                            kotlinx.coroutines.delay(150)
                            try { playFocus.requestFocus() } catch (_: IllegalStateException) { }
                        }
                    }
                    PrimaryButton(
                        if (resume > 0) "Reprendre à ${formatDuration(resume)}" else "Lecture",
                        { vm.playMovie(chosen) }, icon = Icons.Filled.PlayArrow, height = 58.dp,
                        modifier = Modifier.focusRequester(playFocus),
                    )
                    if (resume > 0) {
                        GhostButton(
                            "Depuis le début", { vm.prefs.setResume(chosen.key, 0, 0); vm.playMovie(chosen) },
                            icon = Icons.Filled.Replay, height = 58.dp,
                        )
                    }
                    extra?.trailerKey?.let { k ->
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = 58.dp)
                    }
                    if (extra != null) {
                        GhostButton("Films similaires", { vm.navigate(Screen.Similar(movie = movie)) }, icon = Icons.Filled.AutoAwesome, height = 58.dp)
                    }
                    // Télécharger pour regarder sans réseau (pas sur le boîtier TV)
                    IconButton(onClick = { vm.toggleFavorite(movie.key) }, modifier = Modifier.focusRing(100.dp).then(Modifier.size(56.dp))) {
                        Icon(
                            if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = "Favori",
                            tint = if (fav) Color(0xFFFFC94D) else Color.White, modifier = Modifier.size(34.dp),
                        )
                    }
                }
                info?.let { i ->
                    if (i.plot.isNotBlank()) Text(i.plot, fontSize = 18.sp, color = Color(0xFFE6EBF2), lineHeight = 27.sp)
                    if (i.director.isNotBlank()) Text("Réalisation : ${i.director}", color = Color(0xFFC9D1DC), fontSize = 16.sp)
                    if (i.cast.isNotBlank() && extra?.cast.isNullOrEmpty()) Text("Avec : ${i.cast}", color = Color(0xFFC9D1DC), fontSize = 16.sp)
                }
                // Résumé TMDB si le fournisseur n'en donne pas
                val ov = extra?.overview.orEmpty()
                if (info != null && info?.plot.isNullOrBlank() && ov.isNotBlank()) {
                    Text(ov, fontSize = 18.sp, color = Color(0xFFE6EBF2), lineHeight = 27.sp)
                }
                extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(it, big = true) { c -> vm.navigate(Screen.Actor(c)) } }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: extra?.backdrop)
        if (phone) {
            // Téléphone : affiche en haut, puis les informations, le tout défile
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailHeader { vm.back() }
                GlowPoster(info?.poster ?: movie.poster, movie.name, Modifier.width(170.dp).align(Alignment.CenterHorizontally))
                details()
            }
        } else {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Column {
                    DetailHeader { vm.back() }
                    Spacer(Modifier.height(10.dp))
                    GlowPoster(info?.poster ?: movie.poster, movie.name, Modifier.width(290.dp))
                }
                Spacer(Modifier.width(40.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    details()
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
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesCategories() }
    val cat = vm.seriesCategory.takeIf { id -> categories.any { it.id == id } } ?: CAT_ALL
    val raw = remember(vm.catalog, cat, vm.favorites, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesFor(cat) }
    val list = remember(raw, vm.seriesSort) { vm.sortSeries(raw, vm.seriesSort) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val catFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, catFocus)
    SplitPane(side = {
        CategoryColumn(categories, cat, { vm.seriesFor(it).size }, { vm.seriesCategory = it }, onEdit = { editing = true }, selectedFocus = catFocus)
    }) { paneMod ->
        if (editing) {
            CategoryEditor(vm, TYPE_SERIES, "Séries", { vm.seriesFor(it).size }) {
                editing = false
                if (vm.seriesCategories().none { it.id == vm.seriesCategory }) vm.seriesCategory = CAT_ALL
            }
        }
        val ready = rememberContentReady()
        if (!ready) {
            Box(paneMod)
        } else if (list.isEmpty()) {
            EmptyMessage(if (cat == CAT_FAV) "Aucune série en favori." else "Aucune série ici.", paneMod)
        } else {
            val state = rememberLazyGridState()
            var lastCat by rememberSaveable { mutableStateOf(cat) }
            LaunchedEffect(cat) { if (cat != lastCat) { state.scrollToItem(0); lastCat = cat } }
            LaunchedEffect(vm.seriesSort) { state.scrollToItem(0) }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalIsPhone.current) 120.dp else 168.dp),
                state = state,
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 16.dp),
                modifier = paneMod,
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "tri") {
                    SortBar(vm.seriesSort) { vm.setSeriesSortPref(it) }
                }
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
    val extra by produceState<com.razhalpox.iptvtablette.data.TmdbDetails?>(initialValue = null, series.key) { value = vm.tmdbDetails(null, series) }
    val info by produceState<SeriesInfo?>(initialValue = null, series.key) {
        value = try {
            vm.config?.let { vm.repo.seriesInfo(it, series) }?.also { vm.rememberSeriesInfo(series.key, it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            null
        }
    }
    val fav = vm.isFavorite(series.key)
    var seasonIdx by rememberSaveable { mutableIntStateOf(0) }
    val refreshKey = vm.stack.size
    // Bouton « Reprendre » : relu à chaque retour sur la fiche (la fiche est recréée en revenant du lecteur)
    val resumeTarget = remember(info) { info?.let { vm.resumeTargetFor(series, it) } }
    // À la première ouverture, la fiche s'ouvre sur la saison de l'épisode à reprendre
    var seasonChosen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(resumeTarget) {
        val t = resumeTarget ?: return@LaunchedEffect
        val i = info ?: return@LaunchedEffect
        if (seasonChosen) return@LaunchedEffect
        seasonChosen = true
        val k = i.seasons.keys.toList().indexOfFirst { key -> i.seasons[key]?.any { it.id == t.episode.id } == true }
        if (k >= 0) seasonIdx = k
    }

    if (LocalIsPhone.current) {
        SeriesDetailPhone(vm, series, info, failed, extra, fav, seasonIdx, { seasonIdx = it }, refreshKey, resumeTarget)
        return
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: extra?.backdrop ?: series.cover)
        Row(
            Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            // Défile si les boutons ne tiennent pas sous l'affiche (écran peu haut, boîtier TV)
            Column(Modifier.width(290.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                DetailHeader { vm.back() }
                Spacer(Modifier.height(10.dp))
                GlowPoster(info?.cover ?: series.cover, series.name, Modifier.fillMaxWidth())
                Spacer(Modifier.height(20.dp))
                resumeTarget?.let { t ->
                    PrimaryButton(
                        t.label, { vm.playEpisode(series, t.episode) },
                        icon = Icons.Filled.PlayArrow, height = 50.dp, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                GhostButton(
                    if (fav) "Dans mes favoris" else "Ajouter aux favoris",
                    { vm.toggleFavorite(series.key) },
                    icon = if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                    accent = true, height = 50.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                extra?.trailerKey?.let { k ->
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Spacer(Modifier.height(12.dp))
                    GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = 50.dp, modifier = Modifier.fillMaxWidth())
                }
                if (extra != null) {
                    Spacer(Modifier.height(12.dp))
                    GhostButton(
                        "Séries similaires", { vm.navigate(Screen.Similar(series = series)) },
                        icon = Icons.Filled.AutoAwesome, height = 50.dp, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.width(40.dp))
            val i = info
            val isTv = LocalIsTv.current
            val firstEpFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            val seasons = i?.seasons?.keys?.toList().orEmpty()
            val idx = seasonIdx.coerceIn(0, (seasons.size - 1).coerceAtLeast(0))
            val episodes = if (i == null || seasons.isEmpty()) emptyList() else i.seasons[seasons[idx]] ?: emptyList()
            LaunchedEffect(episodes.isNotEmpty()) {
                if (isTv && episodes.isNotEmpty()) {
                    kotlinx.coroutines.delay(150)
                    try { firstEpFocus.requestFocus() } catch (_: IllegalStateException) { }
                }
            }
            // Une seule liste qui défile : le titre, le résumé et le casting remontent et disparaissent
            // pour laisser la place aux épisodes ; la ligne des saisons reste collée en haut.
            val epListState = androidx.compose.foundation.lazy.rememberLazyListState()
            // La barre des saisons n'a pas de fond au repos ; un léger dégradé apparaît seulement
            // quand elle reste collée en haut et que les épisodes passent dessous.
            val pinned by remember { androidx.compose.runtime.derivedStateOf { epListState.firstVisibleItemIndex >= 3 } }
            val barAlpha by androidx.compose.animation.core.animateFloatAsState(if (pinned) 1f else 0f, label = "barre")
            // Nouvelle saison choisie alors qu'on était descendu dans la liste : retour au 1er épisode
            LaunchedEffect(idx) {
                if (epListState.firstVisibleItemIndex > 3) epListState.scrollToItem(3)
            }
            LazyColumn(Modifier.weight(1f).fillMaxSize(), state = epListState) {
                item { Spacer(Modifier.height(48.dp)) }
                item {
                    Text(series.name, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                when {
                    failed -> item { Text("Impossible de charger les épisodes.", color = LiveRed) }
                    i == null -> item { CircularProgressIndicator(color = Accent, modifier = Modifier.padding(16.dp)) }
                    else -> {
                        item {
                            Column {
                                val meta = listOfNotNull(
                                    yearOf(i.releaseDate), i.genre.ifBlank { null }, ratingBadge(i.rating),
                                ).joinToString("  ·  ")
                                if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                                val plot = i.plot.ifBlank { extra?.overview.orEmpty() }
                                if (plot.isNotBlank()) {
                                    Text(
                                        plot, fontSize = 17.sp, lineHeight = 25.sp, color = Color(0xFFE6EBF2), maxLines = 4,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                                extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(it, big = false) { c -> vm.navigate(Screen.Actor(c)) } }
                            }
                        }
                        if (seasons.isEmpty()) {
                            item { Text("Aucun épisode disponible.", color = TextDim) }
                        } else {
                            stickyHeader {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .drawBehind {
                                            if (barAlpha > 0f) drawRect(
                                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                                    0f to Bg.copy(alpha = 0.92f * barAlpha),
                                                    0.7f to Bg.copy(alpha = 0.75f * barAlpha),
                                                    1f to Color.Transparent,
                                                ),
                                            )
                                        }
                                        .padding(bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LazyRow(
                                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        items(seasons.size) { k ->
                                            NxChip("Saison ${seasons[k]}", { seasonIdx = k }, filled = k == idx)
                                        }
                                    }
                                }
                            }
                            items(episodes) { e ->
                        val resume = remember(refreshKey, e.id) { vm.prefs.getResume("ep:${e.id}") }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .then(if (e === episodes.firstOrNull()) Modifier.focusRequester(firstEpFocus) else Modifier)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { vm.playEpisode(series, e) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val thumbShape = RoundedCornerShape(12.dp)
                            Box(
                                Modifier
                                    .width(210.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(thumbShape)
                                    .background(Surface2)
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), thumbShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!e.image.isNullOrBlank()) {
                                    AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Box(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .size(36.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                            }
                            Spacer(Modifier.width(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${e.number}. ${e.title.ifBlank { "Épisode ${e.number}" }}",
                                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = Color.White,
                                )
                                if (e.duration.isNotBlank()) Text(e.duration, color = Color(0xFFC9D1DC), fontSize = 14.sp)
                                if (resume > 0) Text("Reprendre à ${formatDuration(resume)}", color = AccentBright, fontSize = 14.sp)
                                if (e.plot.isNotBlank()) {
                                    Text(e.plot, color = Color(0xFFC9D1DC), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        HorizontalDivider(color = Separator)
                            }
                            item { Spacer(Modifier.height(24.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/** Fiche d'une série sur téléphone : tout dans une seule liste qui défile (affiche, infos, saisons, épisodes). */
@Composable
private fun SeriesDetailPhone(
    vm: AppViewModel,
    series: Series,
    info: SeriesInfo?,
    failed: Boolean,
    extra: com.razhalpox.iptvtablette.data.TmdbDetails?,
    fav: Boolean,
    seasonIdx: Int,
    onSeason: (Int) -> Unit,
    refreshKey: Int,
    resumeTarget: AppViewModel.ResumeTarget?,
) {
    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: extra?.backdrop ?: series.cover)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DetailHeader { vm.back() }
                    Row(verticalAlignment = Alignment.Top) {
                        GlowPoster(info?.cover ?: series.cover, series.name, Modifier.width(130.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(series.name, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            info?.let { i ->
                                val meta = listOfNotNull(yearOf(i.releaseDate), i.genre.ifBlank { null }, ratingBadge(i.rating)).joinToString("  ·  ")
                                if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        resumeTarget?.let { t ->
                            PrimaryButton(t.label, { vm.playEpisode(series, t.episode) }, icon = Icons.Filled.PlayArrow, height = 48.dp)
                        }
                        GhostButton(
                            if (fav) "Dans mes favoris" else "Ajouter aux favoris",
                            { vm.toggleFavorite(series.key) },
                            icon = if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                            accent = true, height = 48.dp,
                        )
                        extra?.trailerKey?.let { k ->
                            val ctx = androidx.compose.ui.platform.LocalContext.current
                            GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = 48.dp)
                        }
                        if (extra != null) {
                            GhostButton("Séries similaires", { vm.navigate(Screen.Similar(series = series)) }, icon = Icons.Filled.AutoAwesome, height = 48.dp)
                        }
                    }
                    val plot = info?.plot?.ifBlank { extra?.overview.orEmpty() } ?: extra?.overview.orEmpty()
                    if (plot.isNotBlank()) {
                        Text(plot, fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xFFE6EBF2), maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(it, big = false) { c -> vm.navigate(Screen.Actor(c)) } }
                }
            }
            val i = info
            when {
                failed -> item { Text("Impossible de charger les épisodes.", color = LiveRed, modifier = Modifier.padding(top = 12.dp)) }
                i == null -> item { CircularProgressIndicator(color = Accent, modifier = Modifier.padding(16.dp)) }
                else -> {
                    val seasons = i.seasons.keys.toList()
                    if (seasons.isEmpty()) {
                        item { Text("Aucun épisode disponible.", color = TextDim, modifier = Modifier.padding(top = 12.dp)) }
                    } else {
                        val idx = seasonIdx.coerceIn(0, seasons.lastIndex)
                        val episodes = i.seasons[seasons[idx]] ?: emptyList()
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(seasons.size) { k -> NxChip("Saison ${seasons[k]}", { onSeason(k) }, filled = k == idx) }
                            }
                        }
                        items(episodes) { e ->
                            val resume = remember(refreshKey, e.id) { vm.prefs.getResume("ep:${e.id}") }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { vm.playEpisode(series, e) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val thumbShape = RoundedCornerShape(10.dp)
                                Box(
                                    Modifier
                                        .width(140.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(thumbShape)
                                        .background(Surface2)
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), thumbShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!e.image.isNullOrBlank()) {
                                        AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${e.number}. ${e.title.ifBlank { "Épisode ${e.number}" }}",
                                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        color = Color.White,
                                    )
                                    if (e.duration.isNotBlank()) Text(e.duration, color = Color(0xFFC9D1DC), fontSize = 13.sp)
                                    if (resume > 0) Text("Reprendre à ${formatDuration(resume)}", color = AccentBright, fontSize = 13.sp)
                                }
                            }
                            HorizontalDivider(color = Separator)
                        }
                    }
                }
            }
        }
    }
}

// ===================== Compléments TMDB =====================

/** Ouvre la bande-annonce dans YouTube (ou dans le navigateur s'il n'y a pas l'appli). */
private fun openTrailer(ctx: android.content.Context, key: String) {
    val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("vnd.youtube:$key"))
    val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$key"))
    try {
        ctx.startActivity(app)
    } catch (_: android.content.ActivityNotFoundException) {
        try {
            ctx.startActivity(web)
        } catch (_: Exception) {
            android.widget.Toast.makeText(ctx, "Aucune appli pour lire la bande-annonce (installe YouTube ou SmartTube).", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Casting avec photos. */
@Composable
private fun CastRow(cast: List<com.razhalpox.iptvtablette.data.CastMember>, big: Boolean, onActor: (com.razhalpox.iptvtablette.data.CastMember) -> Unit) {
    val photo = if (big) 96.dp else 64.dp
    Column(Modifier.padding(top = 6.dp)) {
        Text("Casting", color = Color.White, fontSize = if (big) 20.sp else 17.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (big) 18.dp else 12.dp),
        ) {
            items(cast) { c ->
                // Appui sur un acteur : ses films et séries disponibles dans ta playlist
                Column(
                    Modifier
                        .width(photo + 18.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (c.id > 0) Modifier.clickable { onActor(c) } else Modifier)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(photo)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Surface2)
                            .border(1.dp, Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            c.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) },
                            color = TextDim, fontSize = (photo.value / 3).sp, fontWeight = FontWeight.Bold,
                        )
                        if (c.photo != null) {
                            AsyncImage(model = c.photo, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Text(
                        c.name, color = Color.White, fontSize = if (big) 14.sp else 12.sp, maxLines = 2, lineHeight = 17.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (big && c.character.isNotBlank()) {
                        Text(
                            c.character, color = TextDim, fontSize = 12.sp, maxLines = 2, lineHeight = 15.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
