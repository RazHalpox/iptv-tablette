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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
    if (s !is UpdateState.Available && s !is UpdateState.Downloading && s !is UpdateState.Ready) return
    Row(
        Modifier
            .fillMaxWidth()
            .background(Accent.copy(alpha = 0.18f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = Accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            when (s) {
                is UpdateState.Available -> {
                    Text("Nexora ${s.info.versionName} est disponible", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    if (s.info.notes.isNotBlank()) {
                        Text(s.info.notes.lines().first(), color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                is UpdateState.Downloading -> {
                    Text("Téléchargement de la version ${s.info.versionName}… ${(s.progress * 100).toInt()} %", fontSize = 15.sp)
                    LinearProgressIndicator(
                        progress = { s.progress },
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .padding(top = 6.dp)
                            .height(4.dp),
                        color = Accent, trackColor = Surface3, drawStopIndicator = {},
                    )
                }
                is UpdateState.Ready -> Text("Version ${s.info.versionName} prête à installer", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                else -> Unit
            }
        }
        when (s) {
            is UpdateState.Available -> {
                Button(onClick = { vm.downloadUpdate() }) { Text("Installer${sizeMo(s.info.size)}") }
                TextButton(onClick = { vm.updateBannerHidden = true }) { Text("Plus tard") }
            }
            is UpdateState.Ready -> Button(onClick = { installApk(context, s.file) }) { Text("Installer maintenant") }
            else -> Unit
        }
    }
}

/** Partie « Mises à jour » des réglages (rubrique À propos). */
@Composable
fun UpdateSettings(vm: AppViewModel) {
    val context = LocalContext.current
    var token by rememberSaveable { mutableStateOf(vm.githubToken) }
    var show by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default.tvKeyboard(),
            value = token, onValueChange = { token = it.trim() },
            label = { Text("Jeton GitHub (facultatif)") },
            singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Afficher le jeton")
                }
            },
            modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { vm.checkForUpdate(manual = true) }) {
                Text("Vérifier maintenant")
            }
            OutlinedButton(onClick = { vm.setGithubTokenPref(token); vm.checkForUpdate(manual = true) }, enabled = token != vm.githubToken) {
                Text("Enregistrer le jeton")
            }
            if (vm.githubToken.isNotBlank()) OutlinedButton(onClick = { token = ""; vm.setGithubTokenPref(""); vm.checkForUpdate(manual = true) }) {
                Text("Retirer le jeton")
            }
        }
        val s = vm.updateState
        val (msg, color) = when (s) {
            UpdateState.Idle -> "Vérification automatique au lancement, au plus toutes les 12 h." to TextDim
            UpdateState.Checking -> "Recherche d'une nouvelle version…" to TextDim
            UpdateState.UpToDate -> "Nexora est à jour." to Color(0xFF2ED47A)
            is UpdateState.Available -> "Version ${s.info.versionName} disponible." to Accent
            is UpdateState.Downloading -> "Téléchargement… ${(s.progress * 100).toInt()} %" to Accent
            is UpdateState.Ready -> "Version ${s.info.versionName} téléchargée." to Accent
            is UpdateState.Failed -> s.message to LiveRed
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
                Button(onClick = { vm.downloadUpdate() }) { Text("Télécharger et installer${sizeMo(s.info.size)}") }
            }
            is UpdateState.Ready -> Button(onClick = { installApk(context, s.file) }) { Text("Installer maintenant") }
            else -> Unit
        }
        Text(
            "Le dépôt de Nexora est public : aucun jeton n'est nécessaire. Le jeton ne sert que si le dépôt redevient privé " +
                "(github.com → Settings → Developer settings → Fine-grained tokens, accès à iptv-tablette, Contents en lecture seule).\n" +
                "À la première installation, Android te demandera d'autoriser Nexora à installer des applis : accepte, puis appuie à nouveau sur Installer.",
            color = TextDim, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
}
