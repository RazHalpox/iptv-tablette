@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.MovieInfo
import com.razhalpox.iptvtablette.data.Series
import com.razhalpox.iptvtablette.data.SeriesInfo
import kotlinx.coroutines.launch

private val yearRegex = Regex("(19|20)\\d{2}")
private fun yearOf(date: String): String? = yearRegex.find(date)?.value

/** « 2026  ·  Action, Aventure  ·  1 h 52  ·  ★ 7,4 » ; la durée et la note ne se coupent pas en fin de ligne. */
private fun metaLine(year: String?, genre: String, duration: String, rating: String?): String =
    listOfNotNull(year, genre.ifBlank { null }, duration.ifBlank { null }?.replace(' ', '\u00A0'), rating?.replace(' ', '\u00A0')).joinToString("  ·  ")

// ===================== Films =====================

@Composable
fun MoviesScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm); return
    }
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.movieCategories() }
    val cat = vm.movieCategory.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id ?: CAT_ALL
    val watched = rememberWatched(vm, cat)
    val raw = remember(vm.catalog, cat, vm.favorites, watched, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.moviesFor(cat) }
    // L'historique garde son ordre : le dernier regardé en premier
    val movies = remember(raw, vm.movieSort, cat) { if (cat == CAT_HIST) raw else vm.sortMovies(raw, vm.movieSort) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val here = categories.firstOrNull { it.id == cat && cat != CAT_ALL }?.let { CategoryScope(TYPE_MOVIE, it.id, it.name) }
    val search = rememberSectionSearch(vm)
    val state = rememberPosterGrid(cat + "/" + if (cat == CAT_HIST) raw.firstOrNull()?.key else vm.movieSort.name)
    SplitPane(side = {
        SectionCategories(search, categories, cat, { vm.movieCategory = it }, { editing = true }, "Films", vm.favoriteMovies().size)
    }) { paneMod ->
        if (editing) {
            CategoryEditor(vm, TYPE_MOVIE, "Films", { vm.moviesFor(it).size }) {
                editing = false
                if (vm.movieCategories().none { it.id == vm.movieCategory }) vm.movieCategory = CAT_ALL
            }
        }
        val ready = rememberContentReady()
        if (search.open) {
            key(search.session) { SearchPane(vm, SearchScope.MOVIES, search.field, paneMod, here?.let { WithinCategory(it, search.inCategory, search::limit) }, search::close) }
        } else if (!ready) {
            Box(paneMod)
        } else if (movies.isEmpty()) {
            EmptyMessage(
                when (cat) {
                    CAT_FAV -> "Aucun film en favori.\nAppuie sur l'étoile dans la fiche d'un film, ou fais un appui long sur son affiche, pour le retrouver ici."
                    CAT_HIST -> "Aucun film regardé pour l'instant.\nLes films que tu lances s'afficheront ici, le dernier en premier."
                    else -> "Aucun film ici."
                }, paneMod,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalIsPhone.current) 120.dp else 168.dp),
                state = state,
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 16.dp),
                modifier = paneMod,
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "tri") {
                    if (cat == CAT_HIST) HistoryBar(search, movies = true) { vm.clearHistory(movies = true) }
                    else SortBar(vm.movieSort, search) { vm.setMovieSortPref(it) }
                }
                items(movies) { m -> MoviePoster(vm, m, FROM_MOVIES + m.key, badge = ratingBadge(m.rating), watched = watched[m.key]) }
            }
        }
    }
}

/** Ce qui a été regardé, et quand, si c'est la catégorie Historique qui est affichée. */
@Composable
private fun rememberWatched(vm: AppViewModel, cat: String): Map<String, com.razhalpox.iptvtablette.data.Watched> {
    val history = if (cat == CAT_HIST) vm.history else emptyList()
    return remember(history) { history.associateBy { it.key } }
}

/**
 * Position dans la grille d'affiches : elle revient en haut quand [place] change (catégorie, tri, ou nouveau titre en tête de
 * l'historique), pas en revenant d'une fiche ou de la recherche.
 */
@Composable
private fun rememberPosterGrid(place: String): androidx.compose.foundation.lazy.grid.LazyGridState {
    val state = rememberLazyGridState()
    var last by rememberSaveable { mutableStateOf(place) }
    LaunchedEffect(place) { if (place != last) { state.scrollToItem(0); last = place } }
    return state
}

