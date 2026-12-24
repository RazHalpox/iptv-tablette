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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.razhalpox.iptvtablette.data.ChannelNames
import com.razhalpox.iptvtablette.data.ChannelSort
import com.razhalpox.iptvtablette.data.Recording
import com.razhalpox.iptvtablette.data.Recordings

/** Une ligne d'action dans les menus (icône + texte), utilisable au doigt comme à la télécommande. [state] : où en est ce réglage. */
@Composable
internal fun ActionRow(
    icon: ImageVector, text: String, tint: Color = AccentBright, modifier: Modifier = Modifier, state: String? = null, onClick: () -> Unit,
) {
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
        Column(Modifier.weight(1f)) {
            Text(text, color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (state != null) Text(state, color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
    NxDialog(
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

/** Appui long sur une catégorie de TV : ranger ou trier ses chaînes, la renommer, supprimer un groupe. */
@Composable
fun CategoryActionsDialog(vm: AppViewModel, cat: Category, onArrange: (Category) -> Unit, onDismiss: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var pin by remember { mutableIntStateOf(0) } // 1 : créer un code, 2 : le demander, avant de verrouiller
    val isGroup = cat.id.startsWith(GRP_PREFIX)
    /** La catégorie disparaît tout de suite. */
    fun lock() {
        vm.setCategoryLocked(TYPE_LIVE, cat.id, true)
        vm.relockParental()
        onDismiss()
    }
    if (pin == 1) {
        PinDialog("Créer un code parental", { pin = 0 }, { code -> vm.setPin(code); lock(); true }, "Choisis un code à 4 chiffres. Il faudra l'entrer pour revoir ce qui est verrouillé.")
        return
    }
    if (pin == 2) {
        PinDialog("Verrouiller « ${cat.name} »", { pin = 0 }, { code -> vm.checkPin(code).also { if (it) lock() } }, "Entre le code parental.")
        return
    }
    if (renaming) {
        NameDialog(if (isGroup) "Renommer le groupe" else "Renommer la catégorie", cat.name, "Renommer", onDismiss) {
            vm.renameLiveCategory(cat.id, it)
            onDismiss()
        }
        return
    }
    if (confirmDelete) {
        NxDialog(
            onDismissRequest = onDismiss,
            title = { Text("Supprimer « ${cat.name} » ?") },
            text = { Text("Le groupe disparaît. Les chaînes, elles, restent dans leurs catégories habituelles.") },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.deleteGroup(cat.id); onDismiss() }) { Text("Supprimer", color = LiveRed) } },
            dismissButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
        )
        return
    }
    if (sorting) {
        val current = vm.channelSort(cat.id)
        NxDialog(
            onDismissRequest = onDismiss,
            title = { Text("Trier les chaînes", maxLines = 1) },
            text = {
                Column {
                    // « Mon ordre » n'existe qu'une fois les chaînes rangées à la main
                    ChannelSort.entries.filter { it != ChannelSort.MANUAL || cat.id in vm.channelPrefs.orders }.forEach { s ->
                        ActionRow(
                            if (s == current) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked, s.label,
                            modifier = Modifier.initialFocus(s == current),
                        ) { vm.setChannelSort(cat.id, s); onDismiss() }
                    }
                }
            },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
        )
        return
    }
    val original = if (isGroup) null else vm.originalLiveCategoryName(cat.id)
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(cat.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActionRow(Icons.Filled.Edit, "Renommer", modifier = Modifier.initialFocus()) { renaming = true }
                if (original != null && original != cat.name) {
                    ActionRow(Icons.Filled.Restore, "Remettre le nom d'origine ($original)") {
                        vm.renameLiveCategory(cat.id, "")
                        onDismiss()
                    }
                }
                if (cat.id != CAT_RECENT) {
                    ActionRow(Icons.Filled.SortByAlpha, "Trier les chaînes…", state = vm.channelSort(cat.id).label) { sorting = true }
                    // Toutes les chaînes ensemble : bien trop long pour être rangé à la main
                    if (cat.id != CAT_ALL) ActionRow(Icons.Filled.SwapVert, "Organiser les chaînes…") { onDismiss(); onArrange(cat) }
                }
                // Catégories du fournisseur : « Organiser les catégories » et le contrôle parental permettent de revenir en arrière
                if (!isGroup && !cat.id.startsWith("__")) {
                    ActionRow(Icons.Filled.VisibilityOff, "Masquer cette catégorie") { vm.hideLiveCategory(cat.id); onDismiss() }
                    if (cat.id in vm.catLocked[TYPE_LIVE].orEmpty()) ActionRow(Icons.Filled.LockOpen, "Enlever le verrou parental") { vm.setCategoryLocked(TYPE_LIVE, cat.id, false); onDismiss() }
                    else ActionRow(Icons.Filled.Lock, "Verrouiller avec le code parental") {
                        if (vm.parentalPin.isEmpty()) pin = 1 else if (vm.parentalUnlocked) lock() else pin = 2
                    }
                }
                if (isGroup) ActionRow(Icons.Filled.Delete, "Supprimer le groupe", LiveRed) { confirmDelete = true }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

private enum class ChannelPage { MAIN, RECORD, NEW_GROUP, OPTIONS, RENAME, SHIFT, GUIDE, NEW_PIN, ASK_PIN }

/** Appui long sur une chaîne : favori, groupes personnalisés, et options (nom, masquage, verrou, guide…). */
@Composable
fun ChannelActionsDialog(vm: AppViewModel, ch: Channel, onDismiss: () -> Unit) {
    var page by remember { mutableStateOf(ChannelPage.MAIN) }

    /** La chaîne disparaît tout de suite des listes : c'est ce qu'on attend d'un verrou. */
    fun lock() {
        vm.setChannelLocked(ch.key, true)
        vm.relockParental()
        onDismiss()
    }
    when (page) {
        ChannelPage.MAIN -> ChannelMainMenu(vm, ch, { page = it }, onDismiss)
        ChannelPage.OPTIONS -> ChannelOptionsMenu(vm, ch, { page = it }, ::lock, onDismiss)
        ChannelPage.RECORD -> RecordDialog(vm, ch, onDismiss = onDismiss)
        ChannelPage.NEW_GROUP -> NameDialog("Nouveau groupe", "", "Créer", onDismiss) {
            vm.createGroup(it, ch.key)
            onDismiss()
        }
        ChannelPage.RENAME -> NameDialog("Renommer la chaîne", ch.name, "Renommer", onDismiss) {
            vm.renameChannel(ch, it)
            onDismiss()
        }
        ChannelPage.NEW_PIN -> PinDialog(
            "Créer un code parental", { page = ChannelPage.OPTIONS }, { pin -> vm.setPin(pin); lock(); true },
            "Choisis un code à 4 chiffres. Il faudra l'entrer pour revoir les chaînes et catégories verrouillées.",
        )
        ChannelPage.ASK_PIN -> PinDialog(
            "Verrouiller « ${ch.name} »", { page = ChannelPage.OPTIONS }, { pin -> vm.checkPin(pin).also { if (it) lock() } }, "Entre le code parental.",
        )
        ChannelPage.SHIFT -> ShiftDialog(vm, ch, onDismiss)
        ChannelPage.GUIDE -> GuideFromDialog(vm, ch, onDismiss)
    }
}

@Composable
private fun ChannelMainMenu(vm: AppViewModel, ch: Channel, go: (ChannelPage) -> Unit, onDismiss: () -> Unit) {
    val fav = vm.isFavorite(ch.key)
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ActionRow(
                    if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (fav) "Retirer des favoris" else "Ajouter aux favoris",
                    Color(0xFFFFC94D), Modifier.initialFocus(),
                ) { vm.toggleFavorite(ch.key); onDismiss() }
                val recordings by Recordings.active.collectAsState(remember { Recordings.list.value })
                val running = recordings.firstOrNull { it.channelKey == ch.key && it.state == Recording.State.RUNNING }
                if (running != null) ActionRow(Icons.Filled.Stop, "Arrêter l'enregistrement", LiveRed, state = "Prévu jusqu'à ${formatTime(running.stop)}") { Recordings.stop(running.id); onDismiss() }
                else ActionRow(Icons.Filled.FiberManualRecord, "Enregistrer…", LiveRed) { go(ChannelPage.RECORD) }
                ActionRow(Icons.Filled.Tune, "Options de la chaîne…") { go(ChannelPage.OPTIONS) }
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
                ActionRow(Icons.Filled.Add, "Nouveau groupe avec cette chaîne…") { go(ChannelPage.NEW_GROUP) }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
private fun ChannelOptionsMenu(vm: AppViewModel, ch: Channel, go: (ChannelPage) -> Unit, lock: () -> Unit, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    val prefs = vm.channelPrefs
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActionRow(Icons.Filled.Edit, "Renommer", modifier = Modifier.initialFocus()) { go(ChannelPage.RENAME) }
                if (ch.key in prefs.names) ActionRow(Icons.Filled.Restore, "Remettre le nom d'origine (${ch.rawName})") { vm.renameChannel(ch, ""); onDismiss() }
                ActionRow(Icons.Filled.VisibilityOff, "Masquer cette chaîne") { vm.setChannelHidden(ch.key, true); onDismiss() }
                if (ch.key in prefs.locked) ActionRow(Icons.Filled.LockOpen, "Enlever le verrou parental") { vm.setChannelLocked(ch.key, false); onDismiss() }
                else ActionRow(Icons.Filled.Lock, "Verrouiller avec le code parental") {
                    when {
                        vm.parentalPin.isEmpty() -> go(ChannelPage.NEW_PIN)
                        vm.parentalUnlocked -> lock()
                        else -> go(ChannelPage.ASK_PIN)
                    }
                }
                ActionRow(Icons.Filled.Schedule, "Décaler son guide TV", state = prefs.shifts[ch.key]?.let { shiftLabel(it) }) { go(ChannelPage.SHIFT) }
                ActionRow(Icons.Filled.DateRange, "Guide d'une autre chaîne…", state = prefs.guideFrom[ch.key]?.let { vm.channelOf(it)?.name }) { go(ChannelPage.GUIDE) }
                ActionRow(Icons.AutoMirrored.Filled.OpenInNew, "Ouvrir dans un autre lecteur") {
                    vm.leaving = true
                    val problem = com.razhalpox.iptvtablette.player.openInOtherPlayer(context, vm.liveUrl(ch, vm.prefersAltFormat(ch)), ch.name)
                    if (problem == null) onDismiss() else { vm.leaving = false; notice = problem }
                }
                notice?.let { Text(it, color = LiveRed, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Décalage du guide d'une seule chaîne, avec le programme en cours pour vérifier tout de suite. */
@Composable
private fun ShiftDialog(vm: AppViewModel, ch: Channel, onDismiss: () -> Unit) {
    val shift = vm.channelPrefs.shifts[ch.key] ?: 0
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guide TV de ${ch.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val now = vm.nowProgramme(ch)
                Text(
                    if (now == null) "Pas de programme annoncé en ce moment." else "En ce moment : ${now.title} (${formatTime(now.start)} – ${formatTime(now.stop)})",
                    color = TextDim, fontSize = 15.sp, lineHeight = 21.sp,
                )
                Stepper(
                    shiftLabel(shift), { vm.setChannelShift(ch.key, shift - 30) }, { vm.setChannelShift(ch.key, shift + 30) },
                    Modifier.padding(top = 18.dp), firstFocus = true,
                )
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Choix de la chaîne dont [ch] prend le guide TV (« TF1 4K » sans programmes → ceux de « TF1 »). */
@Composable
private fun GuideFromDialog(vm: AppViewModel, ch: Channel, onDismiss: () -> Unit) {
    // Le mot proposé est sélectionné : on tape directement par-dessus
    var query by remember { mutableStateOf(ChannelNames.clean(ch.rawName).substringBefore(' ').let { TextFieldValue(it, TextRange(0, it.length)) }) }
    val found = remember(query.text, vm.epg) { vm.channelsWithGuide(query.text).filter { it.key != ch.key } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guide TV de ${ch.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("Prendre le guide de…") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ).tvKeyboard(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).okShowsKeyboard(),
                )
                if (found.isEmpty()) Text("Aucune chaîne avec un guide ne porte ce nom.", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
                LazyColumn(Modifier.weight(1f, fill = false).padding(top = 6.dp)) {
                    items(found, key = { it.key }) { c ->
                        ActionRow(Icons.Filled.DateRange, c.name, state = vm.nowProgramme(c)?.title) { vm.setGuideFrom(ch.key, c.key); onDismiss() }
                    }
                }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
        dismissButton = if (ch.key !in vm.channelPrefs.guideFrom) null else {
            { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.setGuideFrom(ch.key, null); onDismiss() }) { Text("Reprendre le sien") } }
        },
    )
}
