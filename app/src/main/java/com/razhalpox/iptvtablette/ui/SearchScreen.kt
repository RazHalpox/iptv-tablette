package com.razhalpox.iptvtablette.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.CastMember
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.Series
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Ce qu'on cherche : toute la playlist (rubrique Recherche), ou seulement les films ou les séries (loupe de ces rubriques). */
enum class SearchScope(val everything: String, val hint: String, val shortHint: String, val spoken: String) {
    ALL("Tout", "Chercher une chaîne, un film, une série, un acteur…", "Chaîne, film, série, acteur…", "Quelle chaîne, quel film, quelle série, quel acteur ?"),
    MOVIES("Tous les films", "Chercher un film ou un acteur…", "Film ou acteur…", "Quel film, quel acteur ?"),
    SERIES("Toutes les séries", "Chercher une série ou un acteur…", "Série ou acteur…", "Quelle série, quel acteur ?"),
}

/** Recherche limitée à la catégorie ouverte ([on]), ou étendue à toute la rubrique. */
class WithinCategory(val category: CategoryScope, val on: Boolean, val limit: (Boolean) -> Unit)

/** Rubrique Recherche. */
@Composable
fun SearchScreen(vm: AppViewModel) {
    // Boîtier TV : en ouvrant la rubrique, la sélection va dans le champ de recherche
    val field = remember { FocusRequester() }
    FocusContentOnOk(vm, field)
    SearchPane(vm, SearchScope.ALL, field)
}

/** Réponse à une recherche ; [people] arrive un peu après le reste (TMDB). [category] : cherché dans cette catégorie seulement. */
private class Found(val query: String, val category: CategoryScope?, val results: SearchResults, val people: PeopleResults?, val complete: Boolean) {
    /** « dans « Action » », « dans ta playlist ». */
    val where: String get() = category?.let { "dans « ${it.name} »" } ?: "dans ta playlist"
}

/**
 * Recherche par titre ou par nom d'acteur. [field] : le champ de texte, pour y placer la sélection.
 * [within] : la catégorie d'où l'on vient. [onClose] : recherche ouverte par-dessus une rubrique ; elle a un bouton pour
 * revenir, et son clavier s'ouvre tout de suite.
 */
