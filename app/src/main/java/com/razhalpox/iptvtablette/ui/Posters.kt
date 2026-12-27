package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HistoryToggleOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.CastMember
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.Series
import com.razhalpox.iptvtablette.data.Watched

// ======================= Affiches de la playlist et photos d'acteurs =======================

/**
 * Affiche d'un film de la playlist : un appui ouvre sa fiche, un appui long propose « favori » et « vu ».
 * [from] : où ramener la sélection au retour (voir returnFocus) ; [star] : montrer l'étoile des favoris ; [watched] : dans
 * l'historique, quand il a été regardé ; [onOpen] : juste avant d'ouvrir la fiche.
 */
@Composable
fun MoviePoster(
    vm: AppViewModel,
    movie: Movie,
    from: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    image: String? = movie.poster,
    star: Boolean = true,
    watched: Watched? = null,
    onOpen: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    PosterCard(
        movie.name, image, star && vm.isFavorite(movie.key), { onOpen(); vm.navigate(Screen.MovieDetail(movie), from) }, modifier.returnFocus(vm, from),
        badge = badge, seen = vm.isSeen(movie.key), note = watched.note(), progress = if (watched != null) vm.progressOf(movie.key) else 0f, onLongClick = { menu = true },
    )
    if (menu) PosterMenu(
        movie.name, vm.isFavorite(movie.key), vm.isSeen(movie.key), "Marquer comme vu", "Marquer comme non vu",
        { vm.toggleFavorite(movie.key) }, { vm.setMovieSeen(movie, it) }, watched?.let { w -> { vm.forgetWatched(w.key) } },
    ) { menu = false }
}

/** Même chose pour une série ; « vue » concerne tous ses épisodes. */
@Composable
fun SeriesPoster(
    vm: AppViewModel,
    series: Series,
    from: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    image: String? = series.cover,
    star: Boolean = true,
    watched: Watched? = null,
    onOpen: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    PosterCard(
        series.name, image, star && vm.isFavorite(series.key), { onOpen(); vm.navigate(Screen.SeriesDetail(series), from) }, modifier.returnFocus(vm, from),
        badge = badge, seen = vm.isSeen(series.key), note = watched.note(), onLongClick = { menu = true },
    )
    if (menu) PosterMenu(
        series.name, vm.isFavorite(series.key), vm.isSeen(series.key), "Marquer toute la série comme vue", "Marquer comme non vue",
        { vm.toggleFavorite(series.key) }, { vm.setSeriesSeen(series, it) }, watched?.let { w -> { vm.forgetWatched(w.key) } },
    ) { menu = false }
}

/** « S2 É7 · Hier », « Mar. 23 déc. » ; vide hors de l'historique. */
private fun Watched?.note(): String = if (this == null) "" else listOf(episode, pastDay(time)).filter { it.isNotEmpty() }.joinToString(" · ")

/** « ★ 7.4 », null sans note. */
fun ratingBadge(rating: String): String? = ratingValue(rating)?.let { "★ " + if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(it) }

/** Appui long sur une affiche : favori et « vu », sans ouvrir la fiche ; [onForget], dans l'historique : l'en retirer. */
@Composable
private fun PosterMenu(
    title: String, favorite: Boolean, seen: Boolean, markSeen: String, unmark: String,
    onFavorite: () -> Unit, onSeen: (Boolean) -> Unit, onForget: (() -> Unit)?, onDismiss: () -> Unit,
) = NxDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    text = {
        Column {
            ActionRow(
                if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder, if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                Gold, Modifier.initialFocus(),
            ) { onDismiss(); onFavorite() }
            ActionRow(if (seen) Icons.Filled.RadioButtonUnchecked else Icons.Filled.CheckCircle, if (seen) unmark else markSeen) { onDismiss(); onSeen(!seen) }
            if (onForget != null) ActionRow(Icons.Filled.HistoryToggleOff, "Retirer de l'historique") { onDismiss(); onForget() }
        }
    },
    confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
)

/** Photo ronde d'un acteur, ou ses initiales. */
@Composable
fun PersonPhoto(person: CastMember, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Surface2).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            person.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) },
            color = TextDim, fontSize = (size.value / 3).sp, fontWeight = FontWeight.Bold,
        )
        if (person.photo != null) AsyncImage(model = person.photo, contentDescription = person.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** Acteurs en photo : un appui ouvre leurs films et séries disponibles dans la playlist. [row] : nom de la rangée, pour le retour de la sélection. */
@Composable
fun PeopleRow(vm: AppViewModel, people: List<CastMember>, row: String, big: Boolean, padding: PaddingValues = PaddingValues(vertical = 8.dp), onOpen: () -> Unit = {}) {
    val photo = if (big) 96.dp else 64.dp
    LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(if (big) 18.dp else 12.dp)) {
        items(people) { c ->
            val from = "$row/${c.id}"
            Column(
                Modifier
                    .width(photo + 18.dp)
                    .returnFocus(vm, from)
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (c.id > 0) Modifier.clickable { onOpen(); vm.navigate(Screen.Actor(c), from) } else Modifier)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PersonPhoto(c, photo)
                Text(
                    c.name, color = Color.White, fontSize = if (big) 14.sp else 12.sp, maxLines = 2, lineHeight = 17.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                )
                if (big && c.character.isNotBlank()) {
                    Text(c.character, color = TextDim, fontSize = 12.sp, maxLines = 2, lineHeight = 15.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
