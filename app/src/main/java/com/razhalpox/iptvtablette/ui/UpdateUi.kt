package com.razhalpox.iptvtablette.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

/** Lance l'installation Android de l'APK téléchargé (ou ouvre l'autorisation si elle manque). */
fun installApk(context: Context, file: File): Boolean {
    if (!context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fichiers", file)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    return true
}

private fun sizeMo(bytes: Long) = if (bytes > 0) " (${bytes / 1_048_576} Mo)" else ""

/** Bandeau en haut de l'écran principal quand une nouvelle version existe. */
@Composable
fun UpdateBanner(vm: AppViewModel) {
    val s = vm.updateState
    val context = LocalContext.current
    if (vm.updateBannerHidden) return
    // Téléchargement lancé d'ici et raté : le bandeau dit pourquoi (il disparaissait sans un mot)
    val cut = s is UpdateState.Failed && s.info != null
    if (s !is UpdateState.Available && s !is UpdateState.Downloading && s !is UpdateState.Ready && !cut) return
    val phone = LocalIsPhone.current
    val message: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            when (s) {
                is UpdateState.Available -> {
                    Text("Lunar TV ${s.info.versionName} est disponible", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    if (s.info.notes.isNotBlank()) {
                        Text(s.info.notes.lines().first(), color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                is UpdateState.Downloading -> {
                    Text("Téléchargement de la version ${s.info.versionName}… ${(s.progress * 100).toInt()} %", fontSize = 15.sp)
                    LinearProgressIndicator(
                        progress = { s.progress },
                        modifier = Modifier
                            .fillMaxWidth(if (phone) 1f else 0.6f)
                            .padding(top = 6.dp)
                            .height(4.dp),
                        color = Accent, trackColor = Surface3, drawStopIndicator = {},
                    )
                }
                is UpdateState.Ready -> Text("Version ${s.info.versionName} prête à installer", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                is UpdateState.Failed -> {
                    Text("Mise à jour impossible", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(s.message, color = TextDim, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                else -> Unit
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        when (s) {
            is UpdateState.Available -> {
                FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.downloadUpdate() }) { Text("Installer${sizeMo(s.info.size)}") }
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.updateBannerHidden = true }) { Text("Plus tard") }
            }
            is UpdateState.Ready -> FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { installApk(context, s.file) }) { Text("Installer maintenant") }
            is UpdateState.Failed -> {
                FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.downloadUpdate() }) { Text("Réessayer") }
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.updateBannerHidden = true }) { Text("Plus tard") }
            }
            else -> Unit
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Accent.copy(alpha = 0.18f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = AccentText)
            Spacer(Modifier.width(12.dp))
            message(Modifier.weight(1f))
            if (!phone) buttons()
        }
        // Téléphone : les boutons en dessous, sinon le texte n'avait plus que quelques lettres de large
        if (phone && s !is UpdateState.Downloading) Row(Modifier.padding(start = 36.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
    }
}

/** Fenêtre qui s'ouvre d'elle-même au lancement quand une nouvelle version est publiée. */
@Composable
fun UpdateDialog(vm: AppViewModel) {
    if (!vm.updateDialog) return
    val s = vm.updateState
    val context = LocalContext.current
    val close = { vm.updateDialog = false }
    // Une fois téléchargée, l'installation se lance toute seule
    var launched by remember { mutableStateOf(false) }
    if (s is UpdateState.Ready && !launched) {
        androidx.compose.runtime.LaunchedEffect(s.file) { launched = true; installApk(context, s.file) }
    }
    NxDialog(
        onDismissRequest = { if (s !is UpdateState.Downloading) close() },
        icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = AccentText) },
        title = {
            Text(
                when (s) {
                    is UpdateState.Available -> "Nouvelle version disponible"
                    is UpdateState.Downloading -> "Téléchargement…"
                    is UpdateState.Ready -> "Prête à installer"
                    is UpdateState.Failed -> "Mise à jour impossible"
                    else -> "Mise à jour"
                },
            )
        },
        text = {
            Column {
                when (s) {
                    is UpdateState.Available -> {
                        Text("Lunar TV ${s.info.versionName}${sizeMo(s.info.size)}", fontWeight = FontWeight.SemiBold)
                        if (s.info.notes.isNotBlank()) {
                            ScrollText(s.info.notes, Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 20.sp, color = TextDim, maxHeight = 180.dp)
                        }
                    }
                    is UpdateState.Downloading -> {
                        Text("Version ${s.info.versionName} : ${(s.progress * 100).toInt()} %")
                        LinearProgressIndicator(
                            progress = { s.progress },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(5.dp),
                            color = Accent, trackColor = Surface3, drawStopIndicator = {},
                        )
                    }
                    is UpdateState.Ready -> Text("Si l'installation ne s'est pas ouverte, appuie sur « Installer ».")
                    is UpdateState.Failed -> Text(s.message)
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (s) {
                // Boîtier TV : la sélection est sur « Installer » dès l'ouverture, et suit d'une étape à l'autre
                is UpdateState.Available -> FilledButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { vm.downloadUpdate() }) { Text("Installer") }
                is UpdateState.Ready -> FilledButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { installApk(context, s.file) }) { Text("Installer") }
                is UpdateState.Downloading -> Unit
                else -> {
                    val retry = s is UpdateState.Failed && s.info != null
                    FilledButton(modifier = Modifier.initialFocus().focusRing(100.dp), onClick = { if (retry) vm.downloadUpdate() else close() }) {
                        Text(if (retry) "Réessayer" else "Fermer")
                    }
                }
            }
        },
        dismissButton = {
            if (s is UpdateState.Available || s is UpdateState.Ready || (s is UpdateState.Failed && s.info != null)) {
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = close) { Text("Plus tard") }
            }
        },
    )
}

/** Partie « Mises à jour » des réglages (rubrique À propos). */
@Composable
fun UpdateSettings(vm: AppViewModel) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.checkForUpdate() }) {
            Text("Vérifier maintenant")
        }
        val s = vm.updateState
        val (msg, color) = when (s) {
            UpdateState.Idle -> "Vérification automatique à chaque ouverture de l'appli." to TextDim
            UpdateState.Checking -> "Recherche d'une nouvelle version…" to TextDim
            UpdateState.UpToDate -> "Lunar TV est à jour." to Color(0xFF2ED47A)
            is UpdateState.Available -> "Version ${s.info.versionName} disponible." to AccentText
            is UpdateState.Downloading -> "Téléchargement… ${(s.progress * 100).toInt()} %" to AccentText
            is UpdateState.Ready -> "Version ${s.info.versionName} téléchargée." to AccentText
            is UpdateState.Failed -> s.message to Color(0xFFFF7B7B)
        }
        Text(msg, color = color, fontSize = 15.sp)
        when (s) {
            is UpdateState.Available -> {
                if (s.info.notes.isNotBlank()) {
                    Text(
                        s.info.notes, color = Color(0xFFDDE3EA), fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Surface1)
                            .padding(14.dp),
                    )
                }
                FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.downloadUpdate() }) { Text("Télécharger et installer${sizeMo(s.info.size)}") }
            }
            is UpdateState.Ready -> FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { installApk(context, s.file) }) { Text("Installer maintenant") }
            is UpdateState.Failed -> if (s.info != null) {
                FilledButton(modifier = Modifier.focusRing(100.dp), onClick = { vm.downloadUpdate() }) { Text("Réessayer") }
            }
            else -> Unit
        }
        Text(
            "À la première installation, Android te demandera d'autoriser Lunar TV à installer des applis : accepte, puis appuie à nouveau sur Installer.",
            color = TextDim, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
}
