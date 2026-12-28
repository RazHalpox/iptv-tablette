@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.razhalpox.iptvtablette.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.razhalpox.iptvtablette.Autostart
import com.razhalpox.iptvtablette.R
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Section(val title: String, val icon: ImageVector) {
    GENERAL("Général", Icons.Filled.Tune),
    PLAYLISTS("Listes de lecture", Icons.AutoMirrored.Filled.List),
    EPG("Guide TV (EPG)", Icons.Filled.DateRange),
    APPEARANCE("Apparence", Icons.Filled.Palette),
    PLAYER("Lecteur", Icons.Filled.PlayCircle),
    RECORDINGS("Enregistrements", Icons.Filled.FiberManualRecord),
    TOUCH("Commandes", Icons.Filled.TouchApp),
    PARENTAL("Contrôle parental", Icons.Filled.Lock),
    ADVANCED("Paramètres avancés", Icons.Filled.Build),
    ABOUT("À propos", Icons.Filled.Info),
}

private val HOURS = listOf(0, 6, 12, 24, 48)
/** « 12 h » ; 0 : à chaque lancement de l'appli. */
private fun hoursLabel(h: Int) = if (h == 0) "À chaque lancement" else "$h h"
private val PAST_DAYS = listOf(1, 2, 3, 5, 7)
private val fullDate = SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var section by rememberSaveable { mutableStateOf(Section.GENERAL) }
    if (LocalIsPhone.current) {
        // Téléphone : rubriques en onglets en haut, contenu en dessous
        Column(Modifier.fillMaxSize()) {
            Text("Réglages", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp))
            // La rubrique choisie reste entière à l'écran
            val tabs = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(section) { tabs.animateScrollToItem((section.ordinal - 1).coerceAtLeast(0)) }
            androidx.compose.foundation.lazy.LazyRow(
                state = tabs,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Section.entries) { s -> NxChip(s.title, { section = s }, filled = s == section) }
            }
            // Chaque rubrique a son propre défilement : en changer ramène en haut
            androidx.compose.runtime.key(section) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SectionContent(vm, section)
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        // Rubriques
        val sectionFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        FocusContentOnOk(vm, sectionFocus)
        CapTextScale {
            LazyColumn(
                Modifier
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                    .width(300.dp)
                    .fillMaxHeight()
                    .panel(18.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp),
            ) {
                item {
                    Text("Réglages", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 22.dp, top = 20.dp, bottom = 14.dp))
                }
                items(Section.entries) { s ->
                    val sel = s == section
                    // Les dix rubriques tiennent à l'écran sans défiler, « À propos » comprise
                    Row(
                        Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .fillMaxWidth()
                            .then(if (sel) Modifier.focusRequester(sectionFocus) else Modifier)
                            .then(if (sel) Modifier.selection(14.dp, 12.dp) else Modifier.clip(RoundedCornerShape(14.dp)))
                            .clickable { section = s }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, contentDescription = null, tint = if (sel) Color.White else Color(0xFFDCE3EC), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(
                            s.title, fontSize = 17.sp, modifier = Modifier.weight(1f),
                            color = Color.White,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        // Contenu de la rubrique
        androidx.compose.runtime.key(section) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 24.dp)
                    .widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(section.title, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(bottom = 14.dp))
                SectionContent(vm, section)
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun SectionContent(vm: AppViewModel, section: Section) {
    when (section) {
        Section.GENERAL -> GeneralSection(vm)
        Section.PLAYLISTS -> PlaylistsSection(vm)
        Section.EPG -> EpgSection(vm)
        Section.APPEARANCE -> AppearanceSection(vm)
        Section.PLAYER -> PlayerSection(vm)
        Section.RECORDINGS -> RecordingsSection(vm)
        Section.TOUCH -> TouchSection(vm)
        Section.PARENTAL -> ParentalSection(vm)
        Section.ADVANCED -> AdvancedSection(vm)
        Section.ABOUT -> AboutSection(vm)
    }
}

// ======================= Briques communes =======================

@Composable
internal fun Group(title: String) {
    Text(
        title, color = AccentBright, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
private fun SetSwitch(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .card(16.dp)
            .clickable { onChange(!checked) }
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (subtitle != null) Text(subtitle, color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(16.dp))
        Switch(
            checked = checked, onCheckedChange = null, // c'est toute la ligne qui se touche ou se valide
            colors = SwitchDefaults.colors(
                checkedTrackColor = Accent, checkedThumbColor = Color.White, checkedBorderColor = AccentBright,
                uncheckedTrackColor = P.switchTrack, uncheckedThumbColor = P.mutedText, uncheckedBorderColor = P.mutedBorder,
            ),
        )
    }
}

@Composable
private fun SetChoice(title: String, subtitle: String?, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SetFrame(title, subtitle) { ChoiceBar(options, selected, onSelect) }
}

/** Cadre d'un réglage : titre, explication, puis les choix. */
@Composable
private fun SetFrame(title: String, subtitle: String?, choices: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .card(16.dp)
            .padding(horizontal = 22.dp, vertical = 16.dp)
    ) {
        Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        if (subtitle != null) Text(subtitle, color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(12.dp))
        choices()
    }
}

@Composable
internal fun SetAction(title: String, subtitle: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .card(16.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = if (danger) Color(0xFFFF7B7B) else Color.White)
            if (subtitle != null) Text(subtitle, color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White)
    }
}

/** Réglage qu'on change pas à pas (− valeur +). */
@Composable
private fun SetStepper(title: String, subtitle: String?, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (subtitle != null) Text(subtitle, color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
    val frame = Modifier.fillMaxWidth().padding(vertical = 3.dp).card(16.dp).padding(horizontal = 22.dp, vertical = 16.dp)
    if (LocalIsPhone.current) Column(frame) {
        text(Modifier)
        Stepper(value, onMinus, onPlus, Modifier.padding(top = 12.dp))
    } else Row(frame, verticalAlignment = Alignment.CenterVertically) {
        text(Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Stepper(value, onMinus, onPlus)
    }
}

@Composable
private fun SetInfo(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, color = TextDim, fontSize = 15.sp, modifier = Modifier.width(if (LocalIsPhone.current) 150.dp else 190.dp).padding(end = 12.dp))
        Text(value, fontSize = 15.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    NxDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(title) },
        text = { Text(text, lineHeight = 22.sp) },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = LiveRed) } },
        dismissButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}