@Composable
fun SearchPane(
    vm: AppViewModel, scope: SearchScope, field: FocusRequester, modifier: Modifier = Modifier, within: WithinCategory? = null, onClose: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val category = within?.takeIf { it.on }?.category
    // Déjà cherché (retour d'une fiche, autre catégorie) : pas de fin de frappe à attendre
    val last = remember { arrayOf(query.trim()) }
    val typeNow = remember { onClose != null && query.isEmpty() }
    LaunchedEffect(Unit) { if (typeNow) field.requestWhenReady() }
    var found by remember { mutableStateOf<Found?>(null) }
    // (recherche dans Favoris : un titre qu'on en retire doit disparaître aussitôt)
    LaunchedEffect(query, category, if (category?.id == CAT_FAV) vm.favorites else null, vm.catalog, vm.parentalUnlocked, vm.catLocked, vm.parentalPin, vm.channelPrefs) {
        val q = query.trim()
        val typing = q != last[0]
        last[0] = q
        if (typing) delay(300)
        if (q.length < 2) { found = null; return@LaunchedEffect }
        val all = vm.search(q)
        val r = if (category != null) vm.searchIn(category, q) else all
        val titles = all.movies.isNotEmpty() || all.series.isNotEmpty()
        // De retour d'une fiche, les acteurs sont déjà en mémoire : tout revient d'un coup, et la liste au même endroit
        val back = if (typing) null else withTimeoutOrNull(800) { Found(q, category, r, vm.searchPeople(q, titles, category), complete = true) }
        if (back != null) { found = back; return@LaunchedEffect }
        // Même nom, une lettre de plus : l'acteur déjà trouvé reste affiché en attendant la nouvelle réponse
        val before = found?.takeIf { it.category == category && (q.startsWith(it.query, true) || it.query.startsWith(q, true)) }?.people
        found = Found(q, category, r, before, complete = false)
        delay(250)
        found = Found(q, category, r, vm.searchPeople(q, titles, category), complete = true)
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val isTv = LocalIsTv.current
    val phone = LocalIsPhone.current
    val coroutines = rememberCoroutineScope()
    // À la télécommande, on descend du champ sur le premier résultat (et pas sur celui du milieu, juste en dessous)
    val first = remember { FocusRequester() }
    val toResults = {
        val there = try { first.requestFocus() } catch (_: IllegalStateException) { false }
        if (!there) focusManager.moveFocus(FocusDirection.Down)
    }
    // Rien dans la catégorie : le bouton pour chercher partout disparaît une fois utilisé, la sélection revient au champ
    val widen = within?.takeIf { it.on }?.let { w -> { w.limit(false); if (isTv) coroutines.launch { field.requestWhenReady() }; Unit } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp // téléphone, tablette tenue debout : le choix de la catégorie passe sous le champ
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onClose != null) IconButton(modifier = Modifier.padding(start = 8.dp).focusRing(100.dp), onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Fermer la recherche")
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text(if (phone || within != null) scope.shortHint else scope.hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(modifier = Modifier.focusRing(100.dp), onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search).tvKeyboard(),
                    // Touche « loupe » du clavier : le clavier se ferme et laisse voir les résultats
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        if (isTv) toResults() else focusManager.clearFocus()
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (onClose != null) 6.dp else 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
                        .focusRequester(field)
                        .okShowsKeyboard(openNow = typeNow, onDown = { toResults() }),
                )
                if (within != null && !narrow) ScopeChips(within, scope.everything, Modifier.padding(end = 16.dp).widthIn(max = 380.dp))
                VoiceButton(vm, scope.spoken) { query = it }
            }
            if (within != null && narrow) ScopeChips(within, scope.everything, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            val f = found
            when {
                query.trim().length < 2 && vm.searches.isNotEmpty() -> Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("Dernières recherches", color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        vm.searches.forEach { q -> NxChip(q, { query = q }) }
                        NxChip("Effacer", { vm.clearSearches() }, outlinedAccent = true)
                    }
                }
                query.trim().length < 2 -> EmptyMessage("Tape au moins 2 lettres.")
                f == null -> EmptyMessage("Recherche…")
                else -> {
                    val used = { vm.rememberSearch(query) }
                    when (scope) {
                        SearchScope.ALL -> AllResults(vm, f, first, used)
                        SearchScope.MOVIES -> GridResults(vm, f, f.results.movies, f.people?.movies.orEmpty(), "Films", "Aucun film", scope.everything, widen, first, used) { m, from, mod -> MoviePoster(vm, m, from, mod, badge = ratingBadge(m.rating), onOpen = used) }
                        SearchScope.SERIES -> GridResults(vm, f, f.results.series, f.people?.series.orEmpty(), "Séries", "Aucune série", scope.everything, widen, first, used) { s, from, mod -> SeriesPoster(vm, s, from, mod, badge = ratingBadge(s.rating), onOpen = used) }
                    }
                }
            }
        }
    }
}

/** Où chercher : dans la catégorie d'où l'on vient, ou dans toute la rubrique. */
@Composable
private fun ScopeChips(within: WithinCategory, everything: String, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Un nom de catégorie très long se coupe ; l'autre choix reste entier
        NxChip(within.category.name, { within.limit(true) }, Modifier.weight(1f, fill = false), filled = within.on)
        NxChip(everything, { within.limit(false) }, filled = !within.on)
    }
}

/** Micro, si l'appareil sait reconnaître la parole. */
@Composable
private fun VoiceButton(vm: AppViewModel, prompt: String, onHeard: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val speech = remember {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, prompt)
    }
    val canSpeak = remember { speech.resolveActivity(context.packageManager) != null }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onHeard)
    }
    if (canSpeak) IconButton(
        modifier = Modifier.padding(end = 14.dp).focusRing(100.dp),
        onClick = { vm.leaving = true; try { listen.launch(speech) } catch (_: android.content.ActivityNotFoundException) { vm.leaving = false } },
    ) { Icon(Icons.Filled.Mic, contentDescription = "Chercher à la voix", tint = AccentBright, modifier = Modifier.size(28.dp)) }
}

/** La recherche s'arrête à 100 résultats par rubrique : « 100+ » dit qu'il y en a d'autres. */
private fun count(n: Int) = if (n >= 100) "100+" else n.toString()

/** Aucune réponse ; [widen] : chercher aussi hors de la catégorie. */
@Composable
private fun NothingFound(f: Found, everything: String = "", widen: (() -> Unit)? = null) {
    if (!f.complete) EmptyMessage("Recherche…")
    else if (widen == null) EmptyMessage("Aucun résultat pour « ${f.query} ».")
    else Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Aucun résultat pour « ${f.query} » ${f.where}.", color = TextDim, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
        WidenButton(everything, widen)
    }
}

