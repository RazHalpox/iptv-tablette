package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val KEEP_HINT = "Astuce : tape « FR » dans le filtre puis « Garder uniquement ces résultats » pour ne garder que le français. " +
    "Tu peux aussi masquer ou afficher chaque catégorie une par une. Tout se modifie plus tard dans « Organiser »."

/**
 * Après l'ajout d'une playlist : ce qu'elle contient, puis le tri des catégories TV, films et séries,
 * l'un après l'autre (on garde ce qu'on veut, on masque le reste).
 */
@Composable
fun SortWizard(vm: AppViewModel) {
    val cat = vm.catalog ?: return
    val hasLive = cat.channels.isNotEmpty()
    val hasMovies = cat.movies.isNotEmpty()
    val hasSeries = cat.series.isNotEmpty()
    fun after(step: Int): Int = when {
        step < 2 && hasLive -> 2
        step < 3 && hasMovies -> 3
        step < 4 && hasSeries -> 4
        else -> 0
    }
    // nombre d'étapes réellement proposées, pour « 1/3 »
    val steps = listOf(hasLive, hasMovies, hasSeries).count { it }
    fun pos(step: Int) = listOf(2 to hasLive, 3 to hasMovies, 4 to hasSeries).filter { it.second }.indexOfFirst { it.first == step } + 1
    fun isLast(step: Int) = after(step) == 0

    when (vm.sortWizard) {
        1 -> AlertDialog(
            onDismissRequest = { vm.sortWizard = 0 },
            title = { Text("Playlist chargée !", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatLine(Icons.Filled.LiveTv, count(cat.channels.size, "chaîne"), plural(cat.liveCategories.size, "groupe"))
                    StatLine(Icons.Filled.Movie, count(cat.movies.size, "film"), plural(cat.movieCategories.size, "catégorie"))
                    StatLine(Icons.Filled.Tv, count(cat.series.size, "série"), plural(cat.seriesCategories.size, "catégorie"))
                    Text(
                        "Ta playlist contient sûrement des groupes qui ne t'intéressent pas (autres pays, autres langues…). " +
                            "Fais le tri maintenant : tu choisis ce que tu gardes pour la TV, puis les films, puis les séries.",
                        fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { vm.sortWizard = after(1) }, modifier = Modifier.initialFocus().focusRing(24.dp)) { Text("Trier maintenant") }
            },
            dismissButton = {
                TextButton(onClick = { vm.sortWizard = 0 }, modifier = Modifier.focusRing(20.dp)) { Text("Plus tard") }
            },
        )
        2 -> CategoryEditor(
            vm, TYPE_LIVE, "TV en direct (${pos(2)}/$steps)", { vm.channelCount(it) },
            doneLabel = if (isLast(2)) "Terminé" else "Suivant", hint = KEEP_HINT,
        ) { vm.sortWizard = after(2); if (vm.liveCategories().none { it.id == vm.liveCategory }) vm.saveLiveCategory(CAT_ALL) }
        3 -> CategoryEditor(
            vm, TYPE_MOVIE, "Films (${pos(3)}/$steps)", { vm.moviesFor(it).size },
            doneLabel = if (isLast(3)) "Terminé" else "Suivant", hint = KEEP_HINT,
        ) { vm.sortWizard = after(3) }
        4 -> CategoryEditor(
            vm, TYPE_SERIES, "Séries (${pos(4)}/$steps)", { vm.seriesFor(it).size },
            doneLabel = "Terminé", hint = KEEP_HINT,
        ) { vm.sortWizard = 0 }
    }
}

@Composable
private fun StatLine(icon: ImageVector, main: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = AccentBright, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Text(main, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(sub, fontSize = 14.sp, color = TextDim)
    }
}

/** « 12 345 films », « 1 film ». */
private fun count(n: Int, word: String) = fmt(n) + " " + word + if (n > 1) "s" else ""

/** 12 345 */
private fun fmt(n: Int): String = String.format(java.util.Locale.FRANCE, "%,d", n).replace('\u202f', ' ').replace('\u00a0', ' ')