// ======================= Rubriques =======================

@Composable
private fun GeneralSection(vm: AppViewModel) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    // Droit de s'ouvrir toute seule : relu en revenant de la page d'Android où on le donne
    var allowed by remember { mutableStateOf(Autostart.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Autostart.allowed(context) }
    var askRight by remember { mutableStateOf(false) }
    var noPage by remember { mutableStateOf(false) }

    Group("Démarrage")
    SetSwitch(
        "Démarrer sur la dernière chaîne regardée",
        "Au lancement de Lunar TV, la dernière chaîne s'ouvre directement.",
        vm.startOnLastChannel,
    ) { vm.setStartOnLastChannelPref(it) }
    SetSwitch("Ouvrir Lunar TV quand l'appareil s'allume", null, vm.startOnBoot) { vm.setStartOnBootPref(it); if (it && !allowed) askRight = true }
    if (isTv) {
        SetSwitch(
            "Ouvrir Lunar TV quand le boîtier sort de veille", null, vm.startOnWake,
        ) { vm.setStartOnWakePref(it); if (it && !allowed) askRight = true }
    }
    if ((vm.startOnBoot || vm.startOnWake) && !allowed) {
        SetAction("Autorisation manquante", "Sans elle, Android empêche Lunar TV de s'ouvrir toute seule. Choisis cette ligne pour la donner.", danger = true) { askRight = true }
    }
    SetSwitch("Deux appuis sur Retour pour quitter", "Évite de fermer l'appli par erreur depuis l'accueil", vm.confirmExit) { vm.setConfirmExitPref(it) }
    if (remember { com.razhalpox.iptvtablette.player.pipSupported(context) }) {
        SetSwitch(
            "Continuer dans une petite fenêtre", "Touche Accueil pendant la lecture : la vidéo reste affichée par-dessus les autres applis.", vm.pipOnHome,
        ) { vm.setPipOnHomePref(it) }
    }
    if (askRight) {
        NxDialog(
            onDismissRequest = { askRight = false }, title = { Text("Une autorisation à donner") },
            text = {
                Text(
                    if (noPage) "Cet appareil ne propose pas ce réglage : Android ne laissera pas Lunar TV s'ouvrir toute seule."
                    else "Pour s'ouvrir toute seule, Lunar TV a besoin du droit « Afficher par-dessus les autres applis ». Sur la page qui s'ouvre, choisis Lunar TV puis active-le.",
                    lineHeight = 22.sp,
                )
            },
            confirmButton = {
                TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = {
                    if (noPage) { askRight = false; noPage = false }
                    else if (Autostart.askPermission(context)) askRight = false else noPage = true
                }) { Text(if (noPage) "Fermer" else "Ouvrir la page") }
            },
            dismissButton = if (noPage) null else { { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { askRight = false }) { Text("Plus tard") } } },
        )
    }

    Group("Playlist")
    SetChoice(
        "Mise à jour automatique de la playlist",
        "La liste des chaînes, films et séries est retéléchargée après ce délai.",
        HOURS.map { hoursLabel(it) }, HOURS.indexOf(vm.playlistUpdateHours).coerceAtLeast(0),
    ) { vm.setPlaylistUpdateHoursPref(HOURS[it]) }
    SetAction("Mettre à jour la playlist maintenant") { vm.refresh(force = true) }
    // Fichiers laissés par l'ancienne fonction de téléchargement : effaçables d'un geste
    var oldSize by remember { mutableStateOf(vm.oldDownloadsSize()) }
    if (oldSize > 0) {
        SetAction("Effacer les anciens téléchargements (${"%.1f".format(oldSize / 1_073_741_824.0)} Go)") {
            vm.deleteOldDownloads()
            oldSize = vm.oldDownloadsSize()
        }
    }
    BackupSettings(vm)
}

/** État du compte, envoyé en anglais par le fournisseur. */
private fun accountStatus(s: String): String = when (s.trim().lowercase()) {
    "active" -> "Actif"
    "expired" -> "Expiré"
    "banned" -> "Bloqué"
    "disabled" -> "Désactivé"
    "trial" -> "Essai"
    else -> s
}

/** Bouton « Enregistrer » qui confirme : sans retour visible, on ne savait pas si l'appui avait compté. */
@Composable
private fun SaveButton(label: String, onSave: () -> Unit) {
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(saved) { if (saved) { kotlinx.coroutines.delay(2500); saved = false } }
    FilledButton(modifier = Modifier.padding(top = 4.dp).focusRing(100.dp), onClick = { onSave(); saved = true }) {
        if (saved) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(if (saved) "Enregistré" else label)
    }
}

/** Champ de lien ou de texte technique : sans correcteur automatique, « OK » du clavier enregistre. */
@Composable
private fun techKeyboard(uri: Boolean) = androidx.compose.foundation.text.KeyboardOptions(
    keyboardType = if (uri) androidx.compose.ui.text.input.KeyboardType.Uri else androidx.compose.ui.text.input.KeyboardType.Text,
    autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done,
).tvKeyboard()

