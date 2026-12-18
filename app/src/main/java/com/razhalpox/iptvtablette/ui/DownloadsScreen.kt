package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.razhalpox.iptvtablette.data.DownloadItem
import com.razhalpox.iptvtablette.data.DownloadState

/** Rubrique « Téléchargements » : films et épisodes à regarder sans réseau. */
@Composable
fun DownloadsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.refreshDownloads() }
    val phone = LocalIsPhone.current
    var toDelete by remember { mutableStateOf<DownloadItem?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = if (phone) 12.dp else 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text("Téléchargements", fontSize = if (phone) 24.sp else 32.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            Text("Place libre : ${DownloadState.sizeText(vm.freeSpace())}", color = TextDim, fontSize = 14.sp)
        }
        Text(
            if (vm.downloadWifiOnly) "Les téléchargements se font uniquement en Wi-Fi (modifiable dans Réglages → Général)."
            else "Les téléchargements utilisent aussi les données mobiles (modifiable dans Réglages → Général).",
            color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp),
        )
        BatteryHint()
        if (vm.downloads.isEmpty()) {
            EmptyMessage("Aucun téléchargement. Sur la fiche d'un film ou d'une série, appuie sur « Télécharger » pour le regarder plus tard sans réseau.")
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vm.downloads.sortedByDescending { it.added }, key = { it.dmId }) { d ->
                DownloadRow(vm, d, vm.downloadStates[d.dmId], phone) { toDelete = d }
            }
        }
    }
    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer le téléchargement ?") },
            text = { Text("« ${d.title}${if (d.subtitle.isNotBlank()) " · " + d.subtitle else ""} » sera effacé de l'appareil. Tu pourras le retélécharger plus tard.") },
            confirmButton = { TextButton(onClick = { vm.deleteDownload(d); toDelete = null }, modifier = Modifier.focusRing(20.dp)) { Text("Supprimer", color = LiveRed) } },
            dismissButton = { TextButton(onClick = { toDelete = null }, modifier = Modifier.focusRing(20.dp)) { Text("Annuler") } },
        )
    }
}

@Composable
private fun DownloadRow(vm: AppViewModel, d: DownloadItem, st: DownloadState?, phone: Boolean, onDelete: () -> Unit) {
    val ready = st?.finished == true
    Row(
        Modifier
            .fillMaxWidth()
            .card(16.dp)
            .clickable(enabled = ready) { vm.playDownload(d) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(if (phone) 110.dp else 170.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (!d.image.isNullOrBlank()) AsyncImage(model = d.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (ready) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.title, fontSize = if (phone) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (d.subtitle.isNotBlank()) Text(d.subtitle, fontSize = 14.sp, color = Color(0xFFDDE3EA), maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Vitesse et temps restant pendant le téléchargement
            val speed = vm.downloadSpeeds[d.dmId]
            val extra = if (st != null && speed != null && st.status == android.app.DownloadManager.STATUS_RUNNING) {
                val rate = " · ${DownloadState.sizeText(speed.toLong())}/s"
                val left = if (st.total > 0 && speed > 1000) " · reste ${remainingText(((st.total - st.done) / speed).toLong())}" else ""
                rate + left
            } else ""
            Text(
                (st?.label() ?: "…") + extra, fontSize = 13.sp,
                color = when {
                    st == null -> TextDim
                    st.failed || st.status == -1 -> LiveRed
                    ready -> AccentBright
                    else -> TextDim
                },
                modifier = Modifier.padding(top = 3.dp),
            )
            if (st != null && !ready && !st.failed && st.status != -1) {  // progression (aussi en pause)
                GlowProgress(st.progress, Modifier.fillMaxWidth(0.8f).padding(top = 6.dp))
            }
        }
        when {
            st != null && (st.failed || st.status == -1) -> IconButton(onClick = { vm.retryDownload(d) }, modifier = Modifier.focusRing(24.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "Réessayer", tint = AccentBright)
            }
            st != null && st.pausedByUser -> IconButton(onClick = { vm.resumeDownload(d) }, modifier = Modifier.focusRing(24.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Reprendre le téléchargement", tint = AccentBright)
            }
            st != null && st.active -> IconButton(onClick = { vm.pauseDownload(d) }, modifier = Modifier.focusRing(24.dp)) {
                Icon(Icons.Filled.Pause, contentDescription = "Mettre en pause", tint = Color(0xFFDCE3EC))
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.focusRing(24.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Supprimer", tint = Color(0xFFDCE3EC))
        }
    }
}

/**
 * Encadré tant que Nexora est soumise à l'économie de batterie : sur certaines tablettes (Honor…),
 * elle coupe les téléchargements quand l'écran se verrouille.
 */
@Composable
private fun BatteryHint() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var ok by remember { mutableStateOf(com.razhalpox.iptvtablette.data.DownloadKeepAliveService.ignoresBatteryOptimizations(ctx)) }
    // revérifié au retour de l'écran Android
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) ok = com.razhalpox.iptvtablette.data.DownloadKeepAliveService.ignoresBatteryOptimizations(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (ok) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .card(14.dp)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Téléchargements écran verrouillé", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Ta tablette met Lunar TV en veille pour économiser la batterie, ce qui peut couper les téléchargements quand l'écran se verrouille. Autorise Lunar TV à fonctionner en arrière-plan.",
                color = TextDim, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        PrimaryButton("Autoriser", {
            try {
                ctx.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}"))
                )
            } catch (_: Exception) {
                try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) { }
            }
        }, height = 46.dp)
    }
}

/**
 * Avant le premier téléchargement : demande l'autorisation d'afficher la notification de
 * progression (Android 13 et plus). Le téléchargement démarre quelle que soit la réponse.
 */
@Composable
fun rememberDownloadStarter(): (() -> Unit) -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    return { action ->
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            try { launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) { }
        }
        action()
    }
}