@Composable
private fun WidenButton(everything: String, widen: () -> Unit, modifier: Modifier = Modifier) =
    GhostButton("Chercher dans ${everything.replaceFirstChar { it.lowercase() }}", widen, modifier.padding(vertical = 16.dp), icon = Icons.Filled.Search, accent = true, height = 50.dp)

/** À côté de la photo de la personne trouvée : « Films avec Tom Cruise (34) », « Films de » pour un cinéaste, ou « Aucun film avec… ». */
@Composable
private fun WorksTitle(kind: String, person: CastMember, end: String, found: Boolean = true) = Row(
    Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically,
) {
    PersonPhoto(person, 48.dp)
    Spacer(Modifier.width(14.dp))
    Text(
        "$kind ${if (person.directs) "de" else "avec"} ${person.name} $end",
        fontSize = if (found) 20.sp else 17.sp, lineHeight = 26.sp, fontWeight = if (found) FontWeight.Bold else FontWeight.Normal, color = if (found) TextMain else TextDim,
    )
}

/** D'autres personnes répondent à ce nom, ou on ne sait pas laquelle est cherchée : leurs photos ouvrent leur page. */
private val PeopleResults.others: Boolean get() = people.size > 1 || best == null

/** Photos des acteurs trouvés ; un appui ouvre leur page. */
@Composable
private fun PeopleSection(vm: AppViewModel, p: PeopleResults, onUsed: () -> Unit) = Column {
    SectionTitle("Acteurs")
    PeopleRow(vm, p.people, "rp", big = !LocalIsPhone.current, PaddingValues(horizontal = 16.dp, vertical = 8.dp), onUsed)
}

/** Celui des résultats qui reçoit la sélection en descendant du champ : le premier de la première rangée. */
private fun Modifier.firstResult(first: FocusRequester, on: Boolean) = if (on) focusRequester(first) else this

/** Rubrique Recherche : une rangée par sorte de résultat. [first] : voir [firstResult]. */
@Composable
private fun AllResults(vm: AppViewModel, f: Found, first: FocusRequester, onUsed: () -> Unit) {
    val r = f.results
    val p = f.people
    var chMenu by remember { mutableStateOf<Channel?>(null) }
    chMenu?.let { ChannelActionsDialog(vm, it) { chMenu = null } }
    if (p == null && r.channels.isEmpty() && r.movies.isEmpty() && r.series.isEmpty()) {
        NothingFound(f)
        return
    }
    val works = p != null && (p.movies.isNotEmpty() || p.series.isNotEmpty())
    val worksFirst = works && p?.sure == true
    val channelsFirst = !worksFirst && r.channels.isNotEmpty()
    val moviesFirst = !worksFirst && r.channels.isEmpty() && r.movies.isNotEmpty()
    val seriesFirst = !worksFirst && r.channels.isEmpty() && r.movies.isEmpty() && r.series.isNotEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        // Toujours là, même vide : un acteur trouvé après coup pousse la liste au lieu d'apparaître au-dessus de l'écran
        item(key = "acteur") { Box(Modifier.heightIn(min = 1.dp)) { if (p?.sure == true) WorksRows(vm, p, first, worksFirst, onUsed) } }
        if (r.channels.isNotEmpty()) {
            item(key = "chaines") { SectionTitle("Chaînes (${count(r.channels.size)})") }
            itemsIndexed(r.channels, key = { i, _ -> "c$i" }) { index, ch ->
                val from = FROM_LIVE + ch.key
                ChannelRow(vm, ch, Modifier.firstResult(first, index == 0 && channelsFirst).returnFocus(vm, from), onLongClick = { chMenu = ch }) { onUsed(); vm.playChannel(r.channels, index, from) }
            }
        }
        if (r.movies.isNotEmpty()) item(key = "films") {
            Column {
                SectionTitle("Films (${count(r.movies.size)})")
                MoviesRow(vm, r.movies, "rm/", first, moviesFirst, onUsed)
            }
        }
        if (r.series.isNotEmpty()) item(key = "series") {
            Column {
                SectionTitle("Séries (${count(r.series.size)})")
                SeriesRow(vm, r.series, "rs/", first, seriesFirst, onUsed)
            }
        }
        if (p != null) {
            if (!p.sure) item(key = "avec") { WorksRows(vm, p, first, works && !channelsFirst && !moviesFirst && !seriesFirst, onUsed) }
            if (p.others) item(key = "acteurs") { PeopleSection(vm, p, onUsed) }
        }
    }
}

