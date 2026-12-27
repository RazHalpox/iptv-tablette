package com.razhalpox.iptvtablette.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.MainActivity
import com.razhalpox.iptvtablette.data.Backup
import com.razhalpox.iptvtablette.data.LanTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Réglages → Général → Sauvegarde : dans un fichier, ou directement d'un appareil à l'autre. */
@Composable
fun BackupSettings(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Backup.Content?>(null) } // sauvegarde lue, à confirmer
    var sending by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException()
                    out.use { it.write(Backup.create(context).toByteArray()) }
                }
                "Sauvegarde enregistrée."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                "Impossible d'écrire dans ce dossier. Choisis-en un autre."
            }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val c = try {
                withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }?.let { Backup.read(it) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) { null }
            if (c == null) message = "Ce fichier n'est pas une sauvegarde de Lunar TV." else found = c
        }
    }
    // Beaucoup de boîtiers TV n'ont pas d'explorateur de fichiers
    fun withFiles(action: () -> Unit) {
        try {
            vm.leaving = true
            action()
        } catch (_: Exception) {
            vm.leaving = false
            message = "Cet appareil n'a pas d'explorateur de fichiers. Utilise plutôt « Envoyer vers un autre appareil »."
        }
    }

    Group("Sauvegarde")
    Hint("Playlists, favoris, films et épisodes vus, historique, groupes, tri, reprises et réglages. La sauvegarde contient tes identifiants : ne la donne à personne.")
    SetAction("Envoyer vers un autre appareil", "Tablette, téléphone et boîtier TV reliés à la même box") { sending = true }
    SetAction("Recevoir d'un autre appareil", "Affiche un code à taper sur l'autre appareil") { receiving = true }
    SetAction("Enregistrer dans un fichier") {
        withFiles { save.launch("Lunar TV sauvegarde " + SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date()) + ".json") }
    }
    SetAction("Restaurer un fichier") { withFiles { load.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } }

    message?.let { m ->
        NxDialog(
            onDismissRequest = { message = null }, title = { Text("Sauvegarde") }, text = { Text(m, lineHeight = 22.sp) },
            confirmButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { message = null }) { Text("Fermer") } },
        )
    }
    if (sending) SendDialog { sending = false }
    if (receiving) ReceiveDialog { receiving = false }
    found?.let { RestoreDialog(it) { found = null } }
}

/** Dernière question avant de tout remplacer. */
@Composable
private fun RestoreDialog(content: Backup.Content, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restaurer cette sauvegarde ?") },
        text = {
            Text(
                listOfNotNull(
                    content.playlists.takeIf { it.isNotEmpty() }?.let { p -> plural(p.size, "playlist") + " (" + p.joinToString(", ") { it.displayName() } + ")" },
                    content.favorites.takeIf { it > 0 }?.let { "$it favori" + if (it > 1) "s" else "" },
                    content.date.takeIf { it > 0 }?.let { "faite le " + SimpleDateFormat("d MMMM 'à' HH:mm", Locale.FRANCE).format(Date(it)) },
                ).joinToString(" · ") + "\n\nElle remplace les playlists, les favoris et les réglages de cet appareil. Lunar TV redémarre ensuite.",
                lineHeight = 22.sp,
            )
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.initialFocus().focusRing(100.dp),
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { Backup.restore(context, content) }
                        // Nouvelle activité : tout est relu depuis les réglages restaurés
                        context.findActivityOrNull()?.let {
                            it.startActivity(Intent(it, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        }
                    }
                },
            ) { Text("Restaurer") }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Cet appareil attend une sauvegarde : il affiche le code à taper sur l'autre. */
@Composable
fun ReceiveDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var received by remember { mutableStateOf<Backup.Content?>(null) }
    var bad by remember { mutableStateOf(false) }
    val receiver = remember { LanTransfer.Receiver(scope) { text -> Backup.read(text).let { if (it == null) bad = true else received = it } } }
    DisposableEffect(Unit) { onDispose { receiver.close() } }
    received?.let {
        RestoreDialog(it, onDismiss)
        return
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recevoir d'un autre appareil") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                val code = receiver.code
                Text(
                    when {
                        bad -> "Ce qui est arrivé n'est pas une sauvegarde de Lunar TV. Recommence depuis l'autre appareil."
                        code == null -> "Cet appareil n'est pas relié à ta box. Connecte-le au Wi-Fi ou au câble, puis recommence."
                        else -> "Sur l'autre appareil, ouvre Lunar TV → Réglages → Général → « Envoyer vers un autre appareil », puis tape ce code :"
                    },
                    lineHeight = 22.sp,
                )
                if (code != null && !bad) {
                    Text(
                        code, color = AccentBright, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    )
                    Text("En attente…", color = TextDim, fontSize = 14.sp)
                }
            }
        },
        confirmButton = { TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Envoi de la sauvegarde à l'appareil qui affiche le code. */
@Composable
private fun SendDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestWhenReady() }

    fun send() {
        if (busy || code.count { it.isDigit() } != 7) return
        busy = true
        error = null
        scope.launch {
            try {
                LanTransfer.send(code, withContext(Dispatchers.IO) { Backup.create(context) })
                sent = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Envoi impossible."
            }
            busy = false
        }
    }
    NxDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sent) "C'est envoyé" else "Envoyer vers un autre appareil") },
        text = {
            if (sent) Text("Sur l'autre appareil, il reste à appuyer sur « Restaurer ».", lineHeight = 22.sp)
            else Column {
                Text(
                    "Sur l'autre appareil, ouvre Lunar TV → Réglages → Général → « Recevoir d'un autre appareil » (ou le bouton du premier écran). Tape ici le code affiché.",
                    lineHeight = 22.sp,
                )
                OutlinedTextField(
                    value = code, onValueChange = { v -> code = v.filter { it.isDigit() || it == ' ' }.take(9) },
                    label = { Text("Code à 7 chiffres") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done).tvKeyboard(),
                    keyboardActions = KeyboardActions(onDone = { send() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).focusRequester(focus).okShowsKeyboard(),
                )
                error?.let { Text(it, color = LiveRed, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = {
            if (sent) TextButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = onDismiss) { Text("Fermer") }
            else TextButton(modifier = Modifier.focusRing(100.dp), enabled = code.count { it.isDigit() } == 7, onClick = { send() }) { Text(if (busy) "Envoi…" else "Envoyer") }
        },
        dismissButton = if (sent) null else { { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } } },
    )
}
