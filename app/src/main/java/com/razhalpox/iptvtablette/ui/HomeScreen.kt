@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.razhalpox.iptvtablette.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.ContinueItem
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.Series
import kotlinx.coroutines.delay

private val HERO_H = 460.dp
private val TOP_ROW_H = 290.dp
private val ROW_PAD = PaddingValues(horizontal = 28.dp)

/** Accueil façon plateforme de streaming : film à la une puis rangées qui défilent. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    if (vm.catalog == null) {
        NoCatalog(vm)
        return
    }
    remember { com.razhalpox.iptvtablette.data.Chrono.mark("accueil : première composition"); 0 }
    val k = listOf(vm.catalog, vm.favorites, vm.catOrders, vm.catHidden, vm.catLocked, vm.parentalUnlocked, vm.parentalPin, vm.channelPrefs)
    val trendM = remember(k, vm.trendMovies) { vm.visibleTrendMovies() }
    val trendS = remember(k, vm.trendSeries) { vm.visibleTrendSeries() }
    val hero = remember(k, trendM, trendS, vm.heroInfo.size, vm.trendLoading) { buildHero(vm, trendM, trendS) }
    val news = remember(k) { vm.moviesFor(CAT_NEW).take(30) }
    val topRated = remember(k) { vm.topRatedMovies() }
    val favMovies = remember(k) { vm.favoriteMovies().take(30) }
    val favSeries = remember(k) { vm.favoriteSeries().take(30) }
    val favChannels = remember(k) { vm.channelsFor(CAT_FAV) }
    val recentChannels = remember(k, vm.recents) { vm.channelsFor(CAT_RECENT) }
    val movieCats = remember(k) { vm.orderedCategories(TYPE_MOVIE, false).take(5).map { it to vm.moviesFor(it.id).take(24) } }
    val seriesCats = remember(k) { vm.orderedCategories(TYPE_SERIES, false).take(4).map { it to vm.seriesFor(it.id).take(24) } }
    val cont = vm.continueForCurrent()
    remember(k) { com.razhalpox.iptvtablette.data.Chrono.mark("accueil : listes calculées"); 0 }
    var removing by remember { mutableStateOf<ContinueItem?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        // Tendances en cours de recherche : on garde la place du bandeau et des Top 10 (rien ne s'affiche puis ne change)
        val waitingTrends = vm.tmdbKey.isNotEmpty() && vm.trendLoading && trendM.isEmpty() && trendS.isEmpty()
        if (waitingTrends) {
            item(key = "hero") { Spacer(Modifier.fillMaxWidth().height(HERO_H)) }
            item(key = "topm") { Spacer(Modifier.fillMaxWidth().height(TOP_ROW_H)) }
            item(key = "tops") { Spacer(Modifier.fillMaxWidth().height(TOP_ROW_H)) }
        } else if (hero.isNotEmpty()) item(key = "hero") { HeroBanner(vm, hero) }

        if (trendM.isNotEmpty()) item(key = "topm") {
            Section("Top 10 des films cette semaine") {
                LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(trendM.take(10)) { n, (t, m) ->
                        val from = "topm/" + m.key
                        TopCard(n + 1, t.poster ?: m.poster, m.name, Modifier.returnFocus(vm, from)) { vm.navigate(Screen.MovieDetail(m), from) }
                    }
                }
            }
        }
        if (trendS.isNotEmpty()) item(key = "tops") {
            Section("Top 10 des séries cette semaine") {
                LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(trendS.take(10)) { n, (t, se) ->
                        val from = "tops/" + se.key
                        TopCard(n + 1, t.poster ?: se.cover, se.name, Modifier.returnFocus(vm, from)) { vm.navigate(Screen.SeriesDetail(se), from) }
                    }
                }
            }
        }
        if (trendM.size > 10) item(key = "morem") {
            Section("Autres films tendance") {
                LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(trendM.drop(10)) { (_, m) -> MovieCard(vm, m, "morem") }
                }
            }
        }

        if (cont.isNotEmpty()) {
            item(key = "cont") {
                // Une vidéo qu'on vient de regarder passe en tête : la rangée revient au début pour la montrer
                val row = androidx.compose.foundation.lazy.rememberLazyListState()
                var first by rememberSaveable { mutableStateOf(cont.first().key) }
                LaunchedEffect(cont.first().key) {
                    if (first != cont.first().key) {
                        first = cont.first().key
                        row.scrollToItem(0)
                    }
                }
                Section("Reprendre la lecture", hint = if (LocalIsTv.current) "Appui long sur OK : retirer" else null) {
                    LazyRow(state = row, contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(cont, key = { it.key }) { ContinueCard(vm, it, onMenu = { removing = it }) }
                    }
                }
            }
        }

        // « Parce que tu as regardé… »
        for (r in vm.becauseRows) item(key = "rec_${r.id}") { RecRowSection(vm, r) }

        val chans = favChannels.ifEmpty { recentChannels }
        if (chans.isNotEmpty()) {
            item(key = "live") {
                Section(
                    if (favChannels.isNotEmpty()) "Tes chaînes favorites" else "Chaînes récentes",
                    onSeeAll = { vm.saveLiveCategory(if (favChannels.isNotEmpty()) CAT_FAV else CAT_RECENT); vm.tab = Tab.LIVE },
                ) {
                    LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(chans) { i, ch ->
                            val from = "chan/" + ch.key
                            LiveTile(vm, ch, Modifier.returnFocus(vm, from)) { vm.playChannel(chans, i, from) }
                        }
                    }
                }
            }
        }

        // Recommandations TMDB : populaires, sorties récentes, genres, mieux notés (uniquement ce qui est chez le fournisseur)
        for (r in vm.recRows) item(key = "rec_${r.id}") { RecRowSection(vm, r) }

        if (news.isNotEmpty()) item(key = "new") {
            MovieRow(vm, "Nouveautés", news, "new") { vm.movieCategory = CAT_NEW; vm.tab = Tab.MOVIES }
        }
        if (favMovies.isNotEmpty() || favSeries.isNotEmpty()) item(key = "list") {
            Section("Ma liste", onSeeAll = { vm.tab = Tab.FAVORITES }) {
                LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(favMovies) { m -> MovieCard(vm, m, "list") }
                    items(favSeries) { s -> SeriesCard(vm, s, "list") }
                }
            }
        }
        if (topRated.isNotEmpty()) item(key = "top") { MovieRow(vm, "Les mieux notés", topRated, "top", onSeeAll = null) }

        movieCats.forEachIndexed { n, (c, list) ->
            if (list.isNotEmpty()) item(key = "mc_$n") {
                MovieRow(vm, c.name, list, "mc_$n") { vm.movieCategory = c.id; vm.tab = Tab.MOVIES }
            }
        }
        seriesCats.forEachIndexed { n, (c, list) ->
            if (list.isNotEmpty()) item(key = "sc_$n") {
                Section(c.name, onSeeAll = { vm.seriesCategory = c.id; vm.tab = Tab.SERIES }) {
                    LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(list) { s -> SeriesCard(vm, s, "sc_$n") }
                    }
                }
            }
        }
    }

    removing?.let { item ->
        NxDialog(
            onDismissRequest = { removing = null },
            containerColor = Surface2,
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text("Retirer de « Reprendre la lecture » ? L'endroit où tu t'es arrêté sera oublié.", fontSize = 16.sp, lineHeight = 22.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    modifier = Modifier.initialFocus().focusRing(100.dp),
                    onClick = {
                        val i = cont.indexOfFirst { it.key == item.key }
                        vm.removeContinue(item.key)
                        removing = null
                        // À la télécommande, la sélection passe à la vidéo d'à côté
                        vm.returnTo = (cont.getOrNull(i + 1) ?: cont.getOrNull(i - 1))?.let { "cont/" + it.key }
                    },
                ) { Text("Retirer", color = LiveRed) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(modifier = Modifier.focusRing(100.dp), onClick = { removing = null }) { Text("Annuler") }
            },
        )
    }
}

// ======================= Bandeau « À la une » =======================

/** Un élément du bandeau : film ou série, venant des tendances ou du catalogue. */
private class HeroItem(
    val key: String,
    val label: String,
    val title: String,
    val backdrop: String?,
    val poster: String?,
    val meta: String,
    val plot: String,
    val isSeries: Boolean,
    val movie: Movie?,
    val series: Series?,
)

