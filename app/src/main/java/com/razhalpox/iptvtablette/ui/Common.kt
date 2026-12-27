package com.razhalpox.iptvtablette.ui

import androidx.compose.material.icons.filled.Add

import androidx.compose.foundation.combinedClickable

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Menu
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.Category
import java.util.Locale

private val timeFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
private val dayFmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)
private fun localTime(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())

/** « 1 chaîne », « 12 chaînes ». */
fun plural(n: Int, word: String): String = "$n $word" + if (n > 1) "s" else ""

/** Note numérique (« 7,4 », « 8 »…), null si absente ou nulle. */
fun ratingValue(r: String): Double? = r.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it > 0.0 }

fun formatTime(ms: Long): String = timeFmt.format(localTime(ms))
fun formatDay(ms: Long): String = dayFmt.format(localTime(ms))

/** « Aujourd'hui », « Hier », « Mar. 23 déc. » ; vide si la date n'est pas connue (0). */
fun pastDay(ms: Long): String =
    if (ms <= 0) "" else dayLabel(-java.time.temporal.ChronoUnit.DAYS.between(localTime(ms).toLocalDate(), java.time.LocalDate.now()).toInt())

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun ChannelLogo(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.2f)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1B2633), Color(0xFF0B1118))))
            .border(1.dp, Separator, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            Text(
                name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                color = TextDim, fontWeight = FontWeight.Bold, fontSize = (size.value / 3).sp,
            )
        } else {
            AsyncImage(
                model = url, contentDescription = name, contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(size * 0.1f),
            )
        }
    }
}

private val langRegex = Regex("""\b(VOSTFR|VOST|MULTI)\b""", RegexOption.IGNORE_CASE)

/** « VOST » ou « MULTI » si le titre le précise. */
fun langTag(title: String): String? = langRegex.find(title)?.value?.uppercase()?.let { if (it == "VOSTFR") "VOST" else it }

/** Affiche avec son titre. [note] : petite ligne sous le titre ; [progress] : déjà regardé jusque-là, de 0 à 1. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    title: String,
    image: String?,
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    seen: Boolean = false,
    note: String = "",
    progress: Float = 0f,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .okPress(onClick, onLongClick)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(7.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(Surface2)
                .border(1.dp, AccentBright.copy(alpha = 0.22f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(title, color = TextDim, fontSize = 13.sp, maxLines = 3, modifier = Modifier.padding(8.dp))
            if (!image.isNullOrBlank()) {
                AsyncImage(
                    model = image, contentDescription = title, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            langTag(title)?.let { tag ->
                // En bas : en haut, la note la recouvrait
                val tabShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                Text(
                    tag, fontSize = 11.sp, color = TextMain, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clip(tabShape)
                        .background(Petrol.copy(alpha = 0.92f))
                        .border(1.dp, AccentBright.copy(alpha = 0.55f), tabShape)
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }
            if (favorite || seen) Column(
                Modifier.align(Alignment.TopEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (favorite) Icon(Icons.Filled.Star, contentDescription = "Favori", tint = Gold, modifier = Modifier.size(22.dp))
                if (seen) SeenBadge()
            }
            if (!badge.isNullOrBlank()) {
                Text(
                    badge, fontSize = 13.sp, color = OnAccent, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            if (progress > 0f) androidx.compose.material3.LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                color = AccentBright, trackColor = Steel, drawStopIndicator = {}, gapSize = 0.dp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = TextMain, lineHeight = 18.sp)
        if (note.isNotEmpty()) Text(note, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextDim, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Coche posée sur l'affiche de ce qui a été vu. */
@Composable
fun SeenBadge(modifier: Modifier = Modifier) {
    Icon(
        Icons.Filled.CheckCircle, contentDescription = "Vu", tint = AccentBright,
        // Fond sombre dans le rond : la coche reste lisible sur une affiche claire
        modifier = modifier.size(22.dp).background(Color.Black.copy(alpha = 0.8f), androidx.compose.foundation.shape.CircleShape),
    )
}