/** Recherche ouverte dans Films ou Séries, dans la catégorie en cours ou dans toute la rubrique, et où va la sélection de la télécommande. */
private class SectionSearch(
    private val vm: AppViewModel, private val openedAt: androidx.compose.runtime.MutableIntState, private val limited: androidx.compose.runtime.MutableState<Boolean>,
) {
    val field = androidx.compose.ui.focus.FocusRequester()
    val category = androidx.compose.ui.focus.FocusRequester()
    /** Ouverte depuis que cette rubrique a été choisie. Rouvrir « Films » par le menu ou l'accueil montre les films, pas l'ancienne recherche. */
    val open: Boolean get() = openedAt.intValue == vm.tabPicks
    /** Une recherche abandonnée en changeant de rubrique ne doit pas remplir la suivante : chacune a sa propre mémoire. */
    val session: Int get() = openedAt.intValue
    val inCategory: Boolean get() = limited.value

    fun limit(on: Boolean) { limited.value = on }

    fun start(inCategory: Boolean) {
        limited.value = inCategory
        if (open) vm.focusContent++ else openedAt.intValue = vm.tabPicks
    }

    /** Retour aux affiches ; à la télécommande, la sélection revient sur la catégorie en cours. */
    fun close() {
        leave()
        vm.focusContent++
    }

    /** Une catégorie a été choisie pendant la recherche. */
    fun leave() { openedAt.intValue = -1 }
}

@Composable
private fun rememberSectionSearch(vm: AppViewModel): SectionSearch {
    val openedAt = rememberSaveable { mutableIntStateOf(-1) }
    val limited = rememberSaveable { mutableStateOf(false) }
    val s = remember(vm, openedAt, limited) { SectionSearch(vm, openedAt, limited) }
    FocusContentOnOk(vm, if (s.open) s.field else s.category)
    androidx.activity.compose.BackHandler(enabled = s.open) { s.close() }
    return s
}

/**
 * Catégories de Films ou de Séries, avec la loupe (qui cherche dans toute la rubrique) et le nombre de favoris.
 * Sur téléphone, la recherche prend leur place, et cette loupe est la seule : elle cherche d'abord dans la catégorie affichée.
 */
@Composable
private fun SectionCategories(
    search: SectionSearch, categories: List<com.razhalpox.iptvtablette.data.Category>, selected: String, onSelect: (String) -> Unit, onEdit: () -> Unit,
    title: String, favorites: Int,
) {
    val phone = LocalIsPhone.current
    if (search.open && phone) return
    CategoryColumn(
        categories, if (search.open && !search.inCategory) CAT_ALL else selected, { search.leave(); onSelect(it) }, onEdit = onEdit, selectedFocus = search.category,
        title = title, onSearch = { search.start(phone) }, favorites = favorites,
    )
}

/** Barre de tri au-dessus des affiches : par défaut, ajout récent, note, année, A → Z ; à droite, la loupe de cette catégorie. */
@Composable
private fun SortBar(current: SortMode, search: SectionSearch, onPick: (SortMode) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 10.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = TextDim, modifier = Modifier.size(22.dp))
        Text("Trier", color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // Marge de côté : la lueur du tri choisi n'est pas coupée au bord
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(SortMode.entries) { i, m ->
                NxChip(m.label, { onPick(m) }, if (i == 0) Modifier.arrowTo(android.view.KeyEvent.KEYCODE_DPAD_LEFT, search.category) else Modifier, filled = m == current)
            }
        }
        if (!LocalIsPhone.current) SearchButton("Chercher dans cette catégorie") { search.start(true) }
    }
}

/** Au-dessus de l'historique, à la place du tri : « Effacer », et la loupe pour y chercher. */
@Composable
private fun HistoryBar(search: SectionSearch, movies: Boolean, onClear: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.History, contentDescription = null, tint = TextDim, modifier = Modifier.size(22.dp))
            Text(
                if (movies) "Le dernier regardé en premier" else "La dernière regardée en premier", color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            NxChip("Effacer", { asking = true }, Modifier.arrowTo(android.view.KeyEvent.KEYCODE_DPAD_LEFT, search.category))
        }
        if (!LocalIsPhone.current) SearchButton("Chercher dans l'historique") { search.start(true) }
    }
    if (asking) NxDialog(
        onDismissRequest = { asking = false },
        title = { Text("Effacer l'historique des ${if (movies) "films" else "séries"} ?") },
        text = { Text("Tes favoris, tes « vus » et tes lectures en cours ne changent pas.", lineHeight = 22.sp) },
        confirmButton = {
            androidx.compose.material3.TextButton(modifier = Modifier.focusRing(100.dp), onClick = { asking = false; onClear() }) { Text("Effacer", color = LiveRed) }
        },
        dismissButton = { androidx.compose.material3.TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { asking = false }) { Text("Non, garder") } },
    )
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
                        0f to Bg.copy(alpha = 0.96f), 0.4f to Bg.copy(alpha = 0.84f),
                        0.72f to Bg.copy(alpha = 0.5f), 1f to Bg.copy(alpha = 0.28f),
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

