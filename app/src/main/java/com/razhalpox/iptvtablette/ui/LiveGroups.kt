package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Category
import com.razhalpox.iptvtablette.data.Channel

/** Une ligne d'action dans les menus (icône + texte), utilisable au doigt comme à la télécommande. */
@Composable
private fun ActionRow(icon: ImageVector, text: String, tint: Color = AccentBright, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Saisie d'un nom (renommer une catégorie, nommer un nouveau groupe). */
@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        try { focus.requestFocus() } catch (_: IllegalStateException) { }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ).tvKeyboard(),
                // Touche « OK » du clavier : valide directement
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (value.text.isNotBlank()) onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).okShowsKeyboard(),
            )
        },
        confirmButton = {
            TextButton(modifier = Modifier.focusRing(100.dp), onClick = { onConfirm(value.text) }, enabled = value.text.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Appui long sur une catégorie de TV : renommer, remettre le nom d'origine, supprimer un groupe. */
@Composable
fun CategoryActionsDialog(vm: AppViewModel, cat: Category, onDismiss: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isGroup = cat.id.startsWith(GRP_PREFIX)
    if (renaming) {
        NameDialog(if (isGroup) "Renommer le groupe" else "Renommer la catégorie", cat.name, "Renommer", onDismiss) {
            vm.renameLiveCategory(cat.id, it)
            onDismiss()
        }
        return
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Supprimer « ${cat.name} » ?") },
            text = { Text("Le groupe disparaît. Les chaînes, elles, restent dans leurs catégories habituelles.") },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.deleteGroup(cat.id); onDismiss() }) { Text("Supprimer", color = LiveRed) } },
            dismissButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
        )
        return
    }
    val original = if (isGroup) null else vm.originalLiveCategoryName(cat.id)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(cat.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ActionRow(Icons.Filled.Edit, "Renommer", modifier = Modifier.initialFocus()) { renaming = true }
                if (original != null && original != cat.name) {
                    ActionRow(Icons.Filled.Restore, "Remettre le nom d'origine ($original)") {
                        vm.renameLiveCategory(cat.id, "")
                        onDismiss()
                    }
                }
                if (isGroup) ActionRow(Icons.Filled.Delete, "Supprimer le groupe", LiveRed) { confirmDelete = true }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Appui long sur une chaîne : favori, et ajout / retrait des groupes personnalisés. */
@Composable
fun ChannelActionsDialog(vm: AppViewModel, ch: Channel, onDismiss: () -> Unit) {
    var newGroup by remember { mutableStateOf(false) }
    if (newGroup) {
        NameDialog("Nouveau groupe", "", "Créer", onDismiss) {
            vm.createGroup(it, ch.key)
            onDismiss()
        }
        return
    }
    val fav = vm.isFavorite(ch.key)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ActionRow(
                    if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (fav) "Retirer des favoris" else "Ajouter aux favoris",
                    Color(0xFFFFC94D), Modifier.initialFocus(),
                ) { vm.toggleFavorite(ch.key); onDismiss() }
                if (vm.customGroups.isNotEmpty()) {
                    Text("Mes groupes", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp))
                    // Prend la place restante : « Nouveau groupe » reste toujours visible en dessous
                    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 300.dp)) {
                        items(vm.customGroups, key = { it.id }) { g ->
                            val inIt = ch.key in g.keys
                            ActionRow(if (inIt) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, g.name) {
                                vm.toggleInGroup(g.id, ch.key)
                            }
                        }
                    }
                }
                ActionRow(Icons.Filled.Add, "Nouveau groupe avec cette chaîne…") { newGroup = true }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}