private fun stars(r: Double?): String? = r?.takeIf { it > 0 }?.let { "★ " + if (it % 1.0 == 0.0) it.toInt() else "%.1f".format(it) }

private fun buildHero(vm: AppViewModel, trendM: List<Pair<com.razhalpox.iptvtablette.data.TrendItem, Movie>>, trendS: List<Pair<com.razhalpox.iptvtablette.data.TrendItem, Series>>): List<HeroItem> {
    if (vm.tmdbKey.isNotEmpty() && vm.trendLoading && trendM.isEmpty() && trendS.isEmpty()) return emptyList()
    if (trendM.isNotEmpty() || trendS.isNotEmpty()) {
        val films = trendM.take(4).mapIndexed { n, (t, m) ->
            HeroItem(
                m.key, "FILM TENDANCE · N°${n + 1}", t.title.ifBlank { cleanTitle(m.name) }, t.backdrop, t.poster ?: m.poster,
                listOfNotNull(t.year.ifBlank { null }, stars(t.rating)).joinToString("  ·  "), t.overview, false, m, null,
            )
        }
        val series = trendS.take(3).mapIndexed { n, (t, se) ->
            HeroItem(
                se.key, "SÉRIE TENDANCE · N°${n + 1}", t.title.ifBlank { cleanTitle(se.name) }, t.backdrop, t.poster ?: se.cover,
                listOfNotNull(t.year.ifBlank { null }, stars(t.rating)).joinToString("  ·  "), t.overview.ifBlank { se.plot }, true, null, se,
            )
        }
        // films et séries en alternance
        val out = ArrayList<HeroItem>()
        for (i in 0 until maxOf(films.size, series.size)) {
            films.getOrNull(i)?.let { out.add(it) }
            series.getOrNull(i)?.let { out.add(it) }
        }
        return out
    }
    // Sans clé TMDB : récents et bien notés du catalogue
    return vm.heroMovies().map { m ->
        val info = vm.heroInfo[m.key]
        HeroItem(
            m.key, "À LA UNE", cleanTitle(m.name), info?.backdrop, info?.poster ?: m.poster,
            listOfNotNull(
                info?.releaseDate?.let { Regex("(19|20)\\d{2}").find(it)?.value },
                info?.genre?.ifBlank { null },
                stars(ratingValue(info?.rating?.ifBlank { null } ?: m.rating)),
            ).joinToString("  ·  "),
            info?.plot.orEmpty(), false, m, null,
        )
    }
}