/** Texte posé sur l'image de fond : une ombre le garde lisible même sur un ciel clair. */
@Composable
private fun onImage(): androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current.copy(
    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(0f, 2f), 12f),
)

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
    // Déjà ouverte (retour du lecteur, d'un acteur…) : la fiche se réaffiche tout de suite, au même endroit
    val info by produceState(vm.cachedMovieInfo(movie.key), movie.key) {
        if (value != null) return@produceState
        value = try {
            vm.config?.let { vm.repo.movieInfo(it, movie) }?.also { vm.rememberMovieInfo(movie.key, it) } ?: MovieInfo(poster = movie.poster)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            MovieInfo(poster = movie.poster)
        }
    }
    // Casting, bande-annonce, résumé et image de TMDB
    val extra by produceState(vm.cachedDetails(movie.key), movie.key) { if (value == null) value = vm.tmdbDetails(movie, null) }
    // Autres versions du même film (1080p, 4K, 4K Light…) : on choisit celle à lancer
    val versions by produceState(initialValue = emptyList<AppViewModel.MovieVersion>(), movie.key) { value = vm.movieVersions(movie) }
    var chosenKey by rememberSaveable(movie.key) { mutableStateOf(movie.key) }
    val chosen = versions.firstOrNull { it.movie.key == chosenKey }?.movie ?: movie
    val resume = vm.resumeOf(chosen.key)
    val fav = vm.isFavorite(movie.key)
    val seen = vm.isSeen(chosen.key)
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    ScreenFocus(vm, playFocus)

    val phone = LocalIsPhone.current
    val details: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                Text(movie.name, fontSize = if (phone) 26.sp else 36.sp, lineHeight = if (phone) 32.sp else 42.sp, fontWeight = FontWeight.Bold, color = Color.White, style = onImage())
                val i = info
                if (i == null) {
                    CircularProgressIndicator(color = Accent)
                } else {
                    val meta = metaLine(yearOf(i.releaseDate), i.genre, i.duration, ratingBadge(i.rating.ifBlank { movie.rating }))
                    if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = if (phone) 16.sp else 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium, style = onImage())
                }
                if (versions.size > 1) {
                    Text("Version", color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(versions) { v ->
                            NxChip(
                                v.label, { chosenKey = v.movie.key },
                                filled = v.movie.key == chosen.key,
                            )
                        }
                    }
                }
                // Les boutons passent à la ligne s'ils ne tiennent pas (téléphone)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    PrimaryButton(
                        if (resume > 0) "Reprendre à ${formatDuration(resume)}" else "Lecture",
                        { vm.playMovie(chosen) }, icon = Icons.Filled.PlayArrow, height = if (phone) 50.dp else 58.dp,
                        modifier = Modifier.focusRequester(playFocus),
                    )
                    if (resume > 0) {
                        GhostButton(
                            "Depuis le début", { vm.prefs.setResume(chosen.key, 0, 0); vm.playMovie(chosen) },
                            icon = Icons.Filled.Replay, height = if (phone) 45.dp else 58.dp,
                        )
                    }
                    extra?.trailerKey?.let { k ->
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = if (phone) 45.dp else 58.dp)
                    }
                    if (extra != null) {
                        GhostButton(
                            "Films similaires", { vm.navigate(Screen.Similar(movie = movie), "similar") },
                            icon = Icons.Filled.AutoAwesome, height = if (phone) 45.dp else 58.dp, modifier = Modifier.returnFocus(vm, "similar"),
                        )
                    }
                    // Ensemble : l'étoile ne se retrouve pas seule sur une ligne
                    Row(horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        SeenButton(seen, { vm.setMovieSeen(chosen, !seen) }, height = if (phone) 45.dp else 58.dp)
                        IconButton(onClick = { vm.toggleFavorite(movie.key) }, modifier = Modifier.focusRing(100.dp).then(Modifier.size(if (phone) 48.dp else 56.dp))) {
                            Icon(
                                if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = if (fav) "Retirer des favoris" else "Ajouter aux favoris",
                                tint = if (fav) Gold else Color.White, modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }
                info?.let { i ->
                    if (i.plot.isNotBlank()) Text(i.plot, fontSize = if (phone) 16.sp else 18.sp, color = Color(0xFFE6EBF2), lineHeight = if (phone) 24.sp else 27.sp, style = onImage())
                    if (i.director.isNotBlank()) Text("Réalisation : ${i.director}", color = Color(0xFFC9D1DC), fontSize = 16.sp, style = onImage())
                    if (i.cast.isNotBlank() && extra?.cast.isNullOrEmpty()) Text("Avec : ${i.cast}", color = Color(0xFFC9D1DC), fontSize = 16.sp, lineHeight = 23.sp, style = onImage())
                }
                // Résumé TMDB si le fournisseur n'en donne pas
                val ov = extra?.overview.orEmpty()
                if (info != null && info?.plot.isNullOrBlank() && ov.isNotBlank()) {
                    Text(ov, fontSize = if (phone) 16.sp else 18.sp, color = Color(0xFFE6EBF2), lineHeight = if (phone) 24.sp else 27.sp, style = onImage())
                }
                extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(vm, it, big = true) }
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
                val scroll = rememberScrollState()
                val usual = LocalBringIntoViewSpec.current
                val tv = LocalIsTv.current
                CompositionLocalProvider(LocalBringIntoViewSpec provides remember(scroll, usual, tv) { if (tv) TopFirst(scroll, usual) else usual }) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(scroll)
                            .padding(top = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides usual) { details() } // rangées de versions et d'acteurs
                    }
                }
            }
        }
    }
}