@Composable
private fun PlaylistsSection(vm: AppViewModel) {
    var toDelete by remember { mutableStateOf(-1) }
    vm.playlists.forEachIndexed { i, p ->
        val active = i == vm.activeIndex
        val cat = vm.catalog
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (active) Accent.copy(alpha = 0.14f) else Surface1)
                .border(1.dp, if (active) Accent else Color.Transparent, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (active) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null, tint = if (active) AccentText else TextDim,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.displayName(), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (active && cat != null) "Chaînes : ${cat.channels.size}, films : ${cat.movies.size}, séries : ${cat.series.size}"
                        else if (p.isXtream) "Xtream Codes · ${p.user}" else "Lien M3U",
                        color = TextDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (active) {
                vm.account?.let { a ->
                    Spacer(Modifier.height(8.dp))
                    if (a.status.isNotBlank()) SetInfo("Statut", accountStatus(a.status))
                    SetInfo("Expiration", if (a.expiration > 0) SimpleDateFormat("d MMMM yyyy", Locale.FRANCE).format(Date(a.expiration)) else "Illimitée")
                    if (a.maxConnections.isNotBlank()) SetInfo("Connexions", "${a.activeConnections.ifBlank { "0" }} / ${a.maxConnections}")
                }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!active) FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.setActivePlaylist(i) }) { Text("Activer") }
                if (active) FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.refresh(force = true) }, enabled = vm.loadingMessage == null) { Text("Mettre à jour") }
                OutlinedButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.error = null; vm.navigate(Screen.Setup(i)) }) { Text("Modifier") }
                if (i > 0) OutlinedButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.movePlaylist(i, -1) }) { Text("Monter") }
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = { toDelete = i }) { Text("Supprimer", color = LiveRed) }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    SetAction("Ajouter une liste de lecture", "Xtream Codes ou lien M3U") { vm.error = null; vm.navigate(Screen.Setup(-1)) }
    SetAction("Trier les catégories de cette playlist", "Bilan de la playlist, puis ce que tu gardes en TV, films et séries") { vm.sortWizard = 1 }

    Group("Chaînes")
    SetSwitch(
        "Nettoyer les noms des chaînes", "« FR| TF1 FHD » devient « TF1 FHD ». Un nom que tu as choisi toi-même n'est pas touché.", vm.cleanNames,
    ) { vm.setCleanNamesPref(it) }
    var showHidden by remember { mutableStateOf(false) }
    val hidden = remember(vm.channelPrefs, vm.catalog) { vm.hiddenChannels() }
    // La ligne reste là même vide : la sélection de la télécommande y revient en fermant la fenêtre
    SetAction(
        if (hidden.isEmpty()) "Chaînes masquées" else "Chaînes masquées (${hidden.size})",
        if (hidden.isEmpty()) "Aucune. Pour en masquer une : appui long dessus, puis « Options de la chaîne »" else "Pour les afficher à nouveau",
    ) { showHidden = hidden.isNotEmpty() }
    LaunchedEffect(hidden.isEmpty()) { if (hidden.isEmpty()) showHidden = false }
    if (showHidden && hidden.isNotEmpty()) HiddenChannelsDialog(vm, hidden) { showHidden = false }

    if (toDelete >= 0) {
        val name = vm.playlists.getOrNull(toDelete)?.displayName() ?: ""
        ConfirmDialog(
            "Supprimer « $name » ?", "La playlist sera retirée de Lunar TV. Tes favoris restent enregistrés.", "Supprimer",
            onConfirm = { vm.deletePlaylist(toDelete) }, onDismiss = { toDelete = -1 },
        )
    }
}

@Composable
private fun HiddenChannelsDialog(vm: AppViewModel, channels: List<com.razhalpox.iptvtablette.data.Channel>, onDismiss: () -> Unit) {
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chaînes masquées") },
        text = {
            Column {
                Text("Choisis une chaîne pour l'afficher à nouveau.", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(channels, key = { it.key }) { ch ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.setChannelHidden(ch.key, false) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelLogo(ch.logo, ch.name, 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(ch.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.Visibility, contentDescription = "Afficher", tint = AccentBright)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.showAllChannels(); onDismiss() }) { Text("Tout réafficher") } },
    )
}

/** « + 1 h 30 », « − 30 min », « Aucun ». */
internal fun shiftLabel(minutes: Int): String {
    if (minutes == 0) return "Aucun"
    val m = kotlin.math.abs(minutes)
    val t = if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 == 0) "" else " ${m % 60}"
    return (if (minutes > 0) "+ " else "− ") + t
}

