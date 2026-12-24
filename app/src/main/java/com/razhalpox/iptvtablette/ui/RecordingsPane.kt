package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.Recording
import com.razhalpox.iptvtablette.data.RecordingPlace
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.player.minutesLabel
import java.io.File

/** « 1,8 Go », « 350 Mo ». */
fun sizeLabel(bytes: Long): String =
    if (bytes >= 1_000_000_000L) "%.1f Go".format(java.util.Locale.FRANCE, bytes / 1e9) else "${bytes / 1_000_000} Mo"

/** TV en direct → « Enregistrements » : en cours, prévus, rappels et terminés. */
@Composable
fun RecordingsPane(vm: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val all by Recordings.list.collectAsState()
    val reminders by Recordings.reminders.collectAsState()
    var deleting by remember { mutableStateOf<Recording?>(null) }
    var missing by remember { mutableStateOf<Recording?>(null) }
    val running = all.filter { it.state == Recording.State.RUNNING }.sortedBy { it.stop }
    val planned = all.filter { it.state == Recording.State.PLANNED }.sortedBy { it.start }
    val done = all.filter { !it.active }.sortedByDescending { maxOf(it.began, it.start) }
    val place = remember(all.size, vm.recordingDir) { RecordingPlace.current(context) }

    deleting?.let { r ->
        val active = r.active
        NxDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (active) "Annuler cet enregistrement ?" else "Supprimer cet enregistrement ?") },
            text = { Text("${r.title} · ${r.channelName}" + if (active || r.size == 0L) "" else "\n\nLe fichier (${sizeLabel(r.size)}) sera effacé de l'appareil.", lineHeight = 22.sp) },
            confirmButton = {
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.deleteRecording(r.id); deleting = null }) { Text(if (active) "Oui, annuler" else "Supprimer", color = LiveRed) }
            },
            dismissButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { deleting = null }) { Text("Non, garder") } },
        )
    }
    missing?.let { r ->
        NxDialog(
            onDismissRequest = { missing = null },
            title = { Text("Fichier introuvable") },
            text = { Text("« ${r.title} » n'est plus à sa place. S'il était sur une clé USB, rebranche-la.", lineHeight = 22.sp) },
            confirmButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { missing = null }) { Text("Fermer") } },
        )
    }
    fun play(r: Recording) { if (File(r.path).exists()) vm.playRecording(r, "rec/${r.id}") else missing = r }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)) {
        item {
            Text(
                "${sizeLabel(place.free)} libres · ${place.label}", color = TextDim, fontSize = 14.sp,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        fun title(text: String) = item { Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp)) }
        if (running.isNotEmpty()) title("En cours")
        items(running, key = { it.id }) { r ->
            RecordRow(
                r.logo, r.channelName, r.title,
                "Jusqu'à ${formatTime(r.stop)} · " + if (r.size > 0) sizeLabel(r.size) else "connexion…", r.note, Icons.Filled.Stop, "Arrêter l'enregistrement",
                Modifier.returnFocus(vm, "rec/${r.id}"), live = true, fraction = ((vm.now - r.start).toFloat() / (r.stop - r.start).coerceAtLeast(1)).coerceIn(0f, 1f),
                onClick = { if (r.size > 0) play(r) },
            ) { Recordings.stop(r.id) }
        }
        if (planned.isNotEmpty()) title("Prévus")
        items(planned, key = { it.id }) { r ->
            RecordRow(
                r.logo, r.channelName, r.title,
                "${formatDay(r.start).replaceFirstChar { it.uppercase() }}, ${formatTime(r.start)} – ${formatTime(r.stop)}" + if (r.repeat == Recording.Repeat.NEVER) "" else " · ${r.repeat.label.lowercase()}",
                r.note, Icons.Filled.Delete, "Annuler l'enregistrement", onClick = { deleting = r },
            ) { deleting = r }
        }
        if (reminders.isNotEmpty()) title("Rappels")
        items(reminders.sortedBy { it.start }, key = { it.id }) { r ->
            RecordRow(
                r.logo, r.channelName, r.title, "${formatDay(r.start).replaceFirstChar { it.uppercase() }}, ${formatTime(r.start)}", "",
                Icons.Filled.NotificationsOff, "Enlever le rappel", onClick = { vm.watch(r.playlistId, r.channelKey) },
            ) { Recordings.removeReminder(r.id) }
        }
        if (done.isNotEmpty()) title("Terminés")
        items(done, key = { it.id }) { r ->
            val ok = r.state == Recording.State.DONE
            val at = maxOf(r.began, r.start)
            val resume = if (ok) vm.resumeOf("rec:${r.id}") else 0L
            RecordRow(
                r.logo, r.channelName, r.title,
                "${formatDay(at).replaceFirstChar { it.uppercase() }}, ${formatTime(at)}" + if (!ok) " · raté" else " · ${minutesLabel(r.ended - r.began)} · ${sizeLabel(r.size)}" + if (resume > 0) " · reprise à ${formatDuration(resume)}" else "",
                r.note, Icons.Filled.Delete, "Supprimer l'enregistrement", Modifier.returnFocus(vm, "rec/${r.id}"), onClick = { if (ok) play(r) else deleting = r },
            ) { deleting = r }
        }
        if (all.isEmpty() && reminders.isEmpty()) item {
            Text("Rien pour l'instant. Appui long sur une chaîne, puis « Enregistrer… », ou choisis un programme à venir dans le guide.", color = TextDim, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(12.dp))
        }
    }
}

/** Une ligne : logo, titre, détails, et un bouton à droite (arrêter, annuler, supprimer). */
@Composable
private fun RecordRow(
    logo: String?, channel: String, title: String, details: String, note: String, icon: ImageVector, action: String,
    modifier: Modifier = Modifier, live: Boolean = false, fraction: Float? = null, onClick: () -> Unit, onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp).card(16.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .then(modifier)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(logo, channel, 50.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(channel, color = if (live) LiveRed else AccentBright, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(details, color = TextDim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (fraction != null) GlowProgress(fraction, Modifier.fillMaxWidth(0.62f).padding(top = 2.dp))
                if (note.isNotEmpty()) Text(note, color = Color(0xFFFFC94D), fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        IconButton(onClick = onAction, modifier = Modifier.focusRing(24.dp)) {
            Icon(icon, contentDescription = action, tint = if (live) LiveRed else Color(0xFFDCE3EC), modifier = Modifier.size(26.dp))
        }
    }
}
