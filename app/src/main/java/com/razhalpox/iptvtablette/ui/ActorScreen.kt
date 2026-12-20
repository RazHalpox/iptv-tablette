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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.CastMember
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.Series

/** Films et séries de ta playlist dans lesquels a joué un acteur (appui sur sa photo dans une fiche). */
@Composable
fun ActorScreen(vm: AppViewModel, person: CastMember) {
    // null = recherche en cours ; Pair vide = rien trouvé ; échec réseau = Pair de listes vides aussi
    val works by produceState<Pair<List<Movie>, List<Series>>?>(null, person.id, vm.catalog) {
        value = vm.actorWorks(person) ?: (emptyList<Movie>() to emptyList())
    }
    val phone = LocalIsPhone.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            val size = if (phone) 64.dp else 88.dp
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
            Column {
                Text(person.name, fontSize = if (phone) 24.sp else 32.sp, fontWeight = FontWeight.Bold)
                val w = works
                Text(
                    when {
                        w == null -> "Recherche dans ta playlist…"
                        w.first.isEmpty() && w.second.isEmpty() -> "Aucun de ses films ou séries n'est dans ta playlist."
                        else -> listOfNotNull(
                            w.first.size.takeIf { it > 0 }?.let { "$it film" + if (it > 1) "s" else "" },
                            w.second.size.takeIf { it > 0 }?.let { "$it série" + if (it > 1) "s" else "" },
                        ).joinToString(" · ") + " dans ta playlist"
                    },
                    color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        val w = works
        if (w == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            return
        }
        if (w.first.isEmpty() && w.second.isEmpty()) return
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (phone) 110.dp else 150.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (w.first.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Films", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                items(w.first, key = { "m" + it.key }) { m ->
                    PosterCard(m.name, m.poster, vm.isFavorite(m.key), { vm.navigate(Screen.MovieDetail(m)) })
                }
            }
            if (w.second.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Séries", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
                items(w.second, key = { "s" + it.key }) { s ->
                    PosterCard(s.name, s.cover, vm.isFavorite(s.key), { vm.navigate(Screen.SeriesDetail(s)) })
                }
            }
        }
    }
}
