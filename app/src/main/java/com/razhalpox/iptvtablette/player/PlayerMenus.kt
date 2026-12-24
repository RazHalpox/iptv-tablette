package com.razhalpox.iptvtablette.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.NxChip
import com.razhalpox.iptvtablette.ui.NxDialog
import com.razhalpox.iptvtablette.ui.SHORT_SCREEN_DP
import com.razhalpox.iptvtablette.ui.Stepper
import com.razhalpox.iptvtablette.ui.Surface2
import com.razhalpox.iptvtablette.ui.TextDim
import com.razhalpox.iptvtablette.ui.focusRing
import com.razhalpox.iptvtablette.ui.formatTime
import com.razhalpox.iptvtablette.ui.initialFocus
import com.razhalpox.iptvtablette.ui.pillClickable

/** Une fonction du menu « Plus de fonctions ». [state] : où elle en est (« 30 min »), affiché sous son nom. */
class MoreItem(val icon: ImageVector, val label: String, val state: String? = null, val onClick: () -> Unit)

/** « Plus de fonctions » : ce qui sert moins souvent, en grandes tuiles faciles à viser au doigt comme à la télécommande. */
@Composable
fun MoreMenu(items: List<MoreItem>, onDismiss: () -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    // Téléphone couché : tuiles plus basses, pour que tout tienne sans défiler
    val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            Surface(
                Modifier.padding(if (short) 10.dp else 24.dp).widthIn(max = 800.dp),
                shape = RoundedCornerShape(28.dp), color = Surface2.copy(alpha = 0.97f), contentColor = Color.White,
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = if (short) 12.dp else 22.dp)) {
                    Text("Plus de fonctions", fontSize = 23.sp, lineHeight = 30.sp, modifier = Modifier.padding(start = 6.dp, bottom = if (short) 4.dp else 12.dp))
                    FlowRow(
                        Modifier.weight(1f, fill = false).align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        maxItemsInEachRow = 5,
                    ) {
                        items.forEachIndexed { i, item -> MoreTile(item, short, Modifier.initialFocus(i == 0)) }
                    }
                    TextButton(modifier = Modifier.align(Alignment.End).focusRing(100.dp), onClick = onDismiss) { Text("Fermer") }
                }
            }
        }
    }
}

@Composable
private fun MoreTile(item: MoreItem, short: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .size(width = 132.dp, height = (if (short) 84.dp else 104.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f))
            .focusRing(16.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .pillClickable(item.onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(item.icon, contentDescription = null, tint = AccentBright, modifier = Modifier.size(if (short) 24.dp else 30.dp))
        Text(
            item.label, color = Color.White, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = if (short) 4.dp else 6.dp),
        )
        if (item.state != null) Text(item.state, color = AccentBright, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** « 1 h 05 », « 45 min ». */
fun minutesLabel(ms: Long): String {
    val m = ((ms + 59_999) / 60_000).coerceAtLeast(1)
    return if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 == 0L) "" else " " + (m % 60).toString().padStart(2, '0')
}

/** Où en est la minuterie : « 25 min », « fin de l'épisode », null si elle est éteinte. */
fun sleepLabel(vm: AppViewModel, episode: Boolean): String? = when {
    vm.sleepAtEnd -> if (episode) "fin de l'épisode" else "fin du film"
    vm.sleepAt > 0 -> minutesLabel(vm.sleepAt - vm.now)
    else -> null
}

/** Version d'essai : une minute en plus, pour vérifier la fermeture sans attendre un quart d'heure. */
private val SLEEP_MINUTES = (if (com.razhalpox.iptvtablette.BuildConfig.INTRO_TEST.isEmpty()) emptyList() else listOf(1)) + listOf(15, 30, 45, 60, 90, 120)

/** Minuterie de veille. [programmeEnd] : fin du programme en cours (direct) ; [vod] : film ou épisode, qui a une fin. */
@Composable
fun SleepDialog(vm: AppViewModel, programmeEnd: Long?, vod: Boolean, episode: Boolean, onDismiss: () -> Unit) {
    val active = sleepLabel(vm, episode)
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Minuterie de veille") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    when {
                        active == null -> "Lunar TV se fermera toute seule au bout du temps choisi."
                        vm.sleepAtEnd -> "Lunar TV se fermera à la $active."
                        else -> "Lunar TV se fermera à ${formatTime(vm.sleepAt)}, dans $active."
                    },
                    color = TextDim, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 14.dp),
                )
                FlowRow(
                    Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (active != null) NxChip("Éteindre", { vm.setSleep(0); onDismiss() }, outlinedAccent = true)
                    SLEEP_MINUTES.forEachIndexed { i, m ->
                        NxChip(minutesLabel(m * 60_000L), { vm.setSleep(m); onDismiss() }, Modifier.initialFocus(i == 1))
                    }
                    if (programmeEnd != null && programmeEnd > System.currentTimeMillis()) {
                        NxChip("Fin du programme (${formatTime(programmeEnd)})", { vm.sleepUntil(programmeEnd); onDismiss() })
                    }
                    if (vod) NxChip(if (episode) "Fin de l'épisode" else "Fin du film", { vm.sleepAfterEnd(); onDismiss() }, filled = vm.sleepAtEnd)
                }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** « + 150 ms », « − 50 ms », « 0 ms ». */