@Composable
private fun EpgSection(vm: AppViewModel) {
    val c = vm.config
    Group("Statut")
    Hint(
        when {
            vm.epgLoading -> "Mise à jour du guide en cours…"
            vm.epgUpdatedAt > 0 -> "Guide à jour pour ${plural(vm.epg.size, "chaîne")}, téléchargé le ${fullDate.format(Date(vm.epgUpdatedAt))}."
            else -> "Aucun guide chargé pour le moment."
        }
    )
    Group("Source")
    var epg by rememberSaveable(vm.config) { mutableStateOf(c?.epgUrl ?: "") }
    var epg2 by rememberSaveable(vm.config) { mutableStateOf(c?.epgUrl2 ?: "") }
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val save = { kb?.hide(); vm.updateUserAgentAndEpg(c?.userAgent ?: "", epg.trim(), epg2.trim()); vm.refreshEpg() }
    OutlinedTextField(
        keyboardOptions = techKeyboard(uri = true),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
        value = epg, onValueChange = { epg = it },
        label = { Text("Lien du guide TV (vide = celui du fournisseur)") },
        singleLine = true, modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
    )
    OutlinedTextField(
        keyboardOptions = techKeyboard(uri = true),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
        value = epg2, onValueChange = { epg2 = it },
        label = { Text("Deuxième guide TV (facultatif)") },
        singleLine = true, modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
    )
    Hint("Le deuxième guide complète le premier, pour les chaînes qui n'y sont pas.")
    SaveButton("Enregistrer les sources") { save() }
    Group("Horaires")
    SetStepper(
        "Décaler tout le guide", "Si tous les programmes sont annoncés une heure trop tôt ou trop tard. Pour une seule chaîne : appui long dessus.",
        shiftLabel(vm.channelPrefs.guideShift), { vm.setGuideShift(vm.channelPrefs.guideShift - 30) }, { vm.setGuideShift(vm.channelPrefs.guideShift + 30) },
    )
    Group("Conservation et mise à jour")
    SetChoice(
        "Jours passés à garder",
        "Pour revoir les programmes passés (replay). Plus de jours = plus de mémoire utilisée.",
        PAST_DAYS.map { if (it == 1) "1 jour" else "$it jours" }, PAST_DAYS.indexOf(vm.epgPastDays).coerceAtLeast(0),
    ) { vm.setEpgPastDaysPref(PAST_DAYS[it]) }
    SetChoice(
        "Mise à jour automatique du guide", null,
        HOURS.map { hoursLabel(it) }, HOURS.indexOf(vm.epgUpdateHours).coerceAtLeast(0),
    ) { vm.setEpgUpdateHoursPref(HOURS[it]) }
    SetAction("Mettre à jour le guide maintenant") { vm.refreshEpg() }
    SetAction("Effacer le guide", "Supprime le guide enregistré sur cet appareil", danger = true) { vm.clearEpgCache() }
}