/**
 * Défilement d'une page à la télécommande : tant que l'élément sélectionné tient sur le premier écran, la page reste tout en
 * haut. Avec la règle habituelle des télés ([usual]), qui le remonte au tiers de l'écran, un long titre perdait sa première ligne.
 */
private class TopFirst(private val scroll: ScrollState, private val usual: BringIntoViewSpec) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (scroll.value + offset + size <= containerSize) 0f - scroll.value else usual.calculateScrollDistance(offset, size, containerSize)
}

// ===================== Séries =====================

@Composable
fun SeriesScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm); return
    }
    if (vm.config?.isXtream == false) {
        EmptyMessage("Les séries sont disponibles avec un compte Xtream Codes. Avec un lien M3U, les épisodes apparaissent dans Films.")
        return
    }
    val categories = remember(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesCategories() }
    val cat = vm.seriesCategory.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id ?: CAT_ALL
    val watched = rememberWatched(vm, cat)
    val raw = remember(vm.catalog, cat, vm.favorites, watched, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin) { vm.seriesFor(cat) }
    val list = remember(raw, vm.seriesSort, cat) { if (cat == CAT_HIST) raw else vm.sortSeries(raw, vm.seriesSort) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val here = categories.firstOrNull { it.id == cat && cat != CAT_ALL }?.let { CategoryScope(TYPE_SERIES, it.id, it.name) }
    val search = rememberSectionSearch(vm)
    val state = rememberPosterGrid(cat + "/" + if (cat == CAT_HIST) raw.firstOrNull()?.key else vm.seriesSort.name)
    SplitPane(side = {
        SectionCategories(search, categories, cat, { vm.seriesCategory = it }, { editing = true }, "Séries", vm.favoriteSeries().size)
    }) { paneMod ->
        if (editing) {
            CategoryEditor(vm, TYPE_SERIES, "Séries", { vm.seriesFor(it).size }) {
                editing = false
                if (vm.seriesCategories().none { it.id == vm.seriesCategory }) vm.seriesCategory = CAT_ALL
            }
        }
        val ready = rememberContentReady()
        if (search.open) {
            key(search.session) { SearchPane(vm, SearchScope.SERIES, search.field, paneMod, here?.let { WithinCategory(it, search.inCategory, search::limit) }, search::close) }
        } else if (!ready) {
            Box(paneMod)
        } else if (list.isEmpty()) {
            EmptyMessage(
                when (cat) {
                    CAT_FAV -> "Aucune série en favori.\nAppuie sur « Favori » dans la fiche d'une série, ou fais un appui long sur son affiche, pour la retrouver ici."
                    CAT_HIST -> "Aucune série regardée pour l'instant.\nLes séries que tu lances s'afficheront ici, la dernière en premier."
                    else -> "Aucune série ici."
                }, paneMod,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalIsPhone.current) 120.dp else 168.dp),
                state = state,
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 16.dp),
                modifier = paneMod,
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "tri") {
                    if (cat == CAT_HIST) HistoryBar(search, movies = false) { vm.clearHistory(movies = false) }
                    else SortBar(vm.seriesSort, search) { vm.setSeriesSortPref(it) }
                }
                items(list) { s -> SeriesPoster(vm, s, FROM_SERIES + s.key, badge = ratingBadge(s.rating), watched = watched[s.key]) }
            }
        }
    }
}

/** Place du premier épisode dans la liste de la fiche (après le titre, les infos et la ligne des saisons). */
private const val FIRST_EPISODE = 4
private const val FIRST_EPISODE_PHONE = 2