/**
 * Colonne des catégories, à gauche des listes (panneau premium). [title] : nom de la rubrique ; [onSearch] : loupe pour
 * chercher dans toute la rubrique ; [favorites] : nombre de favoris, affiché à côté de l'étoile.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun CategoryColumn(
    categories: List<Category>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
    selectedFocus: androidx.compose.ui.focus.FocusRequester? = null,
    onLongPress: ((Category) -> Unit)? = null,
    onAddGroup: (() -> Unit)? = null,
    title: String = "",
    onSearch: (() -> Unit)? = null,
    favorites: Int = 0,
) {
    if (LocalIsPhone.current) {
        PhoneCategoryBar(categories, selected, onSelect, onEdit, onLongPress, onAddGroup, title, onSearch, favorites)
        return
    }
    val menu = LocalRailMenu.current
    val state = rememberLazyListState(initialFirstVisibleItemIndex = categories.indexOfFirst { it.id == selected }.coerceAtLeast(0))
    Column(
        modifier
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .width(272.dp)
            .fillMaxHeight()
            .panel(18.dp)
            // Télécommande : Gauche depuis les catégories fait revenir le menu principal
            .onPreviewKeyEvent { e ->
                if (menu == null || e.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_DPAD_LEFT) return@onPreviewKeyEvent false
                if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) menu.open()
                true
            },
    ) {
        if (menu != null || onSearch != null) {
            // Nom de la rubrique, avec le bouton du menu quand il est effacé et la loupe
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = if (menu != null) 8.dp else 22.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (menu != null) IconButton(onClick = menu.open, modifier = Modifier.focusRing(24.dp)) {
                    Icon(Icons.Filled.Menu, contentDescription = "Menu principal", tint = AccentBright)
                }
                Text(menu?.title ?: title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                if (onSearch != null) SearchButton("Chercher dans $title", onSearch)
            }
        }
        CapTextScale {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Catégories", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (onEdit != null) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onEdit)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, tint = AccentBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Organiser", color = AccentBright, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        LazyColumn(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            items(categories) { c ->
                val isSel = c.id == selected
                Row(
                    Modifier
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .fillMaxWidth()
                        .then(if (isSel && selectedFocus != null) Modifier.focusRequester(selectedFocus) else Modifier)
                        .then(if (isSel) Modifier.selection(14.dp, 12.dp) else Modifier.clip(RoundedCornerShape(14.dp)))
                        .okPress({ onSelect(c.id) }, onLongPress?.let { f -> { f(c) } })
                        .combinedClickable(onClick = { onSelect(c.id) }, onLongClick = onLongPress?.let { f -> { f(c) } })
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        c.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (isSel) Color.White else TextMain,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 16.sp, lineHeight = 20.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (c.id == CAT_FAV) FavoriteMark(favorites) else if (c.id == CAT_HIST) HistoryMark(isSel)
                }
            }
            if (onAddGroup != null) item {
                Row(
                    Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddGroup)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = AccentBright, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nouveau groupe", color = AccentBright, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** Loupe d'une rubrique ou d'une catégorie. [label] : où elle cherche, pour les lecteurs d'écran. */
@Composable
fun SearchButton(label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.focusRing(22.dp).size(44.dp).background(Color.White.copy(alpha = 0.08f), androidx.compose.foundation.shape.CircleShape),
    ) { Icon(Icons.Filled.Search, contentDescription = label, tint = AccentBright) }
}

/** « 3 ★ », à droite de la catégorie Favoris : elle se repère d'un coup d'œil parmi celles du fournisseur. */
@Composable
fun FavoriteMark(count: Int) {
    if (count > 0) Text(count.toString(), color = TextMain, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp, end = 5.dp))
    Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
}

/** Petite horloge à droite de la catégorie Historique. */
@Composable
fun HistoryMark(selected: Boolean) {
    Icon(Icons.Filled.History, contentDescription = null, tint = if (selected) Color.White else AccentBright, modifier = Modifier.size(20.dp))
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text, color = TextDim, fontSize = 16.sp, lineHeight = 23.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(32.dp).widthIn(max = 620.dp),
        )
    }
}

/** Pas de catalogue : chargement en cours, ou échec avec un bouton pour réessayer (avant : « Chargement… » sans fin). */
@Composable
fun NoCatalog(vm: AppViewModel) {
    if (vm.loadingMessage != null || vm.catalogLoading) {
        EmptyMessage("Chargement de ta playlist…")
        return
    }
    val retry = remember { androidx.compose.ui.focus.FocusRequester() }
    FocusContentOnOk(vm, retry)
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("La playlist n'est pas chargée.", color = TextDim, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Réessayer", { vm.refresh(force = true) }, Modifier.focusRequester(retry), icon = Icons.Filled.Refresh)
    }
}

