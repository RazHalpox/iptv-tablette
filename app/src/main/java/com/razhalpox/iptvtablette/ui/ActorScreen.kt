package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.CastMember
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.Series
import com.razhalpox.iptvtablette.data.Tmdb

private typealias Works = Pair<List<Movie>, List<Series>>

/** Films et séries de ta playlist dans lesquels a joué un acteur (appui sur sa photo dans une fiche). */
@Composable
fun ActorScreen(vm: AppViewModel, person: CastMember) {
    val size = if (LocalIsPhone.current) 64.dp else 88.dp
    WorksPage(
        vm, "actor/${person.id}", person.name,
        load = { vm.actorWorks(person) },
        subtitle = { w ->
            if (w.first.isEmpty() && w.second.isEmpty()) "Aucun de ses films ou séries n'est dans ta playlist."
            else listOfNotNull(
                w.first.size.takeIf { it > 0 }?.let { plural(it, "film") },
                w.second.size.takeIf { it > 0 }?.let { plural(it, "série") },
            ).joinToString(" · ") + " dans ta playlist"
        },
        photo = {
            Box(Modifier.size(size).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                Text(
                    person.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) },
                    color = TextDim, fontSize = (size.value / 3).sp, fontWeight = FontWeight.Bold,
                )
                if (person.photo != null) {
                    AsyncImage(model = person.photo, contentDescription = person.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(16.dp))
        },
    )
}

/** Films ou séries de ta playlist qui ressemblent à celui ou celle de la fiche (recommandations TMDB). */
@Composable
fun SimilarScreen(vm: AppViewModel, movie: Movie?, series: Series?) {
    val name = Tmdb.displayTitle(movie?.name ?: series?.name.orEmpty())
    WorksPage(
        vm, "similar/${movie?.key ?: series?.key}", if (series != null) "Séries similaires" else "Films similaires",
        load = { vm.similarTo(movie, series) },
        subtitle = { w ->
            val n = w.first.size + w.second.size
            if (n == 0) "Rien de semblable à « $name » dans ta playlist." else "$n dans ta playlist, dans le genre de « $name »"
        },
    )
}

/** Page commune : titre, nombre de résultats, puis la grille d'affiches. Déjà ouverte, elle se réaffiche aussitôt. */
@Composable
private fun WorksPage(
    vm: AppViewModel,
    cacheKey: String,
    title: String,
    load: suspend () -> Works?,
    subtitle: (Works) -> String,
    photo: @Composable () -> Unit = {},
) {
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val works by produceState(vm.cachedWorks(cacheKey), cacheKey, attempt) {
        failed = false
        if (value != null) return@produceState
        val w = load()
        if (w == null) failed = true else { vm.rememberWorks(cacheKey, w); value = w }
    }
    val phone = LocalIsPhone.current
    val main = remember { FocusRequester() }
    ScreenFocus(vm, main, ready = works != null || failed)
    val w = works
    val nothing = w != null && w.first.isEmpty() && w.second.isEmpty()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(modifier = Modifier.then(if (nothing) Modifier.focusRequester(main) else Modifier).focusRing(100.dp), onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            photo()
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = if (phone) 24.sp else 32.sp, lineHeight = if (phone) 30.sp else 40.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        failed -> "Recherche impossible pour le moment."
                        w == null -> "Recherche dans ta playlist…"
                        else -> subtitle(w)
                    },
                    color = TextDim, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        when {
            failed -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("TMDB ne répond pas. Vérifie ta connexion, puis réessaie.", color = TextDim, fontSize = 16.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                PrimaryButton("Réessayer", { attempt++ }, Modifier.focusRequester(main), icon = Icons.Filled.Refresh)
            }
            w == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            !nothing -> WorksGrid(vm, w, phone, main)
        }
    }
}

/** Grille d'affiches : films puis séries, avec un titre pour chaque groupe quand il y a les deux. */
@Composable
private fun WorksGrid(vm: AppViewModel, w: Works, phone: Boolean, firstFocus: FocusRequester) {
    val both = w.first.isNotEmpty() && w.second.isNotEmpty()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (phone) 110.dp else 150.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (both) item(span = { GridItemSpan(maxLineSpan) }) { GroupTitle("Films") }
        itemsIndexed(w.first, key = { _, m -> "m" + m.key }) { i, m ->
            val from = "wm/" + m.key
            PosterCard(
                m.name, m.poster, vm.isFavorite(m.key), { vm.navigate(Screen.MovieDetail(m), from) },
                (if (i == 0) Modifier.focusRequester(firstFocus) else Modifier).returnFocus(vm, from),
            )
        }
        if (both) item(span = { GridItemSpan(maxLineSpan) }) { GroupTitle("Séries") }
        itemsIndexed(w.second, key = { _, s -> "s" + s.key }) { i, s ->
            val from = "ws/" + s.key
            PosterCard(
                s.name, s.cover, vm.isFavorite(s.key), { vm.navigate(Screen.SeriesDetail(s), from) },
                (if (i == 0 && !both) Modifier.focusRequester(firstFocus) else Modifier).returnFocus(vm, from),
            )
        }
    }
}

@Composable
private fun GroupTitle(text: String) =
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