@Composable
fun SeriesDetailScreen(vm: AppViewModel, series: Series) {
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val extra by produceState(vm.cachedDetails(series.key), series.key) { if (value == null) value = vm.tmdbDetails(null, series) }
    // Déjà ouverte (retour du lecteur, d'un acteur…) : la fiche se réaffiche tout de suite, au même endroit,
    // et la liste des épisodes se met à jour derrière
    val info by produceState(vm.cachedSeriesInfo(series.key), series.key, attempt) {
        failed = false
        try {
            vm.config?.let { vm.repo.seriesInfo(it, series) }?.let {
                vm.rememberSeriesInfo(series.key, it)
                value = it
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = value == null
        }
    }
    val fav = vm.isFavorite(series.key)
    val seen = vm.isSeen(series.key)
    val phone = LocalIsPhone.current
    // Bouton « Reprendre » : relu à chaque retour sur la fiche
    val resumeTarget = remember(info, vm.progressStamp) { info?.let { vm.resumeTargetFor(series, it) } }
    var seasonIdx by rememberSaveable { mutableIntStateOf(-1) } // -1 : pas encore choisie
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val firstEpisode = if (phone) FIRST_EPISODE_PHONE else FIRST_EPISODE

    LaunchedEffect(info != null) {
        val i = info ?: return@LaunchedEffect
        val back = vm.returnTo
        // Première ouverture, ou retour du lecteur par le bouton « Reprendre » : saison de l'épisode à reprendre.
        // Retour d'un épisode de la liste : saison du dernier épisode regardé (on a pu en enchaîner plusieurs).
        val played = back?.takeIf { it.startsWith(FROM_EPISODE) }?.removePrefix(FROM_EPISODE)
        val id = played ?: vm.resumeTargetFor(series, i)?.episode?.id?.takeIf { seasonIdx < 0 || back == "resume" }
        val k = i.seasons.values.indexOfFirst { list -> list.any { it.id == id } }
        seasonIdx = if (k >= 0) k else seasonIdx.coerceAtLeast(0)
        if (played == null || k < 0) return@LaunchedEffect
        val at = firstEpisode + i.seasons.values.elementAt(k).indexOfFirst { it.id == played }
        androidx.compose.runtime.withFrameNanos { }
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == at }) listState.scrollToItem((at - 1).coerceAtLeast(0))
    }
    // Nouvelle saison choisie alors qu'on était descendu dans la liste : retour au premier épisode
    val onSeason: (Int) -> Unit = { k ->
        seasonIdx = k
        if (listState.firstVisibleItemIndex >= firstEpisode) scope.launch { listState.scrollToItem(firstEpisode - 1) }
    }
    // Boîtier TV : la sélection démarre sur « Reprendre » (ou sur le premier épisode si tout a été vu)
    val mainFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    ScreenFocus(vm, mainFocus, ready = info != null || failed)

    if (phone) {
        SeriesDetailPhone(vm, series, info, failed, { attempt++ }, extra, fav, seen, seasonIdx, onSeason, resumeTarget, listState)
        return
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: extra?.backdrop ?: series.cover)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp)) {
            // Écran peu haut : l'affiche rétrécit pour que tous les boutons restent visibles dessous (314 dp avec la flèche)
            val posterWidth = ((maxHeight - 314.dp) * (2f / 3f)).coerceIn(150.dp, 290.dp)
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(290.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth()) { DetailHeader { vm.back() } }
                    Spacer(Modifier.height(10.dp))
                    GlowPoster(info?.cover ?: series.cover, series.name, Modifier.width(posterWidth))
                    Spacer(Modifier.height(20.dp))
                    resumeTarget?.let { t ->
                        PrimaryButton(
                            t.label, { vm.playEpisode(series, t.episode, "resume") }, icon = Icons.Filled.PlayArrow, height = 50.dp,
                            modifier = Modifier.fillMaxWidth().focusRequester(mainFocus).returnFocus(vm, "resume"),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(
                            "Favori", { vm.toggleFavorite(series.key) },
                            icon = if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                            accent = fav, height = 50.dp,
                            modifier = Modifier.weight(1f).semantics { contentDescription = if (fav) "Retirer des favoris" else "Ajouter aux favoris" },
                        )
                        SeenButton(seen, { vm.setSeriesSeen(series, !seen) }, height = 50.dp, what = "toute la série", feminine = true)
                    }
                    extra?.trailerKey?.let { k ->
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        Spacer(Modifier.height(12.dp))
                        GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = 50.dp, modifier = Modifier.fillMaxWidth())
                    }
                    if (extra != null) {
                        Spacer(Modifier.height(12.dp))
                        GhostButton(
                            "Séries similaires", { vm.navigate(Screen.Similar(series = series), "similar") },
                            icon = Icons.Filled.AutoAwesome, height = 50.dp, modifier = Modifier.fillMaxWidth().returnFocus(vm, "similar"),
                        )
                    }
                }
                Spacer(Modifier.width(40.dp))
                val i = info
                val seasons = i?.seasons?.keys?.toList().orEmpty()
                val idx = seasonIdx.coerceIn(0, (seasons.size - 1).coerceAtLeast(0))
                val episodes = if (i == null || seasons.isEmpty()) emptyList() else i.seasons[seasons[idx]] ?: emptyList()
                // Une seule liste qui défile : le titre, le résumé et le casting remontent et disparaissent
                // pour laisser la place aux épisodes ; la ligne des saisons reste collée en haut.
                LazyColumn(Modifier.weight(1f).fillMaxSize(), state = listState) {
                    item { Spacer(Modifier.height(48.dp)) }
                    item {
                        Text(series.name, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = Color.White, style = onImage(), modifier = Modifier.fadeAtTop(listState, 1))
                    }
                    when {
                        failed -> item { EpisodesFailed(Modifier.focusRequester(mainFocus)) { attempt++ } }
                        i == null -> item { CircularProgressIndicator(color = Accent, modifier = Modifier.padding(16.dp)) }
                        else -> {
                            item {
                                Column(Modifier.fadeAtTop(listState, 2)) {
                                    val meta = metaLine(yearOf(i.releaseDate), i.genre, "", ratingBadge(i.rating))
                                    if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium, style = onImage(), modifier = Modifier.padding(top = 6.dp))
                                    val plot = i.plot.ifBlank { extra?.overview.orEmpty() }
                                    if (plot.isNotBlank()) PlotText(plot, 4, 17.sp, 25.sp, Modifier.padding(vertical = 10.dp))
                                    extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(vm, it, big = false) }
                                }
                            }
                            if (seasons.isEmpty()) {
                                item { Text("Aucun épisode disponible.", color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp)) }
                            } else {
                                stickyHeader { SeasonRow(seasons, idx, onSeason, Modifier.padding(bottom = 6.dp)) }
                                itemsIndexed(episodes, key = { _, e -> e.id }) { n, e ->
                                    EpisodeRow(
                                        vm, series, i, e,
                                        Modifier.fadeAtTop(listState, FIRST_EPISODE + n)
                                            .then(if (n == 0 && resumeTarget == null) Modifier.focusRequester(mainFocus) else Modifier),
                                    )
                                }
                                item { Spacer(Modifier.height(24.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Élément n° [index] de la fiche d'une série : il s'efface en douceur en quittant le haut de la page. Pour un épisode, c'est juste
 * sous la ligne des saisons, qui y reste collée : elle est ainsi posée sur l'image de fond, sans bande sombre derrière elle.
 */
private fun Modifier.fadeAtTop(list: LazyListState, index: Int): Modifier = composed {
    val soft = with(LocalDensity.current) { 14.dp.roundToPx() }
    // Hauteur déjà passée au-dessus de la limite : 0 pour tout ce qui est plus bas, qui ne se redessine donc pas
    val above by remember(list, index, soft) {
        derivedStateOf {
            val shown = list.layoutInfo.visibleItemsInfo
            fun item(n: Int) = shown.firstOrNull { it.index == n }
            val limit = if (index < FIRST_EPISODE) soft else item(FIRST_EPISODE - 1)?.let { it.offset + it.size } ?: 0
            (limit - (item(index)?.offset ?: limit)).coerceAtLeast(0)
        }
    }
    graphicsLayer { compositingStrategy = if (above > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            if (above > 0) drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = (above - soft).toFloat(), endY = (above + minOf(above, soft)).toFloat()),
                blendMode = BlendMode.DstIn,
            )
        }
}

/** Ligne des saisons ; elle s'ouvre sur la saison en cours, même si c'est la quinzième. */
@Composable
private fun SeasonRow(seasons: List<Int>, current: Int, onSeason: (Int) -> Unit, modifier: Modifier = Modifier) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))
    LazyRow(
        state = state,
        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        // 12 dp de plus de chaque côté que la page : le halo de la première saison n'est plus coupé net
        modifier = modifier.layout { m, c ->
            val e = 12.dp.roundToPx()
            val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * e, maxWidth = c.maxWidth + 2 * e))
            layout(c.maxWidth, p.height) { p.place(-e, 0) }
        },
    ) {
        items(seasons.size) { k ->
            // Verre sombre : le nom reste lisible sur une image claire
            NxChip(seasonLabel(seasons[k]), { onSeason(k) }, Modifier.background(Bg.copy(alpha = 0.45f), RoundedCornerShape(50)), filled = k == current)
        }
    }
}