fun delayLabel(ms: Int): String = when {
    ms > 0 -> "+ $ms ms"
    ms < 0 -> "− ${-ms} ms"
    else -> "0 ms"
}

/** Décalage du son, pour une barre de son ou des écouteurs en retard sur l'image. Retenu pour toutes les vidéos. */
@Composable
fun SoundDelayDialog(ms: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    NxDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2.copy(alpha = 0.94f),
        title = { Text("Décalage du son") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        ms > 0 -> "Le son arrive plus tard. Si les voix sont encore en avance sur les lèvres, continue vers +."
                        ms < 0 -> "Le son arrive plus tôt. Si les voix sont encore en retard sur les lèvres, continue vers −."
                        else -> "Voix en avance sur les lèvres : +. Voix en retard : −. Le réglage est retenu pour toutes les vidéos."
                    },
                    color = TextDim, fontSize = 15.sp, lineHeight = 21.sp,
                )
                Stepper(
                    delayLabel(ms), { onChange(ms - 50) }, { onChange(ms + 50) },
                    Modifier.padding(top = 18.dp, bottom = 4.dp), firstFocus = true,
                )
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
        dismissButton = if (ms == 0) null else { { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { onChange(0) }) { Text("Remettre à zéro") } } },
    )
}

/** Heure affichée en permanence pendant la lecture (réglage « Horloge »). */
@Composable
fun PlayerClock(now: Long, modifier: Modifier = Modifier) {
    Text(
        formatTime(now), color = Color.White.copy(alpha = 0.92f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .padding(16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Ouvre la vidéo dans une autre appli (VLC, MX Player…). Renvoie un message si aucune ne sait la lire. */
fun openInOtherPlayer(context: android.content.Context, url: String, title: String): String? {
    val view = android.content.Intent(android.content.Intent.ACTION_VIEW)
        .setDataAndType(android.net.Uri.parse(url), "video/*")
        .putExtra("title", title)
        .putExtra(android.content.Intent.EXTRA_TITLE, title)
    return try {
        // Sans liste vide : on vérifie d'abord qu'un autre lecteur est installé
        if (view.resolveActivity(context.packageManager) == null) "Aucun autre lecteur vidéo n'est installé sur cet appareil."
        else {
            context.startActivity(android.content.Intent.createChooser(view, "Ouvrir avec").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        }
    } catch (_: Exception) {
        "Impossible d'ouvrir un autre lecteur vidéo."
    }
}

/** L'appareil sait-il afficher une vidéo dans une petite fenêtre ? */
fun pipSupported(context: android.content.Context): Boolean =
    context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