/**
 * Un choix parmi quelques-uns : barre segmentée, ou pastilles qui passent à la ligne quand les libellés ne tiennent
 * pas (téléphone, grand texte, petite fenêtre) au lieu d'être coupés. À la télécommande, le contour montre où l'on est.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun ChoiceBar(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    focus: androidx.compose.ui.focus.FocusRequester? = null,
) {
    val style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(fontSize = fontSize, fontWeight = FontWeight.SemiBold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Place prise par le libellé le plus long, avec ses marges et la coche
    val each = remember(options, fontSize, density) {
        with(density) { options.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } + 54.dp
    }
    fun mod(i: Int) = if (focus != null && i == selected) Modifier.focusRequester(focus) else Modifier
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        if (each * options.size > maxWidth) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEachIndexed { i, o -> NxChip(o, { onSelect(i) }, mod(i), filled = i == selected) }
            }
        } else {
            androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, o ->
                    SegmentedButton(
                        selected = i == selected, onClick = { onSelect(i) },
                        shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, options.size),
                        colors = androidx.compose.material3.SegmentedButtonDefaults.colors(
                            activeContainerColor = AccentDeep, activeContentColor = Color.White, activeBorderColor = AccentBright,
                            inactiveContainerColor = Color.Transparent, inactiveContentColor = TextMain, inactiveBorderColor = P.mutedText,
                        ),
                        modifier = mod(i).focusRing(20.dp),
                    ) { Text(o, style = style, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) }
                }
            }
        }
    }
}

/** Écran peu haut : téléphone couché. */
const val SHORT_SCREEN_DP = 480

/**
 * Fenêtre de dialogue de l'appli : mêmes réglages que celle de Material, mais elle suit la taille du texte choisie
 * dans les réglages (Android remet la taille de l'appareil dans chaque fenêtre qui s'ouvre).
 */
@Composable
fun NxDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = Surface2,
    properties: androidx.compose.ui.window.DialogProperties = androidx.compose.ui.window.DialogProperties(),
) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    // Téléphone couché (lecteur) : une fenêtre étroite y cachait la moitié de son contenu
    val wide = properties.usePlatformDefaultWidth && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    fun scaled(c: @Composable () -> Unit): @Composable () -> Unit = {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fontScale), content = c,
        )
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = scaled(confirmButton),
        modifier = Modifier.ignoreHeldOk().then(if (wide) Modifier.padding(horizontal = 16.dp, vertical = 8.dp) else Modifier).then(modifier),
        dismissButton = dismissButton?.let { scaled(it) }, icon = icon, title = title?.let { scaled(it) }, text = text?.let { scaled(it) },
        containerColor = containerColor,
        properties = if (!wide) properties else androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress, dismissOnClickOutside = properties.dismissOnClickOutside, usePlatformDefaultWidth = false,
        ),
    )
}

/**
 * Zones étroites (menu, en-têtes) : le texte n'y grossit que jusqu'à [max]. Avec « Très grande », les mots s'y
 * coupaient en deux (« Recherch-e », « Catégori-es »).
 */
@Composable
fun CapTextScale(max: Float = 1.1f, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    if (d.fontScale <= max) content()
    else androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, max), content = content,
    )
}

/** « − valeur + » : un réglage qu'on change pas à pas, au doigt comme à la télécommande (OK maintenu : répète). */
@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, width: Dp = 110.dp, firstFocus: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", onMinus, Modifier.initialFocus(firstFocus))
        Text(
            value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(width),
        )
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(sign: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp)
            .focusRing(22.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, P.mutedBorder, androidx.compose.foundation.shape.CircleShape)
            .pillClickable(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(sign, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
}

/** « Saison 2 » ; la saison 0 contient les épisodes spéciaux. */
fun seasonLabel(n: Int): String = if (n == 0) "Épisodes spéciaux" else "Saison $n"

/** Menu principal effacé (façon TiviMate) : titre de la rubrique et action pour le faire revenir. */
class RailMenu(val title: String, val open: () -> Unit)

val LocalRailMenu = androidx.compose.runtime.compositionLocalOf<RailMenu?> { null }