/** Petit bouton « Vu » d'une fiche : rond vide, puis coche une fois que c'est vu. [what] : ce qu'il marque, pour les lecteurs d'écran. */
@Composable
private fun SeenButton(seen: Boolean, onToggle: () -> Unit, height: androidx.compose.ui.unit.Dp, what: String = "", feminine: Boolean = false) = GhostButton(
    "Vu", onToggle, Modifier.semantics { contentDescription = seenLabel(seen, what, feminine) },
    icon = if (seen) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, accent = seen, height = height,
)

private fun seenLabel(seen: Boolean, what: String, feminine: Boolean) =
    "Marquer " + (if (what.isEmpty()) "" else "$what ") + "comme " + (if (seen) "non vu" else "vu") + if (feminine) "e" else ""

/** La même coche, sans texte (épisodes, fiche série du téléphone). */
@Composable
private fun SeenCheck(seen: Boolean, what: String, feminine: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = modifier.focusRing(100.dp).size(48.dp)) {
        Icon(
            if (seen) Icons.Filled.CheckCircle else Icons.Filled.CheckCircleOutline, contentDescription = seenLabel(seen, what, feminine),
            tint = if (seen) AccentBright else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(28.dp),
        )
    }
}

/** Appui long sur un épisode : le marquer comme vu, lui seul, avec tous ceux d'avant, ou avec sa saison. */
@Composable
private fun EpisodeMenu(vm: AppViewModel, series: Series, info: SeriesInfo, e: com.razhalpox.iptvtablette.data.Episode, title: String, onDismiss: () -> Unit) {
    val seen = vm.isSeen("ep:${e.id}")
    // Les épisodes spéciaux (saison 0) ne comptent pas parmi « ceux d'avant »
    val before = remember(info, e.id) {
        val all = info.seasons.toSortedMap().filterKeys { it > 0 || e.season == 0 }.values.flatten()
        all.take(all.indexOfFirst { it.id == e.id } + 1)
    }
    val season = info.seasons[e.season].orEmpty()
    val seasonSeen = season.all { vm.isSeen("ep:${it.id}") }
    fun mark(list: List<com.razhalpox.iptvtablette.data.Episode>, on: Boolean) {
        onDismiss()
        vm.setEpisodesSeen(series, info, list, on)
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ActionRow(
                    if (seen) Icons.Filled.RadioButtonUnchecked else Icons.Filled.CheckCircle, if (seen) "Marquer comme non vu" else "Marquer comme vu",
                    modifier = Modifier.initialFocus(),
                ) { mark(listOf(e), !seen) }
                if (before.size > 1 && before.any { !vm.isSeen("ep:${it.id}") }) {
                    ActionRow(Icons.Filled.DoneAll, "Tout marquer jusqu'à celui-ci", state = plural(before.size, "épisode")) { mark(before, true) }
                }
                if (season.size > 1) ActionRow(
                    if (seasonSeen) Icons.Filled.RadioButtonUnchecked else Icons.Filled.DoneAll,
                    if (seasonSeen) "Marquer toute la saison comme non vue" else "Marquer toute la saison comme vue",
                    state = seasonLabel(e.season) + " · " + plural(season.size, "épisode"),
                ) { mark(season, !seasonSeen) }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Un épisode de la liste : image, numéro et titre, durée, reprise, résumé ; à droite, la coche « vu ». */
@Composable
private fun EpisodeRow(vm: AppViewModel, series: Series, info: SeriesInfo, e: com.razhalpox.iptvtablette.data.Episode, modifier: Modifier = Modifier) {
    val phone = LocalIsPhone.current
    val from = FROM_EPISODE + e.id
    val resume = vm.resumeOf("ep:${e.id}")
    val seen = vm.isSeen("ep:${e.id}")
    var menu by remember { mutableStateOf(false) }
    val play = { vm.playEpisode(series, e, from) }
    // Le nom de la série et « S01E03 », souvent répétés dans le titre par le fournisseur, prenaient toute la place
    val title = remember(e.id, e.title) { com.razhalpox.iptvtablette.data.Tmdb.episodeTitle(e.title, series.name) }
    val label = if (title.isEmpty()) "Épisode ${e.number}" else "${e.number}. $title"
    if (menu) EpisodeMenu(vm, series, info, e, label) { menu = false }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .returnFocus(vm, from)
                    .clip(RoundedCornerShape(10.dp))
                    .okPress(play) { menu = true }
                    .combinedClickable(onClick = play, onLongClick = { menu = true })
                    .padding(horizontal = if (phone) 0.dp else 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val thumbShape = RoundedCornerShape(12.dp)
                Box(
                    Modifier
                        .width(if (phone) 140.dp else 210.dp)
                        .aspectRatio(16f / 9f)
                        .clip(thumbShape)
                        .background(Surface2)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), thumbShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!e.image.isNullOrBlank()) {
                        // Déjà vu : l'image s'éteint un peu, le prochain à voir ressort
                        AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(if (seen) 0.45f else 1f))
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(if (phone) 30.dp else 36.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (phone) 20.dp else 24.dp)) }
                }
                Spacer(Modifier.width(if (phone) 12.dp else 20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        fontSize = if (phone) 15.sp else 18.sp, lineHeight = if (phone) 20.sp else 24.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = if (phone) 2 else 1, overflow = TextOverflow.Ellipsis, color = if (seen) TextDim else Color.White,
                    )
                    if (e.duration.isNotBlank()) Text(e.duration, color = Color(0xFFC9D1DC), fontSize = if (phone) 13.sp else 14.sp)
                    if (resume > 0) Text("Reprendre à ${formatDuration(resume)}", color = AccentBright, fontSize = if (phone) 13.sp else 14.sp)
                    if (!phone && e.plot.isNotBlank()) {
                        Text(e.plot, color = Color(0xFFC9D1DC), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            SeenCheck(seen, "l'épisode ${e.number}", false) { vm.setEpisodesSeen(series, info, listOf(e), !seen) }
        }
        HorizontalDivider(color = Separator)
    }
}