@Composable
private fun HeroBanner(vm: AppViewModel, hero: List<HeroItem>) {
    val heroFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, heroFocus)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        com.razhalpox.iptvtablette.data.Chrono.mark("bandeau affiché")
    }
    var idx by rememberSaveable { mutableIntStateOf(0) }
    val i = idx.coerceIn(0, hero.lastIndex)
    LaunchedEffect(hero.size) { hero.forEach { h -> if (h.backdrop == null) h.movie?.let { vm.ensureHeroInfo(it) } } }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // À la télécommande, le bandeau ne tourne pas pendant qu'un de ses boutons est sélectionné
    var heroHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(i, hero.size, heroHasFocus) {
        if (heroHasFocus) return@LaunchedEffect
        // on précharge l'image suivante pendant que celle-ci s'affiche
        val next = hero[(i + 1) % hero.size]
        (next.backdrop ?: next.poster)?.let {
            coil.Coil.imageLoader(ctx).enqueue(coil.request.ImageRequest.Builder(ctx).data(it).build())
        }
        delay(8000)
        idx = (i + 1) % hero.size
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(HERO_H)
            .onFocusChanged { heroHasFocus = it.hasFocus }
    ) {
        // contentKey : on ne refait un fondu que quand le film change, pas quand ses infos (image, résumé) arrivent
        Crossfade(targetState = hero[i].key, animationSpec = tween(800), label = "une") { k ->
            val h = hero.firstOrNull { it.key == k } ?: hero[i]
            Box(Modifier.fillMaxSize()) {
                if (h.backdrop != null) {
                    AsyncImage(
                        model = h.backdrop, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { com.razhalpox.iptvtablette.data.Chrono.mark("image du bandeau (${it.result.dataSource})") },
                    )
                } else {
                    // Pas d'image de fond : l'affiche floutée en fond, et nette à droite
                    AsyncImage(
                        model = h.poster, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(28.dp),
                    )
                    AsyncImage(
                        model = h.poster, contentDescription = h.title, contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 80.dp)
                            .height(HERO_H - 80.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                }
                // Fondus vers le fond de l'appli (gauche et bas)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(0f to Bg, 0.45f to Bg.copy(alpha = 0.75f), 0.75f to Color.Transparent))
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Bg))
                )
                val phone = LocalIsPhone.current
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = if (phone) 18.dp else 36.dp, end = if (phone) 18.dp else 0.dp, bottom = if (phone) 36.dp else 34.dp)
                        .widthIn(max = 600.dp),
                ) {
                    Text(h.label, color = AccentBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        h.title, fontSize = if (phone) 28.sp else 44.sp, lineHeight = if (phone) 33.sp else 50.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = Color.White, letterSpacing = (-0.5).sp,
                    )
                    if (h.meta.isNotBlank()) Text(h.meta, color = Color(0xFFE6EBF2), fontSize = if (phone) 15.sp else 18.sp, modifier = Modifier.padding(top = 8.dp))
                    if (h.plot.isNotBlank()) {
                        Text(
                            h.plot, color = Color(0xFFDDE3EA), fontSize = if (phone) 14.sp else 16.sp, lineHeight = if (phone) 20.sp else 23.sp, maxLines = if (phone) 2 else 3,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(if (phone) 14.dp else 22.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 16.dp)) {
                        val m = h.movie
                        val se = h.series
                        val label = when {
                            se != null -> if (phone) "Épisodes" else "Voir les épisodes"
                            m != null && vm.resumeOf(m.key) > 0 -> "Reprendre"
                            else -> "Lecture"
                        }
                        PrimaryButton(
                            label,
                            { if (m != null) vm.playMovie(m, "hero") else if (se != null) vm.navigate(Screen.SeriesDetail(se), "hero") },
                            icon = Icons.Filled.PlayArrow, height = 56.dp,
                            modifier = Modifier.focusRequester(heroFocus).returnFocus(vm, "hero"),
                        )
                        GhostButton(
                            "Plus d'infos",
                            { if (m != null) vm.navigate(Screen.MovieDetail(m), "heroinfo") else if (se != null) vm.navigate(Screen.SeriesDetail(se), "heroinfo") },
                            icon = Icons.Filled.Info, height = 56.dp, modifier = Modifier.returnFocus(vm, "heroinfo"),
                        )
                    }
                }
            }
        }
        // Points de navigation (téléphone : centrés sous les boutons, sinon ils passaient par-dessus)
        val phoneDots = LocalIsPhone.current
        val tv = LocalIsTv.current
        Row(
            Modifier
                .align(if (phoneDots) Alignment.BottomCenter else Alignment.BottomEnd)
                .padding(end = if (phoneDots) 0.dp else 36.dp, bottom = if (phoneDots) 12.dp else 40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            hero.indices.forEach { k ->
                val w by animateFloatAsState(if (k == i) 34f else 9f, label = "point")
                Box(
                    Modifier
                        .height(9.dp)
                        .width(w.dp)
                        .then(if (k == i) Modifier.glow(Accent, 6.dp, 5.dp, 0.4f) else Modifier)
                        .clip(CircleShape)
                        .background(if (k == i) AccentBright else Color.White.copy(alpha = 0.4f))
                        // Au doigt seulement : à la télécommande, ces points minuscules piégeaient la sélection
                        .then(if (tv) Modifier else Modifier.clickable { idx = k })
                )
            }
        }
    }
}

