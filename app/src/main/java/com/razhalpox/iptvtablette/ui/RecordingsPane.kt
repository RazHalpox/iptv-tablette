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
import com.razhalpox.iptvtablette.data.Reminder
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

    missing?.let { r ->
        NxDialog(
            onDismissRequest = { missing = null },
            title = { Text("Fichier introuvable") },
            text = { Text("« ${r.title} » n'est plus à sa place. S'il était sur une clé USB, rebranche-la.", lineHeight = 22.sp) },
            confirmButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { missing = null }) { Text("Fermer") } },
        )
    }
    fun play(r: Recording) { if (File(r.path).exists()) vm.playRecording(r, "rec/${r.id}") else missing = r }

    // Un seul bloc pour toutes les lignes, titres compris : un enregistrement arrêté change de groupe sans perdre la sélection
    val rows: List<Any> = buildList {
        fun group(title: String, items: List<Any>) { if (items.isNotEmpty()) { add(title); addAll(items) } }
        group("En cours", running)
        group("Prévus", planned)
        group("Rappels", reminders.sortedBy { it.start })
        group("Terminés", done)
    }
    fun idOf(row: Any): String? = (row as? Recording)?.id ?: (row as? Reminder)?.id
    /** Ligne retirée : à la télécommande, la sélection passe à la suivante au lieu de repartir au menu. */
    fun selectNextTo(id: String) {
        val ids = rows.mapNotNull { idOf(it) }
        val i = ids.indexOf(id)
        (ids.getOrNull(i + 1) ?: ids.getOrNull(i - 1))?.let { vm.returnTo = "rec/$it" }
    }

    deleting?.let { r ->
        val active = r.active
        NxDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (active) "Annuler cet enregistrement ?" else "Supprimer cet enregistrement ?") },
            text = { Text("${r.title} · ${r.channelName}" + if (active || r.size == 0L) "" else "\n\nLe fichier (${sizeLabel(r.size)}) sera effacé de l'appareil.", lineHeight = 22.sp) },
            confirmButton = {
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = { selectNextTo(r.id); vm.deleteRecording(r.id); deleting = null }) {
                    Text(if (active) "Oui, annuler" else "Supprimer", color = LiveRed)
                }
            },
            dismissButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { deleting = null }) { Text("Non, garder") } },
        )
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)) {
        item {
            Text(
                "${sizeLabel(place.free)} libres · ${place.label}", color = TextDim, fontSize = 14.sp,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        items(rows, key = { idOf(it) ?: "titre/$it" }, contentType = { it::class }) { row ->
            when (row) {
                is Recording -> {
                    val live = row.state == Recording.State.RUNNING
                    val ok = row.state == Recording.State.DONE
                    RecordRow(
                        vm, row.id, row.logo, row.channelName, row.title, recordingDetails(row, if (ok) vm.resumeOf("rec:${row.id}") else 0L), row.note,
                        if (live) Icons.Filled.Stop else Icons.Filled.Delete,
                        if (live) "Arrêter l'enregistrement" else if (row.active) "Annuler l'enregistrement" else "Supprimer l'enregistrement",
                        live = live,
                        fraction = if (live) ((vm.now - row.start).toFloat() / (row.stop - row.start).coerceAtLeast(1)).coerceIn(0f, 1f) else null,
                        onClick = { if (live && row.size == 0L) Unit else if (live || ok) play(row) else deleting = row },
                    ) { if (live) Recordings.stop(row.id) else deleting = row }
                }
                is Reminder -> RecordRow(
                    vm, row.id, row.logo, row.channelName, row.title, "${formatDay(row.start).replaceFirstChar { it.uppercase() }}, ${formatTime(row.start)}", "",
                    Icons.Filled.NotificationsOff, "Enlever le rappel", onClick = { vm.watch(row.playlistId, row.channelKey) },
                ) { selectNextTo(row.id); Recordings.removeReminder(row.id) }
                else -> Text(
                    "$row", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                )
            }
        }
        if (rows.isEmpty()) item {
            Text("Rien pour l'instant. Appui long sur une chaîne, puis « Enregistrer… », ou choisis un programme à venir dans le guide.", color = TextDim, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(12.dp))
        }
    }
}

/** « Jusqu'à 21:00 · 350 Mo », « Jeu. 24 déc., 20:28 – 21:35 · tous les jours », « … · 52 min · 1,2 Go · reprise à 12:30 ». */
private fun recordingDetails(r: Recording, resume: Long): String {
    val at = if (r.active) r.start else maxOf(r.began, r.start)
    val day = "${formatDay(at).replaceFirstChar { it.uppercase() }}, ${formatTime(at)}"
    return when (r.state) {
        Recording.State.RUNNING -> "Jusqu'à ${formatTime(r.stop)} · " + if (r.size > 0) sizeLabel(r.size) else "connexion…"
        Recording.State.PLANNED -> "$day – ${formatTime(r.stop)}" + if (r.repeat == Recording.Repeat.NEVER) "" else " · ${r.repeat.label.lowercase()}"
        Recording.State.FAILED -> "$day · raté"
        Recording.State.DONE -> "$day · ${minutesLabel(r.ended - r.began)} · ${sizeLabel(r.size)}" + if (resume > 0) " · reprise à ${formatDuration(resume)}" else ""
    }
}

/** Une ligne : logo, titre, détails, et un bouton à droite (arrêter, annuler, supprimer). */
@Composable
private fun RecordRow(
    vm: AppViewModel, id: String, logo: String?, channel: String, title: String, details: String, note: String, icon: ImageVector, action: String,
    live: Boolean = false, fraction: Float? = null, onClick: () -> Unit, onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp).card(16.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .returnFocus(vm, "rec/$id")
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