/** Épisodes impossibles à charger (serveur en panne, réseau coupé) : un bouton pour réessayer sans quitter la fiche. */
@Composable
private fun EpisodesFailed(modifier: Modifier = Modifier, onRetry: () -> Unit) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Impossible de charger les épisodes.", color = Color(0xFFFF8A8A), fontSize = 16.sp)
        PrimaryButton("Réessayer", onRetry, modifier, icon = Icons.Filled.Replay, height = 50.dp)
    }
}

/** Résumé coupé à [lines] lignes : un appui dessus l'ouvre en entier. */
@Composable
private fun PlotText(
    text: String,
    lines: Int,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    Text(
        text, fontSize = fontSize, lineHeight = lineHeight, color = Color(0xFFE6EBF2), style = onImage(),
        maxLines = if (open) Int.MAX_VALUE else lines, overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!open) cut = it.hasVisualOverflow },
        modifier = modifier.then(if (cut || open) Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = !open } else Modifier),
    )
}

/** Fiche d'une série sur téléphone : tout dans une seule liste qui défile (affiche, infos, saisons, épisodes). */
@Composable
private fun SeriesDetailPhone(
    vm: AppViewModel,
    series: Series,
    info: SeriesInfo?,
    failed: Boolean,
    onRetry: () -> Unit,
    extra: com.razhalpox.iptvtablette.data.TmdbDetails?,
    fav: Boolean,
    seen: Boolean,
    seasonIdx: Int,
    onSeason: (Int) -> Unit,
    resumeTarget: AppViewModel.ResumeTarget?,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    Box(Modifier.fillMaxSize()) {
        Backdrop(info?.backdrop ?: extra?.backdrop ?: series.cover)
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DetailHeader { vm.back() }
                    Row(verticalAlignment = Alignment.Top) {
                        GlowPoster(info?.cover ?: series.cover, series.name, Modifier.width(130.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(series.name, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            info?.let { i ->
                                val meta = metaLine(yearOf(i.releaseDate), i.genre, "", ratingBadge(i.rating))
                                if (meta.isNotBlank()) Text(meta, color = AccentBright, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, style = onImage())
                            }
                        }
                    }
                    // Reprendre + étoile, puis les deux autres boutons côte à côte (ils prenaient quatre lignes)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val t = resumeTarget
                        if (t != null) PrimaryButton(
                            t.label, { vm.playEpisode(series, t.episode, "resume") },
                            icon = Icons.Filled.PlayArrow, height = 50.dp, modifier = Modifier.weight(1f),
                        ) else Spacer(Modifier.weight(1f))
                        SeenCheck(seen, "toute la série", true, Modifier.padding(start = 4.dp)) { vm.setSeriesSeen(series, !seen) }
                        IconButton(onClick = { vm.toggleFavorite(series.key) }, modifier = Modifier.size(52.dp)) {
                            Icon(
                                if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = if (fav) "Retirer des favoris" else "Ajouter aux favoris",
                                tint = if (fav) Gold else Color.White, modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    if (extra != null) androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        extra?.trailerKey?.let { k ->
                            val ctx = androidx.compose.ui.platform.LocalContext.current
                            GhostButton("Bande-annonce", { openTrailer(ctx, k) }, icon = Icons.Filled.Movie, height = 44.dp)
                        }
                        GhostButton("Séries similaires", { vm.navigate(Screen.Similar(series = series)) }, icon = Icons.Filled.AutoAwesome, height = 44.dp)
                    }
                    val plot = info?.plot?.ifBlank { extra?.overview.orEmpty() } ?: extra?.overview.orEmpty()
                    if (plot.isNotBlank()) PlotText(plot, 5, 15.sp, 22.sp)
                    extra?.cast?.takeIf { it.isNotEmpty() }?.let { CastRow(vm, it, big = false) }
                }
            }
            val i = info
            when {
                failed -> item { EpisodesFailed(onRetry = onRetry) }
                i == null -> item { CircularProgressIndicator(color = Accent, modifier = Modifier.padding(16.dp)) }
                else -> {
                    val seasons = i.seasons.keys.toList()
                    if (seasons.isEmpty()) {
                        item { Text("Aucun épisode disponible.", color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp)) }
                    } else {
                        val idx = seasonIdx.coerceIn(0, seasons.lastIndex)
                        item { SeasonRow(seasons, idx, onSeason) }
                        items(i.seasons[seasons[idx]] ?: emptyList(), key = { it.id }) { e -> EpisodeRow(vm, series, i, e) }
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
private fun CastRow(vm: AppViewModel, cast: List<com.razhalpox.iptvtablette.data.CastMember>, big: Boolean) {
    Column(Modifier.padding(top = 6.dp)) {
        Text("Casting", color = Color.White, fontSize = if (big) 20.sp else 17.sp, fontWeight = FontWeight.SemiBold)
        PeopleRow(vm, cast, "cast", big)
    }
}