/** Carte « Top 10 » : grand chiffre de classement à côté de l'affiche. */
@Composable
private fun TopCard(rank: Int, poster: String?, title: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // Pas de cadre autour du chiffre : seule l'affiche s'illumine quand elle est sélectionnée
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .width(if (rank == 10) 250.dp else 215.dp)
            .height(225.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        // Chiffre en acier bleuté, avec un liseré clair
        // Graisse ExtraBold (fournie avec l'appli) : « Black » n'existe pas dans la police, Android
        // l'épaississait artificiellement et le liseré ne tombait plus sur le chiffre (double trait).
        if (LocalIsTv.current) {
            RankNumberTv(rank, Modifier.align(Alignment.BottomStart))
        } else Text(
            rank.toString(),
            fontSize = 170.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 170.sp,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(lerp(Steel, Color.White, 0.25f), PetrolLight, Abyss)),
            ),
            modifier = Modifier.align(Alignment.BottomStart),
        )
        // Liseré clair : sur boîtier TV, le contour et le remplissage ne tombent pas au même pixel
        // (double trait) ; le chiffre y reste donc plein, sans liseré.
        if (!LocalIsTv.current) Text(
            rank.toString(),
            fontSize = 170.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 170.sp,
            color = lerp(Steel, Color.White, 0.6f).copy(alpha = 0.35f),
            style = androidx.compose.ui.text.TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)),
            modifier = Modifier.align(Alignment.BottomStart),
        )
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .width(150.dp)
                .aspectRatio(2f / 3f)
                .then(if (focused) Modifier.glow(Accent, 16.dp, 14.dp, 0.4f) else Modifier)
                .clip(shape)
                .background(Surface2)
                .border(if (focused) 3.dp else 1.dp, if (focused) AccentBright else Color.White.copy(alpha = 0.14f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(title, color = TextDim, fontSize = 13.sp, maxLines = 3, modifier = Modifier.padding(8.dp))
            if (!poster.isNullOrBlank()) {
                AsyncImage(model = poster, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Chiffre du Top 10 sur boîtier TV : on transforme le chiffre en contour une seule fois, puis on
 * remplit ce contour (dégradé) et on trace son liseré. Les deux tombent forcément au même pixel
 * (avec du texte classique, le Z12 décalait le liseré du remplissage).
 */
@Composable
private fun RankNumberTv(rank: Int, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val typeface = remember { androidx.core.content.res.ResourcesCompat.getFont(ctx, com.razhalpox.iptvtablette.R.font.inter_extrabold) }
    val top = lerp(Steel, Color.White, 0.25f).toArgb()
    val mid = PetrolLight.toArgb()
    val bottom = Abyss.toArgb()
    val line = lerp(Steel, Color.White, 0.6f).copy(alpha = 0.35f).toArgb()
    androidx.compose.foundation.layout.Spacer(
        modifier.fillMaxSize().drawWithCache {
            val textPx = 170.sp.toPx()
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = textPx
            }
            val baseline = size.height - paint.fontMetrics.descent
            val path = android.graphics.Path()
            paint.getTextPath(rank.toString(), 0, rank.toString().length, 0f, baseline, path)
            val shader = android.graphics.LinearGradient(
                0f, size.height - textPx, 0f, size.height, intArrayOf(top, mid, bottom), null, android.graphics.Shader.TileMode.CLAMP,
            )
            onDrawBehind {
                paint.shader = shader
                paint.style = android.graphics.Paint.Style.FILL
                drawContext.canvas.nativeCanvas.drawPath(path, paint)
                paint.shader = null
                paint.color = line
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = 3f
                drawContext.canvas.nativeCanvas.drawPath(path, paint)
            }
        },
    )
}

/** Retire les préfixes de fournisseur du type « |FR| » ou « FR - » pour l'affichage à la une. */
private fun cleanTitle(s: String): String =
    s.replace(Regex("^\\s*[|\\[(]?\\s*[A-Z]{2,4}\\s*[|\\])]\\s*[-:]?\\s*"), "")
        .replace(Regex("^[A-Z]{2,4}\\s+-\\s+"), "")
        .trim().ifBlank { s }

// ======================= Rangées =======================

@Composable
private fun Section(title: String, onSeeAll: (() -> Unit)? = null, hint: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 22.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 20.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hint != null) Text(hint, color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
            if (onSeeAll != null) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSeeAll)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tout voir", color = AccentBright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AccentBright, modifier = Modifier.size(20.dp))
                }
            }
        }
        content()
    }
}