@Composable
private fun AppearanceSection(vm: AppViewModel) {
    SetChoice(
        "Taille du texte", null,
        listOf("Petite", "Moyenne", "Grande", "Très grande"), vm.textScale,
    ) { vm.setTextScalePref(it) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .card(16.dp)
            .padding(horizontal = 22.dp, vertical = 16.dp)
    ) {
        Text("Couleur du thème", fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(
            "Change toute l'appli : fonds, menu, panneaux et reflets. « Cosmos » reprend les couleurs du logo Lunar TV, « Azur » marie bleu et jaune, « Miel » le miel et le violet. « Noir violet » et « Noir bleu » ont un fond entièrement noir.",
            color = Color(0xFFC9D1DC), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ACCENTS.forEachIndexed { i, (name, color) ->
                val sel = vm.accentIndex == i
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { vm.setAccentPref(i) }
                        .widthIn(min = if (LocalIsPhone.current) 62.dp else 80.dp) // « Noir violet » : des colonnes bien alignées
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .then(swatchFor(color)?.let { Modifier.background(it) } ?: Modifier.background(color))
                            // Pastilles à moitié noires : un filet les détache du fond de la carte
                            .border(if (sel) 3.dp else 1.5.dp, if (sel) Color.White else if (color == NoirViolet || color == NoirBlue) P.mutedBorder else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sel) Icon(Icons.Filled.Check, contentDescription = null, tint = checkColor(color))
                    }
                    Text(name, fontSize = 13.sp, color = if (sel) Color.White else TextDim, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
    Group("Listes de chaînes")
    SetSwitch("Afficher « Toutes les chaînes »", "En tête des catégories de TV en direct", vm.liveHeads and 1 != 0) { vm.setLiveHeadPref(1, it) }
    SetSwitch("Afficher « Favoris »", "En tête des catégories de TV en direct", vm.liveHeads and 2 != 0) { vm.setLiveHeadPref(2, it) }
    SetSwitch("Afficher « Récentes »", "En tête des catégories de TV en direct", vm.liveHeads and 4 != 0) { vm.setLiveHeadPref(4, it) }
    SetSwitch("Afficher les numéros de chaîne", null, vm.showChannelNumbers) { vm.setShowChannelNumbersPref(it) }
    SetSwitch("Afficher le programme suivant", "Sous le programme en cours, dans la liste des chaînes", vm.showNextProgramme) {
        vm.setShowNextProgrammePref(it)
    }
}

@Composable
private fun PlayerSection(vm: AppViewModel) {
    Group("Langues")
    SetChoice(
        "Langue audio préférée",
        "Choisie automatiquement quand un film, un épisode ou une chaîne propose plusieurs langues (MULTI).",
        listOf("Comme le fichier", "Français", "Anglais (VO)"), vm.audioLang,
    ) { vm.setAudioLangPref(it) }
    SetChoice(
        "Sous-titres",
        "« Si VO » : sous-titres français seulement quand l'audio n'est pas en français (idéal pour la VOSTFR).",
        listOf("Comme le fichier", "Désactivés", "Français", "Français si VO"), vm.subtitleMode,
    ) { vm.setSubtitleModePref(it) }
    Group("Pendant la lecture")
    SetChoice(
        "Masquer les commandes après", null,
        PANEL_SECONDS.map { "$it s" }, PANEL_SECONDS.indexOf(vm.panelSeconds).coerceAtLeast(0),
    ) { vm.setPanelSecondsPref(PANEL_SECONDS[it]) }
    SetSwitch("Horloge", "L'heure reste affichée en haut à droite de l'image", vm.playerClock) { vm.setPlayerClockPref(it) }
    Group("Son")
    SetSwitch(
        "Préférer le son multicanal", "Choisit la piste 5.1 ou 7.1 quand il y en a une dans la bonne langue (barre de son, ampli)", vm.preferSurround,
    ) { vm.setPreferSurroundPref(it) }
    SetChoice(
        "Dolby et DTS",
        "« Vers l'ampli » envoie le son tel quel à une barre de son ou un ampli qui sait le lire. « Décodé ici » évite les coupures si le tien n'y arrive pas.",
        listOf("Automatique", "Vers l'ampli", "Décodé ici"), vm.soundOutput.coerceIn(0, 2),
    ) { vm.setSoundOutputPref(it) }
    SetStepper(
        "Décalage du son", "Voix en avance sur les lèvres : +. Voix en retard : −. Se change aussi pendant la lecture.",
        com.razhalpox.iptvtablette.player.delayLabel(vm.audioDelayMs), { vm.setAudioDelayPref(vm.audioDelayMs - 50) }, { vm.setAudioDelayPref(vm.audioDelayMs + 50) },
    )
    Group("Guide TV")
    run {
        val steps = listOf(100, 90, 80, 70, 60, 50)
        SetChoice(
            "Opacité du guide",
            "S'applique au guide TV et à la liste des chaînes. En dessous de 100 %, la vidéo reste en plein écran derrière le guide.",
            steps.map { "$it %" }, steps.indexOf(vm.guideOpacity).coerceAtLeast(0),
        ) { vm.setGuideOpacityPref(steps[it]) }
    }
    if (LocalIsTv.current) {
        Group("Image")
        SetSwitch(
            "Fréquence d'image automatique (AFR)",
            "La télé passe en 50 Hz pour les chaînes françaises, en 24 Hz pour un film… pour une image sans saccade. Un court écran noir peut apparaître quand la fréquence change.",
            vm.afrEnabled,
        ) { vm.setAfrPref(it) }
    }
    Group("Séries")
    SetSwitch(
        "Épisode suivant automatique",
        "À la fin d'un épisode, le suivant se lance après un compte à rebours de 10 secondes.",
        vm.autoNextEpisode,
    ) { vm.setAutoNextEpisodePref(it) }
    SetChoice(
        "Génériques",
        "Le résumé, le générique de début et celui de fin, quand leur minutage est connu. S'il y a une scène après le générique de fin, on y va directement.",
        listOf("Bouton « Passer »", "Automatique", "Désactivé"), vm.skipIntroMode.coerceIn(0, 2),
    ) { vm.setSkipIntroModePref(it) }
    Group("Moteur de lecture")
    SetChoice(
        "Chaînes en direct",
        "En automatique, VLC prend le relais quand une chaîne ne démarre pas, et l'appli s'en souvient.",
        listOf("Automatique", "ExoPlayer", "VLC"), listOf("auto", "exo", "vlc").indexOf(vm.liveEngine).coerceAtLeast(0),
    ) { vm.setLiveEnginePref(listOf("auto", "exo", "vlc")[it]) }
    SetChoice(
        "Films et séries", null,
        listOf("ExoPlayer", "VLC"), if (vm.vodEngine == "vlc") 1 else 0,
    ) { vm.setVodEnginePref(if (it == 1) "vlc" else "exo") }
    Hint("ExoPlayer démarre plus vite. VLC lit presque tout et corrige les images entrelacées (1080i) des chaînes FHD.")
    SetChoice(
        "Désentrelacement (VLC)",
        "« Fluide » donne 50 images par seconde : bien plus net en mouvement, idéal pour le sport.",
        listOf("Désactivé", "Standard", "Fluide (50 i/s)"), vm.deinterlaceMode,
    ) { vm.setDeinterlacePref(it) }
    SetSwitch(
        "Décodage matériel avec VLC",
        "À désactiver seulement si l'image reste noire ou saccade avec VLC (utilise plus la batterie).",
        vm.vlcHardware,
    ) { vm.setVlcHardwarePref(it) }
    SetSwitch(
        "Son décodé par l'appli avec ExoPlayer", "À essayer si une chaîne n'a pas de son, ou un son qui grésille.", vm.softAudio,
    ) { vm.setSoftAudioPref(it) }
    SetSwitch(
        "Image décodée par l'appli avec ExoPlayer", "À essayer si l'image reste noire ou verte. Demande plus de puissance : à éviter en 4K.", vm.softVideo,
    ) { vm.setSoftVideoPref(it) }

    SetChoice(
        "Ouvrir dans une autre appli", "VLC, MX Player… Lunar TV ne peut alors plus retenir où tu en étais.",
        listOf("Jamais", "Films et séries", "Tout"), vm.otherPlayer.coerceIn(0, 2),
    ) { vm.setOtherPlayerPref(it) }

    Group("Flux")
    SetChoice(
        "Format des chaînes (Xtream)", "Si une chaîne ne démarre pas, l'appli essaie aussi l'autre format.",
        listOf("MPEG-TS (conseillé)", "HLS"), if (vm.liveFormat == "m3u8") 1 else 0,
    ) { vm.setLiveFormatPref(if (it == 1) "m3u8" else "ts") }
    SetChoice(
        "Mémoire tampon",
        "Plus grande = moins de coupures sur un Wi-Fi faible, mais le zapping est un peu plus lent.",
        listOf("Petite", "Moyenne", "Grande"), vm.bufferSize,
    ) { vm.setBufferSizePref(it) }
    SetChoice(
        "Format d'image par défaut", null,
        listOf("Adapter", "Étirer", "Zoom", "16:9", "4:3"), vm.defaultResize.coerceIn(0, 4),
    ) { vm.setDefaultResizePref(it) }

    Group("Sous-titres")
    SubtitleStyleControls(vm, showPreview = true)
}

@Composable
private fun RecordingsSection(vm: AppViewModel) {
    val context = LocalContext.current
    Hint("Appui long sur une chaîne, puis « Enregistrer… », ou choisis un programme à venir dans le guide. Tu retrouves tout dans TV en direct → « Enregistrements ».")
    Group("Où les ranger")
    // Relu à chaque retour dans l'appli : une clé USB a pu être branchée
    var places by remember { mutableStateOf(com.razhalpox.iptvtablette.data.RecordingPlace.all(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { places = com.razhalpox.iptvtablette.data.RecordingPlace.all(context) }
    val chosen = places.indexOfFirst { it.dir.path == vm.recordingDir }.coerceAtLeast(0)
    SetChoice(
        "Emplacement", "Compte environ 3 Go par heure en HD. Ils sont effacés si tu désinstalles l'appli.",
        places.map { "${it.label} (${sizeLabel(it.free)} libres)" }, chosen,
    ) { vm.setRecordingDirPref(places[it].dir.path) }
    if (places.size == 1) Hint("Branche une clé USB ou un disque sur l'appareil pour pouvoir le choisir ici.")
    Group("Programmes du guide")
    SetStepper(
        "Commencer avant", "Si le programme démarre en avance", if (vm.recordBefore == 0) "À l'heure" else "${vm.recordBefore} min",
        { vm.setRecordBeforePref((vm.recordBefore - 1).coerceAtLeast(0)) }, { vm.setRecordBeforePref((vm.recordBefore + 1).coerceAtMost(30)) },
    )
    SetStepper(
        "Continuer après", "Si le programme finit en retard", if (vm.recordAfter == 0) "À l'heure" else "${vm.recordAfter} min",
        { vm.setRecordAfterPref((vm.recordAfter - 5).coerceAtLeast(0)) }, { vm.setRecordAfterPref((vm.recordAfter + 5).coerceAtMost(60)) },
    )
    Group("Rappels")
    val steps = listOf(0, 1, 2, 5, 10, 15)
    SetChoice(
        "Me prévenir", null, steps.map { if (it == 0) "À l'heure" else "$it min avant" }, steps.indexOf(vm.reminderMinutes).coerceAtLeast(0),
    ) { vm.setReminderMinutesPref(steps[it]) }
    Hint("Un enregistrement compte comme une lecture chez ton fournisseur. L'appareil doit être allumé ou en veille, pas éteint.")
}

@Composable
private fun TouchSection(vm: AppViewModel) {
    if (LocalIsTv.current) RemoteSettings(vm) else TouchSettings(vm)
}

/** Boîtier TV : touches à apprendre, pas du saut, et rappel de ce que fait chaque touche. */
@Composable
private fun RemoteSettings(vm: AppViewModel) {
    var learning by remember { mutableStateOf(0) } // 1 = Guide, 2 = Favoris
    var other by remember { mutableStateOf<RemoteAction?>(null) } // autre action dont on apprend la touche
    SetAction(
        "Touche Guide",
        if (vm.guideKeyCode != 0) "Apprise : ${keyName(vm.guideKeyCode)} · ouvre le guide TV"
        else "Touche standard. Si le guide ne s'ouvre pas, choisis cette ligne puis appuie sur la touche Guide de ta télécommande.",
    ) { learning = 1 }
    SetAction(
        "Touche Favoris",
        if (vm.favKeyCode != 0) "Apprise : ${keyName(vm.favKeyCode)} · ajoute ou retire la chaîne des favoris"
        else "Choisis cette ligne puis appuie sur la touche Favoris de ta télécommande.",
    ) { learning = 2 }
    if (learning != 0) {
        KeyLearnDialog(
            title = if (learning == 1) "Appuie sur la touche Guide" else "Appuie sur la touche Favoris",
            onKey = { code -> if (learning == 1) vm.setGuideKeyPref(code) else vm.setFavKeyPref(code); learning = 0 },
            onReset = { if (learning == 1) vm.setGuideKeyPref(0) else vm.setFavKeyPref(0); learning = 0 },
            onDismiss = { learning = 0 },
        )
    }
    other?.let { a ->
        KeyLearnDialog(
            title = "${a.label} : appuie sur la touche", onKey = { code -> vm.setOtherKey(a, code); other = null },
            onReset = { vm.setOtherKey(a, 0); other = null }, onDismiss = { other = null }, resetLabel = "Aucune touche",
        )
    }
    SeekStepChoice(vm, "Saut avant / arrière (◀ ▶)", "Pour les films, séries et replays : flèches gauche et droite pendant la lecture. Se change aussi dans les commandes du lecteur. Sur la barre de lecture, c'est toujours 1 minute.")
    Group("Autres touches")
    Hint("Les touches de couleur ou celles qui ne servent à rien peuvent lancer une fonction pendant la lecture.")
    RemoteAction.entries.forEach { a ->
        SetAction(a.label, vm.otherKeys[a.name]?.let { "Apprise : ${keyName(it)}" } ?: "Aucune touche") { other = a }
    }
    Group("Rappel des touches pendant la lecture")
    Hint(
        "En direct :\n" +
            "• OK : guide TV, avec la chaîne en petit · ◀ : liste des chaînes\n" +
            "• ▲ ▼ : commandes (favori, replay, sous-titres, format, ⋮ plus de fonctions)\n" +
            "• CH+ / CH− : changer de chaîne · Chiffres : aller à un numéro\n" +
            "• Info : programme en cours et suivant\n\n" +
            "Films et séries :\n" +
            "• OK : pause · ◀ ▶ : reculer ou avancer · ▲ ▼ : commandes\n" +
            "• Barre de lecture (▼ deux fois) : ◀ ▶ avancent d'une minute, et la font défiler si on les maintient\n" +
            "• Pendant un saut : OK pour y aller tout de suite, Retour pour l'annuler\n\n" +
            "Dans les listes :\n" +
            "• Appui long sur OK : menu de la chaîne, de la catégorie, de l'affiche (favori, vu) ou de l'épisode (vu)\n\n" +
            "Dans le guide :\n" +
            "• OK sur un programme à venir : rappel, enregistrement\n" +
            "• Appui long sur OK : le même menu pour les autres programmes"
    )
}

@Composable
private fun SeekStepChoice(vm: AppViewModel, title: String, subtitle: String) {
    SetFrame(title, subtitle) {
        // Les secondes, puis les minutes
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SEEK_STEPS.partition { it < 60 }.toList().forEach { steps ->
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    steps.forEach { NxChip(seekStepLabel(it), { vm.setSeekStepPref(it) }, filled = it == vm.seekStepSeconds) }
                }
            }
        }
    }
}

/** Tablette et téléphone : gestes sur l'image. */
@Composable
private fun TouchSettings(vm: AppViewModel) {
    SetChoice(
        "Glisser vers le haut ou le bas sur l'image",
        if (vm.swipeMode == 0) "Côté droit : volume · côté gauche : luminosité" else "Change de chaîne (en direct)",
        listOf("Volume et luminosité", "Changer de chaîne"), vm.swipeMode,
    ) { vm.setSwipeModePref(it) }
    if (vm.swipeMode == 1) {
        SetSwitch(
            "Inverser le sens du glissement",
            if (vm.swipeInverted) "Glisser vers le bas = chaîne suivante" else "Glisser vers le haut = chaîne suivante",
            vm.swipeInverted,
        ) { vm.setSwipeInvertedPref(it) }
    }
    SeekStepChoice(vm, "Saut avant / arrière (double appui)", "Pour les films, séries et replays : double appui à droite ou à gauche de l'image. Se change aussi dans les commandes du lecteur.")
    Group("Rappel des gestes")
    Hint(
        "• Un appui : afficher ou masquer les commandes\n" +
            (if (vm.swipeMode == 0) "• Glisser à droite de l'image : volume · à gauche : luminosité\n"
            else "• Glisser vers le haut ou le bas : changer de chaîne\n") +
            "• Boutons ⏮ ⏭ ou liste des chaînes : changer de chaîne\n" +
            "• Double appui à gauche / à droite : reculer / avancer\n" +
            "• Appui long sur une chaîne : favoris, groupes, enregistrer, renommer, masquer…\n" +
            "• Appui long sur une catégorie : trier, ranger ou masquer\n" +
            "• Dans le guide, appui long sur un programme : rappel, enregistrement\n" +
            "• Appui long sur une affiche ou un épisode : favori, vu"
    )
}

@Composable
private fun ParentalSection(vm: AppViewModel) {
    // 0 = rien, 1 = créer, 2 = vérifier avant changement, 3 = nouveau code, 4 = vérifier avant suppression, 5 = déverrouiller
    var step by remember { mutableIntStateOf(0) }
    val hasPin = vm.parentalPin.isNotEmpty()

    Hint(
        "Les catégories verrouillées disparaissent des listes, du guide, des favoris et de la recherche. " +
            if (LocalIsPhone.current) "Pour les afficher, déverrouille-les ici avec le code."
            else "Pour les afficher, choisis le cadenas en bas du menu de gauche et entre le code."
    )
    Spacer(Modifier.height(6.dp))
    if (!hasPin) {
        SetAction("Créer un code parental", "Code à 4 chiffres") { step = 1 }
    } else {
        SetAction("Changer le code") { step = 2 }
        SetAction("Supprimer le code", "Toutes les catégories redeviennent visibles", danger = true) { step = 4 }

        Group("Catégories verrouillées")
        if (!vm.parentalUnlocked) {
            SetAction("Déverrouiller", "Entre le code pour afficher ces catégories et en choisir d'autres") { step = 5 }
        } else {
            SetAction("Reverrouiller maintenant", "Les catégories choisies disparaissent à nouveau") { vm.relockParental() }
            var type by rememberSaveable { mutableIntStateOf(0) }
            var filter by rememberSaveable { mutableStateOf("") }
            val types = listOf(TYPE_LIVE, TYPE_MOVIE, TYPE_SERIES)
            ChoiceBar(listOf("Chaînes", "Films", "Séries"), type, { type = it })
            OutlinedTextField(
                keyboardOptions = techKeyboard(uri = false),
                value = filter, onValueChange = { filter = it },
                placeholder = { Text("Filtrer (ex. Adulte, XXX…)") },
                singleLine = true, modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
            )
            val t = types[type]
            val locked = vm.catLocked[t].orEmpty()
            val q = plainText(filter.trim())
            val cats = remember(vm.catalog, vm.catOrders, t, q) {
                vm.orderedCategories(t, includeHidden = true).filter { q.isEmpty() || plainText(it.name).contains(q) }
            }
            Hint(
                when (locked.size) {
                    0 -> "Aucune catégorie verrouillée pour le moment."
                    1 -> "1 catégorie verrouillée."
                    else -> "${locked.size} catégories verrouillées."
                }
            )
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Surface1)
            ) {
                items(cats) { c ->
                    val isLocked = c.id in locked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.setCategoryLocked(t, c.id, !isLocked) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen, contentDescription = null,
                            tint = if (isLocked) LiveRed else TextDim, modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Switch(
                            checked = isLocked, onCheckedChange = null,
                            colors = SwitchDefaults.colors(checkedTrackColor = LiveRed),
                        )
                    }
                    HorizontalDivider(color = Bg)
                }
            }
        }
    }

    when (step) {
        1 -> PinDialog("Créer un code parental", { step = 0 }, { pin -> vm.setPin(pin); vm.unlockParental(pin); step = 0; true }, "Choisis un code à 4 chiffres.")
        2 -> PinDialog("Changer le code", { step = 0 }, { pin -> vm.checkPin(pin).also { if (it) step = 3 } }, "Entre d'abord le code actuel.")
        3 -> PinDialog("Nouveau code", { step = 0 }, { pin -> vm.setPin(pin); vm.unlockParental(pin); step = 0; true }, "Choisis le nouveau code à 4 chiffres.")
        4 -> PinDialog("Supprimer le code", { step = 0 }, { pin -> vm.checkPin(pin).also { if (it) { vm.setPin(""); step = 0 } } })
        5 -> PinDialog("Déverrouiller", { step = 0 }, { pin -> vm.unlockParental(pin).also { if (it) step = 0 } })
    }
}

private val marks = Regex("\\p{Mn}+")
private fun plainText(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "")

@Composable
private fun AdvancedSection(vm: AppViewModel) {
    val c = vm.config
    var ua by rememberSaveable(vm.config) { mutableStateOf(c?.userAgent ?: "") }
    var confirmClear by remember { mutableStateOf(false) }
    Group("Connexion")
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val save = { kb?.hide(); vm.updateUserAgentAndEpg(ua.trim(), c?.epgUrl ?: "", c?.epgUrl2 ?: "") }
    OutlinedTextField(
        keyboardOptions = techKeyboard(uri = false),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
        value = ua, onValueChange = { ua = it },
        label = { Text("User-Agent (vide = par défaut)") },
        singleLine = true, modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
    )
    Hint("À remplir seulement si ton fournisseur exige un User-Agent particulier.")
    SaveButton("Enregistrer") { save() }
    Group("Mémoire de l'appli")
    SetAction(
        "Oublier les réglages retenus par chaîne",
        "Format TS/HLS et passage sur VLC mémorisés automatiquement pour certaines chaînes",
    ) { vm.resetChannelMemory() }
    SetAction("Vider le cache et tout recharger", "Retélécharge la playlist et le guide TV", danger = true) { confirmClear = true }
    if (confirmClear) {
        ConfirmDialog(
            "Vider le cache ?", "La playlist et le guide TV seront retéléchargés. Tes favoris et réglages sont conservés.", "Vider",
            onConfirm = { vm.clearAllCache() }, onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun AboutSection(vm: AppViewModel) {
    val context = LocalContext.current
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }
    val names: @Composable () -> Unit = {
        Column {
            Text("Lunar TV", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Version $version", color = AccentText, fontSize = 16.sp)
            Text("Lecteur IPTV personnel pour tablette, téléphone et TV", color = TextDim, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
    if (LocalIsPhone.current) {
        Image(painterResource(R.drawable.logo_lunar), contentDescription = "Lunar TV", modifier = Modifier.width(200.dp).padding(bottom = 10.dp))
        names()
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo_lunar), contentDescription = "Lunar TV", modifier = Modifier.width(230.dp))
        Spacer(Modifier.width(20.dp))
        names()
    }
    Group("Mises à jour")
    UpdateSettings(vm)
    Group("Informations")
    SetInfo("Appareil", "${Build.MANUFACTURER} ${Build.MODEL}")
    SetInfo("Android", Build.VERSION.RELEASE)
    SetInfo("Lecteurs", "ExoPlayer (Media3) et VLC (libVLC)")
    Spacer(Modifier.height(8.dp))
    Hint("Lunar TV ne fournit aucune chaîne ni aucun contenu : l'appli lit uniquement la playlist de ton fournisseur.")
    Group("Crédits")
    // Attribution exigée par les conditions d'utilisation de l'API TMDB (logo + mention)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        Image(painterResource(R.drawable.tmdb_logo), contentDescription = "Logo TMDB", modifier = Modifier.width(96.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("Affiches, résumés, casting et recommandations : The Movie Database (TMDB)", fontSize = 14.sp)
            Text(
                "Cette application utilise l'API TMDB mais n'est ni approuvée ni certifiée par TMDB.",
                color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
    SetInfo("Repères de générique", "TheIntroDB (theintrodb.org) et IntroDB (introdb.app)")
}

private fun keyName(code: Int): String =
    android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_") + " ($code)"

/** Fenêtre qui attend l'appui sur une touche de la télécommande pour l'apprendre. */
@Composable
private fun KeyLearnDialog(title: String, onKey: (Int) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit, resetLabel: String = "Revenir à la touche standard") {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    var last by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        try { focus.requestFocus() } catch (_: IllegalStateException) { }
    }
    NxDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(title) },
        text = {
            Column(
                Modifier
                    .focusRequester(focus)
                    .onPreviewKeyEvent { e ->
                        val code = e.nativeKeyEvent.keyCode
                        val nav = code in setOf(
                            android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
                        )
                        // Flèches et OK servent à naviguer vers les boutons : on ne les apprend pas
                        if (nav) {
                            if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) last = code
                            return@onPreviewKeyEvent false
                        }
                        if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                            if (code == android.view.KeyEvent.KEYCODE_BACK) onDismiss() else onKey(code)
                        }
                        true
                    }
                    .focusable()
            ) {
                Text("En attente de la touche…", fontSize = 16.sp)
                Text(
                    "Les flèches et OK ne peuvent pas être utilisées. Retour pour annuler. " +
                        "Si rien ne se passe, c'est que le boîtier garde cette touche pour lui.",
                    color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp),
                )
                last?.let { Text("Touche reçue : ${keyName(it)} (non utilisable)", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onReset, modifier = Modifier.focusRing(20.dp)) { Text(resetLabel) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.focusRing(20.dp)) { Text("Annuler") } },
    )
}