/** « 45 s », « 4 min », « 1 h 12 min ». */
private fun remainingText(sec: Long): String = when {
    sec < 60 -> "$sec s"
    sec < 3600 -> "${(sec + 30) / 60} min"
    else -> "${sec / 3600} h ${((sec % 3600) + 30) / 60} min"
}

/** Bouton « Télécharger » de la fiche d'un film (état : à télécharger, en cours, prêt). */
@Composable
fun MovieDownloadButton(vm: AppViewModel, key: String, onStart: () -> Unit) {
    val st = vm.downloadStateFor(key)
    val d = vm.downloadFor(key)
    val starter = rememberDownloadStarter()
    when {
        d == null -> GhostButton("Télécharger", { starter(onStart) }, icon = Icons.Filled.Download, height = 58.dp)
        st?.finished == true -> GhostButton("Téléchargé", { vm.tab = Tab.DOWNLOADS; vm.backToMain() }, icon = Icons.Filled.DownloadDone, accent = true, height = 58.dp)
        st != null && (st.failed || st.status == -1) -> GhostButton("Échec · voir", { vm.tab = Tab.DOWNLOADS; vm.backToMain() }, icon = Icons.Filled.ErrorOutline, height = 58.dp)
        else -> GhostButton(
            if (st != null && st.total > 0) "Téléchargement ${(st.progress * 100).toInt()} %" else "Téléchargement…",
            { vm.tab = Tab.DOWNLOADS; vm.backToMain() }, icon = Icons.Filled.Download, height = 58.dp,
        )
    }
}

/** Petite icône de téléchargement d'un épisode (liste des épisodes). */
@Composable
fun EpisodeDownloadIcon(vm: AppViewModel, key: String, onStart: () -> Unit) {
    val st = vm.downloadStateFor(key)
    val d = vm.downloadFor(key)
    val starter = rememberDownloadStarter()
    when {
        d == null -> IconButton(onClick = { starter(onStart) }, modifier = Modifier.focusRing(24.dp)) {
            Icon(Icons.Filled.Download, contentDescription = "Télécharger l'épisode", tint = Color(0xFFDCE3EC))
        }
        st?.finished == true -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DownloadDone, contentDescription = "Téléchargé", tint = AccentBright)
        }
        st != null && (st.failed || st.status == -1) -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = "Échec du téléchargement", tint = LiveRed)
        }
        else -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (st != null && st.total > 0) CircularProgressIndicator(progress = { st.progress }, color = AccentBright, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            else CircularProgressIndicator(color = AccentBright, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        }
    }
}
