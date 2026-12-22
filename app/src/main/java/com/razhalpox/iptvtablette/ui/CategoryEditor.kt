package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.razhalpox.iptvtablette.data.Category
import java.text.Normalizer

private val marks = Regex("\\p{Mn}+")
private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "")

/**
 * Écran « Organiser les catégories » : déplacer (flèches), masquer (œil), trier de A à Z,
 * revenir à l'ordre du fournisseur. Tout est enregistré immédiatement.
 */
@Composable
fun CategoryEditor(vm: AppViewModel, type: String, title: String, count: (String) -> Int, doneLabel: String = "Terminé", hint: String? = null, onClose: () -> Unit) {
    val order = remember(type) { mutableStateListOf<Category>().apply { addAll(vm.orderedCategories(type, true)) } }
    var hidden by remember(type) { mutableStateOf(vm.catHidden[type].orEmpty()) }
    var filter by remember(type) { mutableStateOf("") }

    fun save() = vm.saveCategoryLayout(type, order.map { it.id }, hidden)

    val q = plain(filter.trim())
    val shown = if (q.isEmpty()) order.toList() else order.filter { plain(it.name).contains(q) }

    fun move(c: Category, dir: Int) {
        val i = shown.indexOf(c)
        val j = i + dir
        if (i < 0 || j !in shown.indices) return
        val target = shown[j]
        order.remove(c)
        val ti = order.indexOf(target)
        order.add(if (dir > 0) ti + 1 else ti, c)
        save()
    }

    val isTv = LocalIsTv.current
    val filterFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Sur boîtier TV : la télécommande part du filtre, sinon on ne sait pas où est la sélection en arrivant
    androidx.compose.runtime.LaunchedEffect(type) { if (isTv) filterFocus.requestWhenReady() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Écran plein : même échelle que le reste de l'appli (Android remet celle de l'appareil dans les fenêtres)
    val density = androidx.compose.ui.platform.LocalDensity.current
    Dialog(
        onDismissRequest = { save(); onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density) {
        Surface(color = Bg, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            val phone = LocalIsPhone.current
            Column(Modifier.padding(if (phone) 14.dp else 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Organiser les catégories · $title", fontSize = if (phone) 19.sp else 24.sp, lineHeight = if (phone) 24.sp else 30.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { save(); onClose() }, modifier = Modifier.focusRing(24.dp)) { Text(doneLabel) }
                }
                // Tout le reste défile d'un bloc : sur téléphone, l'en-tête laisse ensuite la place à la liste
                LazyColumn(Modifier.fillMaxSize()) {
                    if (hint != null) item {
                        Text(hint, color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    item {
                        // Les boutons passent à la ligne quand l'écran est étroit (au lieu de s'écraser)
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(top = 10.dp),
                        ) {
                            OutlinedButton(modifier = Modifier.focusRing(24.dp), onClick = {
                                val sorted = order.sortedBy { plain(it.name) }
                                order.clear(); order.addAll(sorted); save()
                            }) { Text("Trier de A à Z") }
                            OutlinedButton(modifier = Modifier.focusRing(24.dp), onClick = {
                                vm.saveCategoryLayout(type, emptyList(), hidden)
                                order.clear(); order.addAll(vm.orderedCategories(type, true))
                            }) { Text("Ordre du fournisseur") }
                            OutlinedButton(modifier = Modifier.focusRing(24.dp), onClick = {
                                hidden = if (q.isEmpty()) emptySet() else hidden - shown.map { it.id }.toSet(); save()
                            }) { Text(if (q.isEmpty()) "Tout afficher" else "Afficher ces résultats") }
                            OutlinedButton(modifier = Modifier.focusRing(24.dp), onClick = {
                                hidden = hidden + shown.map { it.id }; save()
                            }) { Text(if (q.isEmpty()) "Tout masquer" else "Masquer ces résultats") }
                            // Filtre « FR » + ce bouton = ne garder que le français, en un geste
                            if (q.isNotEmpty()) {
                                Button(modifier = Modifier.focusRing(24.dp), onClick = {
                                    hidden = order.map { it.id }.toSet() - shown.map { it.id }.toSet(); save()
                                }) { Text("Garder uniquement ces résultats") }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                            ).tvKeyboard(),
                            value = filter, onValueChange = { filter = it },
                            placeholder = { Text("Filtrer (ex. FR, Sport, 4K…)") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (filter.isNotEmpty()) IconButton(modifier = Modifier.focusRing(100.dp), onClick = { filter = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                                .focusRequester(filterFocus)
                                .okShowsKeyboard(),
                        )
                    }
                    item {
                        Text(
                            "${plural(order.count { it.id !in hidden }, "affichée")} sur ${order.size}. " +
                                "L'œil masque une catégorie, les flèches la déplacent (double flèche : tout en haut / tout en bas).",
                            color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    items(shown) { c ->
                        val isHidden = c.id in hidden
                        val btn = if (phone) 38.dp else 48.dp
                        var rowFocused by remember { mutableStateOf(false) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .onFocusChanged { rowFocused = it.hasFocus }
                                .background(
                                    when {
                                        rowFocused -> Accent.copy(alpha = 0.28f)
                                        isHidden -> Color.Transparent
                                        else -> Surface1
                                    }
                                )
                                .then(if (rowFocused) Modifier.border(2.dp, AccentBright, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) else Modifier)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                hidden = if (isHidden) hidden - c.id else hidden + c.id; save()
                            }, modifier = Modifier.focusRing(btn).size(btn)) {
                                Icon(
                                    if (isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (isHidden) "Afficher" else "Masquer",
                                    tint = if (isHidden) TextDim else Accent,
                                )
                            }
                            Text(
                                c.name, fontSize = if (phone) 15.sp else 16.sp, maxLines = if (phone) 2 else 1, overflow = TextOverflow.Ellipsis,
                                color = if (isHidden) TextDim else Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            Text(count(c.id).toString(), color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = if (phone) 4.dp else 12.dp))
                            IconButton(onClick = { order.remove(c); order.add(0, c); save() }, modifier = Modifier.focusRing(btn).size(btn)) {
                                Icon(Icons.Filled.VerticalAlignTop, contentDescription = "Tout en haut")
                            }
                            IconButton(onClick = { move(c, -1); if (isTv) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up) }, modifier = Modifier.focusRing(btn).size(btn)) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Monter") }
                            IconButton(onClick = { move(c, +1); if (isTv) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }, modifier = Modifier.focusRing(btn).size(btn)) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Descendre") }
                            IconButton(onClick = { order.remove(c); order.add(c); save() }, modifier = Modifier.focusRing(btn).size(btn)) {
                                Icon(Icons.Filled.VerticalAlignBottom, contentDescription = "Tout en bas")
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        HorizontalDivider(color = Bg)
                    }
                }
            }
        }
        }
    }
}
