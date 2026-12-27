package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.combinedClickable

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.razhalpox.iptvtablette.data.Category

// ======================= Mode téléphone =======================

/** Vrai sur un smartphone : mise en page verticale, menu en bas, catégories en liste déroulante. */
val LocalIsPhone = staticCompositionLocalOf { false }

/** Smartphone = petit écran (moins de 600 dp dans sa plus petite dimension) et pas un boîtier TV. */
fun isPhoneDevice(context: Context): Boolean =
    !isTvDevice(context) && context.resources.configuration.smallestScreenWidthDp < 600

/** Largeur minimale de l'interface sur téléphone : en dessous, tout est légèrement réduit pour garder les proportions. */
private const val PHONE_MIN_DP = 460f

@Composable
fun PhoneAdaptation(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isPhone = remember { isPhoneDevice(context) }
    if (!isPhone) {
        content()
        return
    }
    val sw = LocalConfiguration.current.smallestScreenWidthDp.toFloat()
    val d = LocalDensity.current
    val density = if (sw in 1f..PHONE_MIN_DP) Density(d.density * sw / PHONE_MIN_DP, d.fontScale) else d
    CompositionLocalProvider(LocalIsPhone provides true, LocalDensity provides density, content = content)
}

/**
 * Catégories + contenu : côte à côte sur tablette et TV, l'une au-dessus de l'autre sur téléphone.
 * [main] reçoit le Modifier à appliquer au contenu (il prend toute la place restante).
 */
@Composable
fun SplitPane(side: @Composable () -> Unit, main: @Composable (Modifier) -> Unit) {
    if (LocalIsPhone.current) {
        Column(Modifier.fillMaxSize()) {
            side()
            main(Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxSize()) {
            side()
            main(Modifier.weight(1f))
        }
    }
}

/** Téléphone : la catégorie choisie en haut de l'écran ; un appui ouvre la liste de toutes les catégories. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun PhoneCategoryBar(
    categories: List<Category>,
    selected: String,
    onSelect: (String) -> Unit,
    onEdit: (() -> Unit)?,
    onLongPress: ((Category) -> Unit)? = null,
    onAddGroup: (() -> Unit)? = null,
    title: String = "",
    onSearch: (() -> Unit)? = null,
    favorites: Int = 0,
) {
    var open by remember { mutableStateOf(false) }
    val current = categories.firstOrNull { it.id == selected }?.name ?: "Catégories"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .panel(14.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                current, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choisir la catégorie", tint = AccentBright, modifier = Modifier.size(28.dp))
        }
        if (onSearch != null) {
            Spacer(Modifier.width(8.dp))
            SearchButton("Chercher dans $title", onSearch)
        }
        if (onEdit != null) {
            IconButton(modifier = Modifier.focusRing(100.dp), onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Organiser les catégories", tint = AccentBright)
            }
        }
    }
    if (open) {
        val density = LocalDensity.current
        Dialog(onDismissRequest = { open = false }) {
            CompositionLocalProvider(LocalDensity provides density) {
            val state = rememberLazyListState(initialFirstVisibleItemIndex = (categories.indexOfFirst { it.id == selected } - 2).coerceAtLeast(0))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(RailBg)
                    .padding(vertical = 10.dp),
            ) {
                Text("Catégories", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
                LazyColumn(state = state) {
                    items(categories) { c ->
                        val sel = c.id == selected
                        Row(
                            Modifier
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .fillMaxWidth()
                                .then(if (sel) Modifier.selection(12.dp, 10.dp) else Modifier.clip(RoundedCornerShape(12.dp)))
                                .combinedClickable(
                                    onClick = { onSelect(c.id); open = false },
                                    onLongClick = onLongPress?.let { f -> { open = false; f(c) } },
                                )
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                c.name, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = Color.White, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f),
                            )
                            if (c.id == CAT_FAV) FavoriteMark(favorites) else if (c.id == CAT_HIST) HistoryMark(sel)
                        }
                    }
                    if (onAddGroup != null) item {
                        Box(
                            Modifier
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { open = false; onAddGroup() }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                            Text("+ Nouveau groupe", fontSize = 16.sp, color = AccentBright, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            }
        }
    }
}

/** Cherche l'activité qui héberge l'écran (pour changer l'orientation, la fenêtre…). */
fun Context.findActivityOrNull(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}