@Composable
private fun MovieRow(vm: AppViewModel, title: String, movies: List<Movie>, row: String, onSeeAll: (() -> Unit)?) {
    Section(title, onSeeAll) {
        LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(movies) { m -> MovieCard(vm, m, row) }
        }
    }
}

/** [row] : nom de la rangée (un même film peut être dans plusieurs), pour y ramener la sélection au retour. */
@Composable
private fun MovieCard(vm: AppViewModel, m: Movie, row: String) {
    val from = "$row/${m.key}"
    PosterCard(
        title = m.name, image = m.poster, favorite = vm.isFavorite(m.key),
        badge = ratingValue(m.rating)?.let { "★ " + if (it % 1.0 == 0.0) it.toInt() else "%.1f".format(it) },
        onClick = { vm.navigate(Screen.MovieDetail(m), from) },
        modifier = Modifier.returnFocus(vm, from).width(158.dp),
    )
}

@Composable
private fun SeriesCard(vm: AppViewModel, s: Series, row: String) {
    val from = "$row/${s.key}"
    PosterCard(
        title = s.name, image = s.cover, favorite = vm.isFavorite(s.key),
        badge = "SÉRIE",
        onClick = { vm.navigate(Screen.SeriesDetail(s), from) },
        modifier = Modifier.returnFocus(vm, from).width(158.dp),
    )
}

