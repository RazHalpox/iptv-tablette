package com.razhalpox.iptvtablette.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.Programme
import com.razhalpox.iptvtablette.data.Recording
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.data.Reminder
import com.razhalpox.iptvtablette.player.minutesLabel
import java.time.Instant
import java.time.ZoneId

/** Un programme est marqué si l'enregistrement couvre son milieu : les marges débordent un peu sur ses voisins. */
fun Recording.covers(channelKey: String, p: Programme): Boolean {
    val middle = p.start / 2 + p.stop / 2
    return active && this.channelKey == channelKey && start <= middle && stop >= middle
}

/**
 * Autorisation des notifications (Android 13 et plus), demandée la première fois qu'on programme un rappel ou un
 * enregistrement. Sans elle tout marche, mais un rappel ne s'affiche que dans l'appli.
 */
@Composable
fun rememberNotificationAsk(): () -> Unit {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 33 || LocalIsTv.current) return { }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Ce qu'on peut faire d'un programme du guide : le regarder, le revoir, se le faire rappeler, l'enregistrer. */
@Composable
fun ProgrammeDialog(vm: AppViewModel, ch: Channel, p: Programme, onWatch: () -> Unit, onDismiss: () -> Unit) {
    val reminders by Recordings.reminders.collectAsState()
    val recordings by Recordings.active.collectAsState(remember { Recordings.list.value })
    val reminder = reminders.firstOrNull { it.channelKey == ch.key && it.start == p.start }
    val recording = recordings.firstOrNull { it.covers(ch.key, p) }
    val askNotifications = rememberNotificationAsk()
    val now = System.currentTimeMillis()
    val live = p.start <= now && p.stop > now
    val past = p.stop <= now
    fun record(repeat: Recording.Repeat) { askNotifications(); vm.record(ch, p, repeat); onDismiss() }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.title.ifBlank { ch.name }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "${ch.name} · ${formatDay(p.start)}, ${formatTime(p.start)} – ${formatTime(p.stop)}",
                    color = AccentBright, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 12.dp),
                )
                if (p.desc.isNotBlank()) Text(
                    p.desc, color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp),
                )
                if (past && vm.canCatchup(ch, p)) {
                    ActionRow(Icons.Filled.Replay, "Revoir ce programme", modifier = Modifier.padding(top = 6.dp).initialFocus()) { onDismiss(); vm.playCatchup(ch, p) }
                }
                if (live) {
                    ActionRow(Icons.Filled.PlayArrow, "Regarder", modifier = Modifier.padding(top = 6.dp).initialFocus()) { onDismiss(); onWatch() }
                    if (vm.canStartOver(ch, p)) ActionRow(Icons.Filled.Replay, "Revoir depuis le début") { onDismiss(); vm.playCatchup(ch, p) }
                }
                if (!live && !past) {
                    if (reminder == null) ActionRow(Icons.Filled.Notifications, "Me le rappeler", modifier = Modifier.padding(top = 6.dp).initialFocus()) {
                        askNotifications(); vm.remind(ch, p); onDismiss()
                    } else ActionRow(Icons.Filled.NotificationsOff, "Enlever le rappel", modifier = Modifier.padding(top = 6.dp).initialFocus()) {
                        Recordings.removeReminder(reminder.id); onDismiss()
                    }
                }
                if (!past) {
                    if (recording != null) {
                        val running = recording.state == Recording.State.RUNNING
                        ActionRow(Icons.Filled.Stop, if (running) "Arrêter l'enregistrement" else "Annuler l'enregistrement", LiveRed) { Recordings.stop(recording.id); onDismiss() }
                    } else {
                        ActionRow(
                            Icons.Filled.FiberManualRecord, if (live) "Enregistrer jusqu'à la fin" else "Enregistrer", LiveRed,
                            state = if (vm.singleConnection) "Ton abonnement ne permet qu'une lecture à la fois" else null,
                        ) { record(Recording.Repeat.NEVER) }
                        ActionRow(Icons.Filled.EventRepeat, "Enregistrer tous les jours à cette heure", LiveRed) { record(Recording.Repeat.DAILY) }
                        ActionRow(Icons.Filled.EventRepeat, "Enregistrer toutes les semaines", LiveRed) { record(Recording.Repeat.WEEKLY) }
                    }
                }
                if (!live) ActionRow(Icons.Filled.PlayArrow, "Regarder ${ch.name} maintenant") { onDismiss(); onWatch() }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Enregistrer une chaîne : jusqu'à la fin du programme, pendant un temps donné, ou à une autre heure. */