@Composable
private fun MoviesRow(vm: AppViewModel, movies: List<Movie>, row: String, first: FocusRequester, lead: Boolean, onUsed: () -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
    itemsIndexed(movies) { i, m -> MoviePoster(vm, m, row + m.key, Modifier.firstResult(first, i == 0 && lead).width(150.dp), onOpen = onUsed) }
}

@Composable
private fun SeriesRow(vm: AppViewModel, series: List<Series>, row: String, first: FocusRequester, lead: Boolean, onUsed: () -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
    itemsIndexed(series) { i, s -> SeriesPoster(vm, s, row + s.key, Modifier.firstResult(first, i == 0 && lead).width(150.dp), onOpen = onUsed) }
}

/** Les films et les séries de l'acteur trouvé. [lead] : ils sont en tête des résultats. */
@Composable
private fun WorksRows(vm: AppViewModel, p: PeopleResults, first: FocusRequester, lead: Boolean, onUsed: () -> Unit) {
    val who = p.best ?: return
    Column {
        if (p.movies.isEmpty() && p.series.isEmpty()) WorksTitle("Aucun film ni série", who, "dans ta playlist.", found = false)
        if (p.movies.isNotEmpty()) {
            WorksTitle("Films", who, "(${p.movies.size})")
            MoviesRow(vm, p.movies, "pm/", first, lead, onUsed)
        }
        if (p.series.isNotEmpty()) {
            WorksTitle("Séries", who, "(${p.series.size})")
            SeriesRow(vm, p.series, "ps/", first, lead && p.movies.isEmpty(), onUsed)
        }
    }
}

/**
 * Recherche dans une seule rubrique : grille d'affiches. [titles] : ceux dont le titre correspond ; [works] : ceux de
 * l'acteur trouvé. [kind], [none], [everything] : « Films », « Aucun film », « Tous les films ». [widen] : chercher aussi
 * hors de la catégorie.
 */
@Composable
private fun <T> GridResults(
    vm: AppViewModel, f: Found, titles: List<T>, works: List<T>, kind: String, none: String, everything: String, widen: (() -> Unit)?, first: FocusRequester, onUsed: () -> Unit,
    poster: @Composable (T, String, Modifier) -> Unit,
) {
    val p = f.people
    if (p == null && titles.isEmpty()) {
        NothingFound(f, everything, widen)
        return
    }
    val worksFirst = works.isNotEmpty() && (p?.sure == true || titles.isEmpty())
    fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }
    fun LazyGridScope.works() {
        val who = p?.best?.takeIf { works.isNotEmpty() } ?: return
        wide("avec") { WorksTitle(kind, who, "(${works.size})") }
        items(works.size, key = { "w$it" }) { poster(works[it], "pg$it/", Modifier.firstResult(first, it == 0 && worksFirst)) }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (LocalIsPhone.current) 120.dp else 168.dp),
        contentPadding = PaddingValues(start = 10.dp, end = 12.dp, bottom = 16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Toujours là, même vide : un acteur trouvé après coup pousse la grille au lieu d'apparaître au-dessus de l'écran
        wide("haut") {
            Box(Modifier.heightIn(min = 1.dp)) {
                if (titles.isEmpty() && works.isEmpty()) Column {
                    val who = p?.best
                    if (who != null) WorksTitle(none, who, f.where + ".", found = false)
                    else Text("Aucun titre ne correspond ${f.where}.", color = TextDim, fontSize = 17.sp, modifier = Modifier.padding(16.dp))
                    if (widen != null) WidenButton(everything, widen, Modifier.padding(start = 16.dp))
                }
            }
        }
        if (p?.sure == true) works()
        if (titles.isNotEmpty()) {
            if (works.isNotEmpty()) wide("titres") { SectionTitle("Dans le titre (${count(titles.size)})") }
            items(titles.size, key = { "t$it" }) { poster(titles[it], "tg$it/", Modifier.firstResult(first, it == 0 && !worksFirst)) }
        }
        if (p != null && !p.sure) works()
        if (p != null && p.others) wide("acteurs") { PeopleSection(vm, p, onUsed) }
    }
}