@Composable
private fun ContinueCard(vm: AppViewModel, item: ContinueItem, onMenu: () -> Unit) {
    val from = "cont/" + item.key
    Column(Modifier.width(290.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                .returnFocus(vm, from)
                // Appui long : retirer de la liste (la croix n'est pas atteignable à la télécommande)
                .okPress({ vm.resume(item, from) }, onMenu)
                .combinedClickable(onClick = { vm.resume(item, from) }, onLongClick = onMenu),
        ) {
            if (!item.image.isNullOrBlank()) {
                AsyncImage(model = item.image, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f)))
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, contentDescription = "Reprendre", tint = Color.White, modifier = Modifier.size(32.dp)) }
            if (!LocalIsTv.current) Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onMenu),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, contentDescription = "Retirer", tint = Color.White, modifier = Modifier.size(20.dp)) }
            LinearProgressIndicator(
                progress = { item.progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
                color = AccentBright, trackColor = Steel, drawStopIndicator = {}, gapSize = 0.dp,
            )
        }
        Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        val left = ((item.duration - item.position) / 60_000).coerceAtLeast(1)
        Text(
            listOf(item.subtitle.ifBlank { null }, "Reste $left min").filterNotNull().joinToString(" · "),
            color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiveTile(vm: AppViewModel, ch: Channel, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = vm.nowProgramme(ch)
    Column(Modifier.width(240.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(CardBrush)
                .border(1.dp, Separator, RoundedCornerShape(14.dp))
                .then(modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (!ch.logo.isNullOrBlank()) {
                AsyncImage(
                    model = ch.logo, contentDescription = ch.name, contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .fillMaxHeight(0.55f),
                )
            } else {
                Text(
                    ch.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 26.dp),
                )
            }
            Text(
                "EN DIRECT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LiveRed)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (p != null) {
                val f = ((vm.now - p.start).toFloat() / (p.stop - p.start).toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { f },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp),
                    color = AccentBright, trackColor = Steel, drawStopIndicator = {}, gapSize = 0.dp,
                )
            }
        }
        Text(ch.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(p?.title ?: " ", color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ======================= Recommandations TMDB =======================

@Composable
private fun RecRowSection(vm: AppViewModel, r: RecRow) {
    Section(r.title) {
        LazyRow(contentPadding = ROW_PAD, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(r.entries, key = { it.key }) { e -> RecCard(vm, e, "rec_${r.id}") }
        }
    }
}

@Composable
private fun RecCard(vm: AppViewModel, e: RecEntry, row: String) {
    val from = "$row/${e.key}"
    val name = e.movie?.name ?: e.series?.name.orEmpty()
    PosterCard(
        title = name,
        image = e.t.poster ?: e.movie?.poster ?: e.series?.cover,
        favorite = vm.isFavorite(e.key),
        badge = e.t.rating.takeIf { it > 0 }?.let { "★ " + "%.1f".format(it) },
        onClick = {
            val m = e.movie
            val s = e.series
            if (m != null) vm.navigate(Screen.MovieDetail(m), from) else if (s != null) vm.navigate(Screen.SeriesDetail(s), from)
        },
        modifier = Modifier.returnFocus(vm, from).width(158.dp),
    )
}