@Composable
fun RecordDialog(vm: AppViewModel, ch: Channel, onStarted: (String) -> Unit = {}, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    if (custom) {
        CustomRecordingDialog(vm, ch, onStarted, onDismiss)
        return
    }
    val askNotifications = rememberNotificationAsk()
    val p = vm.nowProgramme(ch, System.currentTimeMillis())
    fun forMinutes(m: Int) {
        askNotifications()
        val now = System.currentTimeMillis()
        vm.record(ch, p?.title.orEmpty(), now, now + m * 60_000L)
        onStarted("Enregistrement lancé pour ${minutesLabel(m * 60_000L)}")
        onDismiss()
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enregistrer ${ch.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (vm.singleConnection) "Ton abonnement ne permet qu'une lecture à la fois : pendant l'enregistrement, regarder une chaîne peut le couper."
                    else "L'enregistrement continue si tu changes de chaîne ou si tu quittes l'appli.",
                    color = if (vm.singleConnection) Color(0xFFFFC94D) else TextDim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 10.dp),
                )
                if (p != null) {
                    ActionRow(
                        Icons.Filled.FiberManualRecord, "Jusqu'à la fin du programme", LiveRed, Modifier.initialFocus(), state = "${p.title} · ${formatTime(p.stop)}",
                    ) {
                        askNotifications()
                        vm.record(ch, p)
                        onStarted("Enregistrement lancé jusqu'à ${formatTime(p.stop + vm.recordAfter * 60_000L)}")
                        onDismiss()
                    }
                }
                Text("Pendant", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 8.dp))
                FlowRow(
                    Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(30, 60, 90, 120, 180, 240).forEachIndexed { i, m -> NxChip(minutesLabel(m * 60_000L), { forMinutes(m) }, Modifier.initialFocus(i == 0 && p == null)) }
                }
                ActionRow(Icons.Filled.CalendarMonth, "Choisir le jour et l'heure…", modifier = Modifier.padding(top = 10.dp)) { custom = true }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Enregistrement réglé à la main : jour, heure, durée, répétition. */
@Composable
private fun CustomRecordingDialog(vm: AppViewModel, ch: Channel, onStarted: (String) -> Unit, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val first = remember { Instant.now().atZone(zone).plusMinutes(5) }
    var day by remember { mutableIntStateOf(0) }
    var hour by remember { mutableIntStateOf(first.hour) }
    var minute by remember { mutableIntStateOf(first.minute / 5 * 5) }
    var length by remember { mutableIntStateOf(60) }
    var repeat by remember { mutableIntStateOf(0) }
    val askNotifications = rememberNotificationAsk()
    val start = Instant.now().atZone(zone).plusDays(day.toLong()).withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli()
    val stop = start + length * 60_000L
    val passed = stop <= System.currentTimeMillis()

    @Composable
    fun line(label: String, content: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        content()
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Programmer ${ch.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                line("Jour") { Stepper(dayLabel(day), { day = (day - 1).coerceAtLeast(0) }, { day = (day + 1).coerceAtMost(13) }, width = 124.dp, firstFocus = true) }
                line("Heure") { Stepper("$hour h", { hour = (hour + 23) % 24 }, { hour = (hour + 1) % 24 }, width = 124.dp) }
                line("Minutes") { Stepper(minute.toString().padStart(2, '0'), { minute = (minute + 55) % 60 }, { minute = (minute + 5) % 60 }, width = 124.dp) }
                line("Durée") { Stepper(minutesLabel(length * 60_000L), { length = (length - 15).coerceAtLeast(15) }, { length = (length + 15).coerceAtMost(720) }, width = 124.dp) }
                ChoiceBar(Recording.Repeat.entries.map { it.label }, repeat, { repeat = it }, Modifier.padding(top = 10.dp), fontSize = 13.sp)
                Text(
                    if (passed) "Cette heure est déjà passée." else "De ${formatTime(start)} à ${formatTime(stop)}, ${dayLabel(day).lowercase()}.",
                    color = if (passed) LiveRed else TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.focusRing(100.dp), enabled = !passed,
                onClick = {
                    askNotifications()
                    val title = vm.programmes(ch).firstOrNull { it.start <= start + 600_000L && it.stop > start + 600_000L }?.title.orEmpty()
                    vm.record(ch, title, maxOf(start, System.currentTimeMillis()), stop, Recording.Repeat.entries[repeat])
                    onStarted("Enregistrement programmé")
                    onDismiss()
                },
            ) { Text("Programmer") }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}

/** L'heure d'un rappel est venue. La fenêtre se ferme toute seule au bout d'une minute. */
@Composable
fun ReminderDialog(vm: AppViewModel, r: Reminder, onDismiss: () -> Unit) {
    LaunchedEffect(r.id) {
        kotlinx.coroutines.delay(60_000)
        onDismiss()
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            val started = r.start <= System.currentTimeMillis()
            Text((if (started) "C'est commencé" else "Ça commence à ${formatTime(r.start)}") + " sur ${r.channelName}.", fontSize = 17.sp, lineHeight = 24.sp)
        },
        confirmButton = {
            TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { onDismiss(); vm.watch(r.playlistId, r.channelKey) }) { Text("Regarder") }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}
