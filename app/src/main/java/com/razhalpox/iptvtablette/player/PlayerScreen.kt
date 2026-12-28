package com.razhalpox.iptvtablette.player

import com.razhalpox.iptvtablette.ui.AccentBright
import com.razhalpox.iptvtablette.ui.AccentText
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.razhalpox.iptvtablette.ui.LocalIsTv
import androidx.compose.material.icons.filled.DateRange
import com.razhalpox.iptvtablette.data.CrashGuard
import com.razhalpox.iptvtablette.ui.focusRing
import com.razhalpox.iptvtablette.ui.findActivityOrNull
import com.razhalpox.iptvtablette.ui.pillClickable

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import com.razhalpox.iptvtablette.ui.initialFocus
import com.razhalpox.iptvtablette.ui.keepFocus
import com.razhalpox.iptvtablette.ui.SEEK_STEPS
import com.razhalpox.iptvtablette.ui.requestWhenReady
import com.razhalpox.iptvtablette.ui.seekStepLabel
import com.razhalpox.iptvtablette.ui.seekStepWords
import com.razhalpox.iptvtablette.ui.selection
import androidx.compose.ui.window.DialogProperties
import com.razhalpox.iptvtablette.ui.SubtitleStyleControls
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.History
import com.razhalpox.iptvtablette.ui.Screen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.key
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
import com.razhalpox.iptvtablette.ui.NxDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.PlayRequest
import com.razhalpox.iptvtablette.data.Replay
import com.razhalpox.iptvtablette.ui.Accent
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.ChannelLogo
import com.razhalpox.iptvtablette.ui.LiveRed
import com.razhalpox.iptvtablette.ui.Surface1
import com.razhalpox.iptvtablette.ui.Surface2
import com.razhalpox.iptvtablette.ui.Surface3
import com.razhalpox.iptvtablette.ui.TextDim
import com.razhalpox.iptvtablette.ui.formatDuration
import com.razhalpox.iptvtablette.ui.formatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Formats de l'image : nom, et proportions imposées (null : l'image remplit l'écran à sa façon). */
private val RESIZE_MODES = listOf<Pair<String, Float?>>("Adapter" to null, "Étirer" to null, "Zoom" to null, "16:9" to 16f / 9f, "4:3" to 4f / 3f)

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Lecteur et multi-écrans : écran plein, sans barres système, et qui ne s'éteint pas. Un téléphone passe en paysage ;
 * l'appli revient à la verticale en sortant.
 */
@Composable
fun ImmersiveVideo() {
    val context = LocalContext.current
    val isPhone = com.razhalpox.iptvtablette.ui.LocalIsPhone.current
    DisposableEffect(Unit) {
        val act = context.findActivity()
        val window = act?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (isPhone) act?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (isPhone) act?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            ctl?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
fun PlayerScreen(vm: AppViewModel, request: PlayRequest) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val live = request as? PlayRequest.Live
    val vod = request as? PlayRequest.Vod
    val replay = vod?.replay
    val channels = live?.channels ?: emptyList()
    var liveIndex by remember(request) { mutableIntStateOf(vm.liveIndexMemory[request] ?: live?.index ?: 0) }
    val channel: Channel? = channels.getOrNull(liveIndex)

    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableLongStateOf(0L) }
    var resizeIdx by remember { mutableIntStateOf(vm.defaultResize.coerceIn(0, RESIZE_MODES.lastIndex)) }
    var resizeToast by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    // Vrai quand il n'y a plus rien à tenter tout seul : boutons « Réessayer » et « Essayer avec… »
    var errorFinal by remember { mutableStateOf(false) }
    var waitNetwork by remember { mutableStateOf(false) } // plus de réseau : on attend son retour
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var showTracks by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    var showSubStyle by remember { mutableStateOf(false) }
    var showPicture by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) } // « Plus de fonctions »
    var showSleep by remember { mutableStateOf(false) } // minuterie de veille
    var showDelay by remember { mutableStateOf(false) } // décalage du son
    var showRecord by remember { mutableStateOf(false) } // enregistrer la chaîne
    val dialogOpen by remember { androidx.compose.runtime.derivedStateOf { showTracks || showSubStyle || showPicture || showMore || showSleep || showDelay || showRecord } }
    // Jauge affichée pendant le geste : 1 = volume, 2 = luminosité
    var gaugeType by remember { mutableIntStateOf(0) }
    var gaugeValue by remember { mutableFloatStateOf(0f) }
    var gaugeTick by remember { mutableIntStateOf(0) }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val window = remember { context.findActivity()?.window }
    ImmersiveVideo()

    fun currentBrightness(): Float {
        val w = window ?: return 0.5f
        val b = w.attributes.screenBrightness
        if (b >= 0f) return b
        return try {
            (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f).coerceIn(0.02f, 1f)
        } catch (e: Exception) {
            0.5f
        }
    }

    fun setBrightness(v: Float) {
        val w = window ?: return
        val lp = w.attributes
        lp.screenBrightness = v.coerceIn(0.02f, 1f)
        w.attributes = lp
    }

    fun setVolume(fraction: Float) {
        val target = (fraction.coerceIn(0f, 1f) * maxVolume).roundToInt()
        if (target != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }
    var videoInfo by remember { mutableStateOf("") }
    var retries by remember { mutableIntStateOf(0) }
    // Le flux a-t-il réellement démarré ? (sert à détecter les chaînes qui chargent sans fin)
    var readySeen by remember { mutableStateOf(false) }
    var useAlt by remember(liveIndex) { mutableStateOf(channel?.let { vm.prefersAltFormat(it) } ?: false) }
    var switched by remember(liveIndex) { mutableStateOf(false) }

    // Choix du moteur : ExoPlayer ou VLC (en automatique, VLC prend le relais si une chaîne ne démarre pas)
    val autoEngine = vm.liveEngine == "auto"
    var useVlc by remember(liveIndex) {
        mutableStateOf(
            if (live != null) channel?.let { vm.manualEngineFor(it) }
                ?: (vm.liveEngine == "vlc" || (autoEngine && channel != null && vm.channelNeedsVlc(channel)))
            else vm.vodEngine == "vlc"
        )
    }
    var triedVlc by remember(liveIndex) { mutableStateOf(channel?.let { vm.manualEngineFor(it) } != null) }
    // « Réessayer » relance tout le chargement (et la surveillance du démarrage)
    var reloadKey by remember(liveIndex) { mutableIntStateOf(0) }
    // Mode performance de VLC : pas de filtre, image envoyée directement à l'écran (HEVC, 4K, tablette qui décroche)
    var vlcPerf by remember(liveIndex) { mutableStateOf(channel != null && vm.channelNeedsVlcPerf(channel)) }
    // Position à reprendre quand on change de moteur en cours de film
    var resumeAt by remember { mutableLongStateOf(-1L) }
    var infoToast by remember { mutableStateOf<String?>(null) }
    // Les films et séries ne sont jamais entrelacés : pas de désentrelacement pour eux
    // Les chaînes UHD / 4K / HDR ne sont jamais entrelacées : pas de filtre (trop lourd en 4K, et source de plantage)
    val uhd = channel != null && UHD_NAME.containsMatchIn(channel.rawName)
    val deinterlace = if (live == null || vlcPerf || uhd) 0 else vm.deinterlaceMode
    val engine: Engine = remember(useVlc, deinterlace) {
        if (useVlc) VlcEngine(context, vm.userAgent(), vm.subtitleStyle, vm.bufferSize, vm.vlcHardware, deinterlace, vm.soundOutput == 1, vm.audioDelayMs)
        else ExoEngine(
            context, vm.userAgent(),
            PlayerOptions(vm.bufferSize, vm.softAudio, vm.softVideo, vm.soundOutput != 2, vm.audioDelayMs, keepBehindMs = if (replay != null) REPLAY_KEEP_MS else 0),
        )
    }
    var tracksVersion by remember { mutableIntStateOf(0) }
    // Langue audio / sous-titres préférés : appliqués une fois par lecture
    var audioPrefDone by remember { mutableStateOf(false) }
    var textPrefDone by remember { mutableStateOf(false) }
    // Épisode suivant : carte avec compte à rebours dans les 20 dernières secondes
    var nextEp by remember(vod) { mutableStateOf<AppViewModel.NextEpisode?>(null) }
    var nextZone by remember(vod) { mutableStateOf(false) } // on est dans le générique de fin ou les 20 dernières secondes
    var nextInCredits by remember(vod) { mutableStateOf(false) } // dans le générique de fin : la carte propose de le passer
    var nextLeftMs by remember(vod) { mutableLongStateOf(NEXT_COUNTDOWN_MS) }
    var nextCancelled by remember(vod) { mutableStateOf(false) }
    var nextLaunched by remember(vod) { mutableStateOf(false) }
    // Film ou épisode : dernière position sûre, et reprises automatiques après une coupure
    var lastPos by remember(vod) { mutableLongStateOf(0L) }
    var cuts by remember(vod) { mutableIntStateOf(0) }
    var lastCutAt by remember(vod) { mutableLongStateOf(0L) }
    var pausedAtCut by remember(vod) { mutableStateOf(false) } // coupé pendant une pause : on ne relance pas l'image tout seul
    // Sauts : l'image se fige au premier appui, les suivants s'additionnent, et la vidéo n'est déplacée qu'une fois, un peu
    // après le dernier (avant, chaque appui relançait le chargement)
    var seekTarget by remember(vod) { mutableLongStateOf(-1L) } // où l'on va (-1 : aucun saut en cours)
    var seekFrom by remember(vod) { mutableLongStateOf(0L) } // d'où l'on est parti : le total des appuis est affiché
    var seekPaused by remember(vod) { mutableStateOf(false) } // en pause le temps des appuis seulement
    val seeking by remember(vod) { androidx.compose.runtime.derivedStateOf { seekTarget >= 0 } }
    val seekWait = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) } // attente après le dernier appui
    var onSeekBar by remember { mutableStateOf(false) } // barre de lecture sélectionnée à la télécommande
    val nextVisible = vm.autoNextEpisode && nextEp != null && nextZone && !nextCancelled && !nextLaunched && !vm.sleepAtEnd && !seeking
    // Replay : le lecteur n'a qu'un morceau de l'émission, demandé au serveur à partir de cette position (une minute entière)
    var replayBase by remember(vod) { mutableLongStateOf(0L) }
    val replayJump = remember(vod) { longArrayOf(-1L, -1L) } // saut en cours : position d'avant, position voulue
    val lastSeekKey = remember { longArrayOf(0L) }
    var stepMenu by remember { mutableStateOf(false) } // choix du saut, ouvert depuis la barre
    // Génériques : minutages de l'épisode, et bouton « Passer » quand on est dedans
    var segs by remember(vod) { mutableStateOf<com.razhalpox.iptvtablette.data.IntroDb.Segments?>(null) }
    var skipTarget by remember(vod) { mutableStateOf<Skip?>(null) }
    val autoSkipped = remember(vod) { HashSet<String>() }
    var skipStatus by remember(vod) { mutableStateOf("") } // pour les infos techniques
    // Épisodes de la série (panneau « Épisodes » à droite)
    var episodeList by remember(vod) { mutableStateOf<AppViewModel.EpisodeList?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var techInfo by remember { mutableStateOf("") }
    var stoppedInBackground by remember { mutableStateOf(false) }

    // Enregistrement en cours de cette chaîne (son identifiant)
    val recordingId by remember(channel?.key) {
        com.razhalpox.iptvtablette.data.Recordings.list
            .map { l -> l.firstOrNull { it.channelKey == channel?.key && it.state == com.razhalpox.iptvtablette.data.Recording.State.RUNNING }?.id }
            .distinctUntilChanged()
    }.collectAsState(null)

    fun poke() {
        controlsVisible = true
        interaction = System.currentTimeMillis()
    }

    // ---- Télécommande (boîtier TV) ----
    val isTv = LocalIsTv.current
    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() } // bouton « Liste des chaînes » ou « Épisodes »
    val stepFocus = remember { FocusRequester() } // pastille « 10 s » de la barre
    val stepChoice = remember { FocusRequester() } // saut actuel, dans le menu qu'elle ouvre
    // Mode « navigation » : la télécommande se déplace dans les commandes au lieu de zapper (touche ☰)
    var navMode by remember { mutableStateOf(false) }
    // Fiche d'infos de la chaîne ou du film (touche Info)
    var showEpgInfo by remember { mutableStateOf(false) }
    // Guide TV dans le lecteur (touche Guide) : la vidéo se réduit en haut à gauche
    var guideMode by remember { mutableStateOf(live?.guide == true) }
    // Touche qui vient d'ouvrir le guide ou le menu : ignorée jusqu'à ce qu'elle soit relâchée
    // (sinon un appui un peu long « valide » aussitôt dans ce qui vient de s'ouvrir)
    var swallowKey by remember { mutableIntStateOf(-1) }
    var numEntry by remember { mutableStateOf("") }
    val errorPanel = errorText != null && errorFinal && !guideMode
    // Chaîne qui n'a pas encore démarré : l'autre format, puis VLC, vont être essayés tout seuls
    val moreToTry by androidx.compose.runtime.rememberUpdatedState(
        channel != null && !readySeen &&
            ((!switched && channel.url.isEmpty()) || (autoEngine && !useVlc && !triedVlc && !vm.vlcBlockedFor(channel)))
    )

    /** En automatique, passe cette chaîne à VLC (une seule fois). Renvoie faux si ce n'est pas possible. */
    fun tryVlc(why: String): Boolean {
        if (channel == null || !autoEngine || useVlc || triedVlc || vm.vlcBlockedFor(channel)) return false
        triedVlc = true
        switched = false
        useAlt = vm.prefersAltFormat(channel)
        useVlc = true
        infoToast = why
        return true
    }

    fun playNext() {
        val n = nextEp ?: return
        if (nextLaunched) return
        nextLaunched = true
        n.play()
    }

    fun zap(delta: Int) {
        if (channels.isEmpty()) return
        liveIndex = (liveIndex + delta + channels.size) % channels.size
        vm.liveIndexMemory[request] = liveIndex
        poke()
    }

    /** Revient à la chaîne regardée juste avant (un second appui ramène à celle-ci). */
    fun lastChannel() {
        if (live == null) return
        val ch = vm.previousChannel(channel)
        if (ch == null) { infoToast = "Aucune autre chaîne regardée pour l'instant"; return }
        channel?.let { vm.markRecent(it) }
        val i = channels.indexOfFirst { it.key == ch.key }
        if (i < 0) { vm.switchToChannel(ch); return }
        liveIndex = i
        vm.liveIndexMemory[request] = i
        poke()
    }

    fun nextFormat() {
        resizeIdx = (resizeIdx + 1) % RESIZE_MODES.size
        vm.setDefaultResizePref(resizeIdx)
        resizeToast = RESIZE_MODES[resizeIdx].first
        poke()
    }

    /** Adresse de ce qui est en train d'être lu, pour l'ouvrir dans une autre appli. */
    fun openElsewhere() {
        val url = vod?.url ?: channel?.let { vm.liveUrl(it, useAlt) } ?: return
        vm.leaving = true // pas de petite fenêtre : la lecture continue dans l'autre appli
        engine.pause()
        openInOtherPlayer(context, url, vod?.title ?: channel?.name.orEmpty())?.let { infoToast = it; vm.leaving = false; engine.play() }
    }

    fun smallWindow() {
        if ((context.findActivity() as? com.razhalpox.iptvtablette.MainActivity)?.enterPip() != true) {
            infoToast = "Android refuse la petite fenêtre : vérifie que « Image dans l'image » est autorisé pour Lunar TV"
        }
    }

    /** Touches apprises dans Réglages → Commandes. */
    fun doAction(a: com.razhalpox.iptvtablette.ui.RemoteAction) {
        when (a) {
            com.razhalpox.iptvtablette.ui.RemoteAction.LAST_CHANNEL -> lastChannel()
            com.razhalpox.iptvtablette.ui.RemoteAction.CHANNEL_LIST -> if (live != null || episodeList != null) showList = !showList
            com.razhalpox.iptvtablette.ui.RemoteAction.MORE -> showMore = true
            com.razhalpox.iptvtablette.ui.RemoteAction.TRACKS -> showTracks = true
            com.razhalpox.iptvtablette.ui.RemoteAction.FORMAT -> nextFormat()
            com.razhalpox.iptvtablette.ui.RemoteAction.SLEEP -> showSleep = true
            com.razhalpox.iptvtablette.ui.RemoteAction.MULTI -> channel?.let { vm.navigate(Screen.Multi(it)) }
            com.razhalpox.iptvtablette.ui.RemoteAction.RECORD -> {
                val id = recordingId
                if (id != null) { com.razhalpox.iptvtablette.data.Recordings.stop(id); infoToast = "Enregistrement arrêté" } else if (live != null) showRecord = true
            }
        }
    }

    /** Position et durée affichées. Replay : dans l'émission entière, et non dans le morceau que le lecteur a reçu. */
    fun playedMs(): Long = replayBase + engine.positionMs
    fun totalMs(): Long = replay?.durationMs ?: engine.durationMs

    /** Où en est la lecture, sauts en attente compris. */
    fun currentPos(): Long = if (seekTarget >= 0) seekTarget else playedMs()

    /** Émission encore en cours : cette position est-elle arrivée au direct ? */
    fun atLive(r: Replay, ms: Long): Boolean {
        val now = System.currentTimeMillis()
        return r.stop > now && r.start + ms > now - REPLAY_LIVE_MS
    }

    /** Replay : redemande l'émission au serveur à partir de [ms]. */
    fun askReplay(ms: Long) {
        position = ms
        lastPos = ms
        pausedAtCut = engine.paused
        resumeAt = ms
        reloadKey++
    }

    /**
     * Replay : saut hors de ce que le lecteur a en mémoire. Le serveur ne reprend qu'au début d'une minute : un petit saut
     * tombe juste quand même (le début de la minute est passé) si le serveur est assez rapide ; sinon, et pour un grand
     * saut, on part d'une minute entière, tout de suite. [exact] : faux si l'on vient d'attendre pour rien.
     */
    fun jumpReplay(r: Replay, ms: Long, exact: Boolean = true) {
        if (atLive(r, ms)) { vm.replayToLive(r); return }
        val from = if (errorText != null) lastPos else playedMs()
        if (replayJump[0] < 0) replayJump[0] = from // sauts à la suite : on se souvient du premier point de départ
        replayJump[1] = ms
        val small = kotlin.math.abs(ms - from) <= 90_000
        if (small && exact && engine.canSkip(ms % 60_000)) { askReplay(ms); return }
        val minute = when {
            small && ms < from -> ms / 60_000 // un peu plus tôt que demandé, pour revoir au moins ce qu'on voulait
            ms > from -> maxOf((ms + 30_000) / 60_000, (from + 64_999) / 60_000) // au moins 5 s plus loin
            else -> (ms + 30_000) / 60_000
        }
        askReplay(minute.coerceIn(0, (r.durationMs - 1) / 60_000) * 60_000)
    }

    /**
     * Saut immédiat : la barre suit tout de suite, et cette position devient celle d'où repartir en cas de coupure.
     * [resume] : relance la lecture, arrêtée le temps des appuis.
     */
    fun jumpTo(ms: Long, resume: Boolean = seekPaused) {
        seekWait[0]?.cancel()
        seekTarget = -1L
        seekPaused = false
        if (replay != null && !engine.seekInBuffer(ms - replayBase)) jumpReplay(replay, ms)
        else {
            if (replay == null) engine.seekTo(ms)
            if (resume) engine.play()
            position = ms
            lastPos = ms
        }
        if (resume) pausedAtCut = false
    }

    /** Premier appui, ou doigt sur la barre : l'image et le son s'arrêtent, le temps de choisir où aller. */
    fun startSeek() {
        seekWait[0]?.cancel()
        if (seeking) return
        seekFrom = if (errorText != null) lastPos else playedMs()
        seekTarget = seekFrom
        if (!engine.paused) {
            engine.pause()
            seekPaused = true
        }
    }

    /** Fin des appuis : on va à l'endroit choisi, en une fois. Si c'est le point de départ, il n'y a rien à recharger. */
    fun endSeek(resume: Boolean = seekPaused) {
        if (!seeking) return
        if (kotlin.math.abs(seekTarget - seekFrom) >= 500) { jumpTo(seekTarget, resume); return }
        seekWait[0]?.cancel()
        seekTarget = -1L
        seekPaused = false
        if (resume) engine.play()
    }

    /** Retour pendant les appuis : on reste où on en était. */
    fun cancelSeek() {
        seekTarget = seekFrom
        position = seekFrom
        endSeek()
    }

    /** [held] : touche maintenue. */
    fun seekBy(ms: Long, held: Boolean = false) {
        startSeek()
        val d = totalMs()
        val from = seekTarget
        var target = from + ms
        if (ms > 0 && d > 0) {
            // Un saut qui dépasse la fin s'arrête un peu avant : avec 10 minutes, un appui de trop fermait le film.
            // Un nouvel appui va jusqu'au bout.
            val nearEnd = (d - END_MARGIN_MS).coerceAtLeast(0)
            if (target > nearEnd && (held || target >= d && from < nearEnd)) target = maxOf(from, nearEnd)
            target = target.coerceAtMost(d - 1000)
        }
        seekTarget = target.coerceAtLeast(0)
        position = seekTarget
        seekWait[0] = scope.launch {
            delay(if (isTv) SEEK_WAIT_TV_MS else SEEK_WAIT_MS)
            endSeek()
        }
        if (!controlsVisible) poke()
    }

    /**
     * ◀ ▶ ou ⏪ ⏩ : un saut par appui. Touche maintenue : jamais deux sauts à moins de [gap] millisecondes (pas plus de 7 par
     * seconde), pour pouvoir lâcher au bon endroit.
     */
    fun seekKey(direction: Int, key: AndroidKey, step: Long = vm.seekStepSeconds * 1000L, gap: Long = 150L) {
        val held = key.repeatCount > 0
        if (held && key.eventTime - lastSeekKey[0] < gap) return
        lastSeekKey[0] = key.eventTime
        seekBy(direction * step, held)
    }

    /** ◀ ▶ sur la barre : une minute par appui. Touche maintenue : elle défile, un épisode moins vite qu'un film. */
    fun barKey(direction: Int, key: AndroidKey) =
        seekKey(direction, key, BAR_STEP_MS, (BAR_SWEEP_MS * BAR_STEP_MS / totalMs().coerceAtLeast(1)).coerceAtMost(250))

    fun skipNow(s: Skip) {
        skipTarget = null
        when {
            s.toMs != null -> jumpTo(s.toMs)
            nextEp != null -> playNext()
            else -> vm.back() // dernier épisode : retour à la fiche
        }
    }

    /**
     * Position à enregistrer. Dans le générique de fin, l'épisode est vu : avec un générique de plus de 2 minutes,
     * il restait dans « Reprendre la lecture » alors qu'on était passé au suivant.
     */
    fun watchedMs(pos: Long, dur: Long): Long {
        val credits = if (vm.skipIntroMode == 2) null else segs?.creditsAt(pos, dur)
        return if (credits != null && credits.sceneMs == null) dur else pos
    }

    // En lecture, ou sur le point de l'être : le bouton reste sur « pause » pendant un saut et son chargement
    val playing = isPlaying || seekPaused || (buffering && !engine.paused)

    /** Lecture ou pause. Pendant les appuis : on va tout de suite à l'endroit choisi. */
    fun togglePlay() {
        if (seeking) endSeek(resume = true)
        else if (engine.isPlaying || (buffering && !engine.paused)) engine.pause()
        else engine.play()
        poke()
    }

    /** Direct en pause : ce qui arrive pendant ce temps est gardé tant que la mémoire tampon n'est pas pleine. */
    val livePaused = live != null && readySeen && !isPlaying && engine.paused

    fun enterNav() {
        poke()
        navMode = true
    }

    /** Touches de la télécommande. Renvoie vrai si la touche a été utilisée. */
    fun onRemoteKey(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        val code = e.nativeKeyEvent.keyCode
        val down = e.type == KeyEventType.KeyDown
        if (code == swallowKey) {
            if (!down) swallowKey = -1
            return true
        }
        // Pendant les appuis sur ◀ ▶ : Retour annule le saut
        if (isTv && seeking && code == AndroidKey.KEYCODE_BACK && !showList && !dialogOpen && !stepMenu) {
            if (down) { cancelSeek(); swallowKey = code }
            return true
        }
        // Bouton « Passer le générique » : OK quand les commandes sont masquées
        val skip = skipTarget
        if (skip != null && !nextVisible && !controlsVisible && !guideMode && !showList) {
            val ok = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
            if (ok) {
                if (!down) skipNow(skip)
                return true
            }
        }
        // Carte « Épisode suivant » : OK lance tout de suite, Retour annule
        if (nextVisible && !showList && !navMode) {
            val ok = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
            val backKey = code == android.view.KeyEvent.KEYCODE_BACK || code == android.view.KeyEvent.KEYCODE_ESCAPE
            if (ok || backKey) {
                if (!down) {
                    if (ok) playNext() else nextCancelled = true
                }
                return true
            }
        }
        if (guideMode) {
            // Dans le guide : les flèches et OK s'y déplacent ; Guide ou Retour le referment
            if (code == AndroidKey.KEYCODE_BACK || vm.isGuideKey(code)) {
                if (down) guideMode = false
                return true
            }
            return false
        }
        if (vm.isGuideKey(code) && live != null) {
            if (down) { controlsVisible = false; showEpgInfo = false; guideMode = true; swallowKey = code }
            return true
        }
        // Touche Favoris : ajoute ou retire la chaîne en cours
        if (vm.isFavKey(code) && channel != null) {
            if (down) {
                vm.toggleFavorite(channel.key)
                infoToast = if (vm.isFavorite(channel.key)) "${channel.name} ajoutée aux favoris" else "${channel.name} retirée des favoris"
            }
            return true
        }
        vm.remoteAction(code)?.let { a ->
            if (down && e.nativeKeyEvent.repeatCount == 0) doAction(a)
            return true
        }
        // Toute action à la télécommande repousse le masquage automatique des commandes (pendant un saut, il est arrêté :
        // inutile de recomposer tout le lecteur vingt fois par seconde)
        if (down && controlsVisible && !seeking) interaction = System.currentTimeMillis()
        val key = e.nativeKeyEvent
        // Chiffres : saisie d'un numéro de chaîne
        val digit = when (code) {
            in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> code - AndroidKey.KEYCODE_0
            in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9 -> code - AndroidKey.KEYCODE_NUMPAD_0
            else -> -1
        }
        if (digit >= 0 && live != null) {
            if (down && numEntry.length < 4) numEntry += digit
            return true
        }
        when (code) {
            AndroidKey.KEYCODE_CHANNEL_UP, AndroidKey.KEYCODE_PAGE_UP -> { if (down && live != null) zap(+1); return live != null }
            AndroidKey.KEYCODE_CHANNEL_DOWN, AndroidKey.KEYCODE_PAGE_DOWN -> { if (down && live != null) zap(-1); return live != null }
            AndroidKey.KEYCODE_MEDIA_PLAY_PAUSE -> { if (down) togglePlay(); return true }
            AndroidKey.KEYCODE_MEDIA_PLAY -> { if (down) { if (seeking) endSeek(resume = true) else engine.play(); poke() }; return true }
            AndroidKey.KEYCODE_MEDIA_PAUSE -> { if (down) { endSeek(resume = false); engine.pause(); poke() }; return true }
            AndroidKey.KEYCODE_MEDIA_STOP -> { if (!down) vm.back(); return true }
            // ⏭ ⏮ : chaîne suivante / précédente, ou épisode suivant / retour au début
            AndroidKey.KEYCODE_MEDIA_NEXT -> { if (down) { if (live != null) zap(+1) else playNext() }; return true }
            AndroidKey.KEYCODE_MEDIA_PREVIOUS -> { if (down) { if (live != null) zap(-1) else { jumpTo(0); poke() } }; return true }
            AndroidKey.KEYCODE_MEDIA_FAST_FORWARD -> { if (down && live == null) seekKey(+1, key); return true }
            AndroidKey.KEYCODE_MEDIA_REWIND -> { if (down && live == null) seekKey(-1, key); return true }
            AndroidKey.KEYCODE_INFO -> { if (down) showEpgInfo = !showEpgInfo; return true }
        }
        if (!isTv) {
            if (code == AndroidKey.KEYCODE_MENU) { if (down) poke(); return true }
            return false
        }
        // Liste des chaînes ouverte : Retour (ou Droite, vers le bord) la referme
        if (showList && (code == AndroidKey.KEYCODE_BACK || (live != null && code == AndroidKey.KEYCODE_DPAD_RIGHT))) {
            if (down) showList = false
            return true
        }
        // Une fenêtre est ouverte (liste des chaînes, pistes…) : la télécommande y navigue normalement
        if (showList || dialogOpen) return false
        // Panneau d'erreur : ◀ ▶ et OK vont sur ses boutons
        if (errorPanel && !navMode && (code in ERROR_PANEL_KEYS || (live == null && code in UP_DOWN))) return false
        // Choix du saut ouvert : Retour le referme, la sélection revient sur sa pastille
        if (stepMenu && code == AndroidKey.KEYCODE_BACK) {
            if (down) stepMenu = false
            return true
        }
        if (navMode) {
            // Dans les commandes : les flèches et OK s'y déplacent ; Retour ou ☰ en sortent
            if (code == AndroidKey.KEYCODE_BACK || code == AndroidKey.KEYCODE_MENU) {
                if (down) { navMode = false; controlsVisible = false }
                return true
            }
            return false
        }
        when (code) {
            AndroidKey.KEYCODE_MENU -> { if (down) enterNav(); return true }
            // Haut / bas : entrer dans le menu du bas (infos, format de l'image, sous-titres…). Zapper : touche Ch/Pg
            AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_DPAD_DOWN -> {
                if (down) { enterNav(); swallowKey = code }
                return true
            }
            AndroidKey.KEYCODE_DPAD_LEFT -> { if (down) { if (live == null) seekKey(-1, key) else showList = true }; return true }
            AndroidKey.KEYCODE_DPAD_RIGHT -> { if (down) { if (live == null) seekKey(+1, key) else enterNav() }; return true }
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER -> {
                if (down) {
                    if (livePaused) { togglePlay(); swallowKey = code }
                    else if (live != null) { controlsVisible = false; showEpgInfo = false; guideMode = true; swallowKey = code }
                    else { togglePlay(); swallowKey = code }
                }
                return true
            }
            AndroidKey.KEYCODE_BACK -> {
                // Retour ferme d'abord la fiche d'infos ou les commandes, puis quitte le lecteur
                if (showEpgInfo || controlsVisible) {
                    if (down) { showEpgInfo = false; controlsVisible = false }
                    return true
                }
            }
        }
        return false
    }

    androidx.activity.compose.BackHandler(enabled = guideMode) { guideMode = false }
    androidx.activity.compose.BackHandler(enabled = showList) { showList = false }

    // Saisie d'un numéro : on attend un court instant la fin de la frappe, puis on change de chaîne
    LaunchedEffect(numEntry) {
        if (numEntry.isEmpty()) return@LaunchedEffect
        delay(1600)
        val n = numEntry.toIntOrNull()
        numEntry = ""
        if (n != null && channels.isNotEmpty()) {
            val idx = channels.indexOfFirst { it.num == n }.takeIf { it >= 0 } ?: (n - 1).takeIf { it in channels.indices }
            if (idx != null && idx != liveIndex) {
                liveIndex = idx
                vm.liveIndexMemory[request] = idx
                poke()
            }
        }
    }

    // Luminosité : celle choisie la dernière fois dans le lecteur, et celle du système en sortant
    DisposableEffect(Unit) {
        val saved = vm.prefs.playerBrightness
        if (saved > 0f) setBrightness(saved)
        onDispose {
            val w = window
            if (w != null) {
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }
    LaunchedEffect(gaugeTick) {
        if (gaugeType != 0) {
            delay(900)
            gaugeType = 0
        }
    }

    // Écoute du moteur + libération à la sortie (ou au changement de moteur)
    DisposableEffect(engine) {
        val cb = engine.callbacks
        var retryJob: kotlinx.coroutines.Job? = null

        /**
         * Film ou épisode coupé en route : on repart d'où on en était. Deux essais à la suite, ou six si le serveur ne
         * répond plus du tout (box qui redémarre, par exemple). [more] : replay arrivé au bout de ce que le serveur avait
         * au moment de la demande (émission en cours) ; la suite est demandée aussitôt, sans message.
         */
        fun resumeAfterCut(more: Boolean = false): Boolean {
            val max = if (cb.networkError) 6 else 2
            // Au tout début, il n'y a rien à reprendre, sauf si l'on vient de sauter là (replay)
            if (vod == null || cuts >= max || (lastPos < 5_000 && replayJump[0] < 0)) return false
            cuts++
            val quiet = more && cuts == 1
            lastCutAt = lastPos
            pausedAtCut = pausedAtCut || engine.paused
            errorFinal = false
            errorText = if (quiet) null else if (cuts > 1) "Connexion coupée, nouvel essai… ($cuts/$max)" else "Connexion coupée, reprise…"
            retryJob?.cancel()
            retryJob = scope.launch {
                if (!quiet) delay(minOf(1500L * cuts, 6_000L))
                resumeAt = lastPos
                reloadKey++
            }
            return true
        }
        /**
         * Replay : le serveur n'a rien donné à l'endroit demandé (passage absent, ou deux coupures de suite) ; on revient là
         * où on en était, au lieu de rester sur une erreur.
         */
        fun undoReplayJump(reason: String): Boolean {
            val from = replayJump[0]
            if (replay == null || readySeen || from < 0) return false
            replayJump[0] = -1L
            infoToast = reason
            askReplay(from)
            return true
        }
        cb.onPlayingChanged = { isPlaying = it }
        cb.onBuffering = { buffering = it }
        cb.onTooSlow = { ms -> if (replay != null) jumpReplay(replay, replayBase + ms, exact = false) }
        cb.onReady = ready@{
            // Écran noir avec le son : un MPEG-2 ou un HEVC que l'appareil ne sait pas décoder
            if (!readySeen && engine.pictureUnreadable) {
                if (tryVlc("Cet appareil ne lit pas l'image avec ExoPlayer : essai avec VLC…")) return@ready
                infoToast = "Cet appareil ne lit pas l'image avec ExoPlayer. Essaie VLC : bouton « EXO » en bas."
            }
            errorText = null
            retries = 0
            readySeen = true
            buffering = false
            // Replay, serveur trop lent pour passer le début de la minute : pour avancer quand même, on part de la suivante
            val (from, to) = replayJump
            replayJump[0] = -1L
            if (replay != null && from >= 0 && to > from && playedMs() < from + 3_000) {
                askReplay(((to + 59_999) / 60_000).coerceAtMost((replay.durationMs - 1) / 60_000) * 60_000)
            }
        }
        cb.onEnded = {
            val early = duration > 0 && lastPos < duration - (if (replay != null) 60_000L else maxOf(90_000L, duration / 15))
            cb.networkError = false
            when {
                live != null -> engine.restart()
                undoReplayJump(NO_REPLAY_HERE) -> Unit
                replay != null && lastPos < 5_000 -> {
                    errorFinal = true
                    errorText = "Le serveur n'a rien envoyé pour ce replay."
                    buffering = false
                }
                replay != null && early && atLive(replay, lastPos) -> vm.replayToLive(replay)
                // Flux coupé bien avant la fin : ce n'est pas la fin du film (on ne lance pas l'épisode suivant)
                early && resumeAfterCut(more = replay != null) -> Unit
                early -> {
                    errorFinal = true
                    errorText = if (replay != null) "Le replay s'arrête ici : ton fournisseur n'a pas la suite."
                    else "La lecture s'est arrêtée avant la fin : la connexion avec le serveur a été coupée."
                    buffering = false
                }
                vm.sleepAtEnd -> vm.goToSleep() // minuterie « à la fin de l'épisode »
                nextEp != null && !nextCancelled && vm.autoNextEpisode -> playNext()
                // Vidéo vide : le serveur a répondu, mais sans rien envoyer
                duration <= 0 && lastPos < 5_000 -> {
                    errorFinal = true
                    errorText = "Le serveur n'a rien envoyé pour cette vidéo."
                    buffering = false
                }
                // Film terminé : retour à la fiche (avant, l'écran restait noir et allumé)
                else -> vm.back()
            }
        }
        cb.onError = { msg ->
            if (!com.razhalpox.iptvtablette.data.isOnline(context)) {
                pausedAtCut = pausedAtCut || (vod != null && engine.paused)
                errorFinal = false
                errorText = NO_NETWORK
                waitNetwork = true
            } else if (live != null && retries < 3) {
                retries++
                errorFinal = false
                errorText = "Reconnexion… ($retries/3)"
                val at = liveIndex
                retryJob?.cancel()
                retryJob = scope.launch {
                    delay(1500L * retries)
                    if (at == liveIndex) engine.restart() // on a pu changer de chaîne entre-temps
                }
            } else if (moreToTry) {
                errorFinal = false
                errorText = "Recherche d'un format qui fonctionne…"
            } else if ((!cb.networkError || cuts >= 2) && undoReplayJump(if (cb.nothingThere) NO_REPLAY_HERE else msg)) {
                errorFinal = false
            } else if (!resumeAfterCut()) {
                errorFinal = true
                errorText = if (replay != null && lastPos >= 5_000 && cb.nothingThere) "Le replay s'arrête ici : ton fournisseur n'a pas la suite." else msg
                buffering = false
            }
        }
        cb.onVideoHeight = { h ->
            videoInfo = when {
                h >= 2000 -> "4K"
                h >= 1000 -> "FHD"
                h >= 700 -> "HD"
                h > 0 -> "SD"
                else -> ""
            }
        }
        cb.onTracksChanged = { tracksVersion++ }
        onDispose {
            retryJob?.cancel()
            if (vod != null) {
                // Après une erreur, le lecteur peut annoncer 0 : on garde la dernière position sûre
                val pos = if (errorText != null) lastPos else currentPos()
                resumeAt = pos
                val d = totalMs().takeIf { it > 0 } ?: duration
                if (d > 0 && pos > 0) vm.recordProgress(vod, watchedMs(pos, d), d)
            }
            // Autre lecteur choisi pendant les appuis : il part directement de là
            seekWait[0]?.cancel()
            seekTarget = -1L
            seekPaused = false
            engine.release()
        }
    }

    // Plus de réseau du tout (Wi-Fi coupé…) : inutile d'insister, la lecture repart dès qu'il revient
    LaunchedEffect(waitNetwork) {
        if (!waitNetwork) return@LaunchedEffect
        while (!com.razhalpox.iptvtablette.data.isOnline(context)) delay(1000)
        delay(2000) // le temps que la connexion soit vraiment utilisable
        if (lastPos > 0) resumeAt = lastPos
        waitNetwork = false
        reloadKey++
    }

    // Chargement du flux (et à chaque changement de chaîne)
    LaunchedEffect(liveIndex, useAlt, engine, reloadKey) {
        audioPrefDone = false
        textPrefDone = false
        errorText = null
        errorFinal = false
        retries = 0
        buffering = true
        readySeen = false
        videoInfo = ""
        if (live != null && channel != null) {
            if (useVlc) CrashGuard.vlcStart(context, channel.key, channel.name) else CrashGuard.vlcStop(context)
            engine.load(vm.liveUrl(channel, useAlt), 0L)
            // Pas d'image au bout de 10 s : autre format (TS <-> HLS), puis VLC en automatique
            // (avec ses deux formats aussi), puis abandon. Les flux 4K mettent plus longtemps à démarrer.
            delay(if (useVlc) 14_000 else if (uhd) 20_000 else 10_000)
            if (!readySeen && !com.razhalpox.iptvtablette.data.isOnline(context)) {
                errorText = NO_NETWORK // ce n'est pas la faute de la chaîne : on n'essaie pas VLC pour rien
                waitNetwork = true
            } else if (!readySeen) {
                if (!switched && channel.url.isEmpty()) {
                    switched = true
                    useAlt = !useAlt
                } else if (!tryVlc("Pas d'image avec ExoPlayer : essai avec VLC…")) {
                    engine.stopStream()
                    buffering = false
                    errorFinal = true
                    errorText = "Cette chaîne ne répond pas. Elle est peut-être en panne chez ton fournisseur."
                }
            }
        } else if (vod != null) {
            val start = when {
                resumeAt > 0 -> resumeAt
                vod.resumeKey.isNotEmpty() -> vm.prefs.getResume(vod.resumeKey)
                else -> 0L
            }
            if (replay != null) {
                val minute = ((start + 3_000) / 60_000).coerceIn(0, (replay.durationMs - 1) / 60_000)
                val skip = start - minute * 60_000
                replayBase = minute * 60_000
                engine.loadReplay(vm.replayUrl(replay, minute) ?: vod.url, if (skip > 3_000 && engine.canSkip(skip)) skip else 0L)
            } else engine.load(vod.url, start)
            if (pausedAtCut) { pausedAtCut = false; engine.pause() }
        }
    }

    // « Récentes » après quelques secondes : les chaînes traversées en zappant n'y entrent plus
    LaunchedEffect(channel?.key) {
        val ch = channel ?: return@LaunchedEffect
        delay(5_000)
        vm.markRecent(ch)
        while (true) {
            delay(60_000)
            if (isPlaying) vm.addWatchMinute(ch)
        }
    }

    // VLC lit correctement depuis une minute : la trace de démarrage n'a plus lieu d'être
    LaunchedEffect(engine, readySeen) {
        if (useVlc && readySeen) {
            delay(60_000)
            CrashGuard.vlcStop(context)
        }
    }
    DisposableEffect(engine) { onDispose { CrashGuard.vlcStop(context) } }

    // VLC qui décroche : HEVC (jamais entrelacé) ou trop d'images perdues -> mode performance
    LaunchedEffect(engine, readySeen) {
        if (!useVlc || vlcPerf || !readySeen || deinterlace == 0) return@LaunchedEffect
        delay(1500)
        val codec = engine.videoCodec().lowercase()
        if ("hevc" in codec || "265" in codec) {
            infoToast = "Vidéo HEVC : passage de VLC en mode performance"
            channel?.let { vm.rememberVlcPerf(it) }
            vlcPerf = true
            return@LaunchedEffect
        }
        while (true) {
            delay(2000)
            val (shown, lost) = engine.frameStats()
            if (lost > 40 && lost * 2 > shown) {
                infoToast = "L'appareil ne suit pas : passage de VLC en mode performance"
                channel?.let { vm.rememberVlcPerf(it) }
                vlcPerf = true
                return@LaunchedEffect
            }
        }
    }
    LaunchedEffect(infoToast) {
        if (infoToast != null) {
            delay(3500)
            infoToast = null
        }
    }

    // Si un autre format a fonctionné, on le retient pour cette chaîne
    LaunchedEffect(readySeen) {
        if (readySeen && live != null && channel != null) {
            vm.rememberWorkingFormat(channel, useAlt)
            if (autoEngine) vm.rememberVlcChannel(channel, useVlc)
        }
    }

    // Direct bloqué en chargement plus de 15 s alors qu'il marchait : on relance le flux
    LaunchedEffect(buffering, readySeen) {
        if (buffering && readySeen && live != null) {
            delay(15_000)
            if (buffering) engine.restart()
        }
    }

    LaunchedEffect(controlsVisible) { if (!controlsVisible) { navMode = false; stepMenu = false; onSeekBar = false; endSeek() } }
    // Hors mode navigation, la sélection reste sur le lecteur : les flèches zappent ou avancent
    // (panneau d'erreur : elle va sur « Réessayer »)
    LaunchedEffect(navMode, showList, dialogOpen, guideMode, errorPanel) {
        if (!guideMode && !navMode && !showList && !dialogOpen) {
            if (isTv && errorPanel) retryFocus.requestWhenReady()
            else try { rootFocus.requestFocus() } catch (_: IllegalStateException) { }
        }
    }
    // En mode navigation, la sélection va dans les commandes (barre du bas en direct, Lecture/Pause sinon)
    LaunchedEffect(navMode) {
        if (navMode) {
            delay(80)
            try { (if (live != null) barFocus else playFocus).requestFocus() } catch (_: IllegalStateException) { }
        }
    }
    // Panneau ouvert depuis les commandes : en le fermant, la sélection revient sur son bouton (elle disparaissait,
    // et le Retour suivant quittait le lecteur)
    var listWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showList) {
        if (!showList && listWasOpen && navMode) listFocus.requestWhenReady(4)
        listWasOpen = showList
    }
    // Choix du saut : la sélection va sur le saut actuel, et revient sur la pastille si on le referme sans choisir
    var stepWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(stepMenu) {
        if (isTv && stepMenu) stepChoice.requestWhenReady()
        else if (isTv && stepWasOpen && navMode) stepFocus.requestWhenReady(4)
        stepWasOpen = stepMenu
    }
    LaunchedEffect(showEpgInfo) {
        if (showEpgInfo) {
            delay(15_000)
            showEpgInfo = false
        }
    }

    // Langue audio et sous-titres préférés, dès que les pistes sont connues
    LaunchedEffect(tracksVersion, engine) {
        if (audioPrefDone && textPrefDone) return@LaunchedEffect
        delay(400) // laisse le temps aux pistes d'arriver toutes
        val audio = engine.audioTracks()
        if (!audioPrefDone && audio.isNotEmpty()) {
            val inLang = if (vm.audioLang == 0) emptyList() else audio.filter { trackIsLang(it.label, vm.audioLang) }
            var target = inLang.firstOrNull()
            if (vm.preferSurround) {
                // La piste 5.1 ou 7.1 de la même langue, s'il y en a une
                val base = target ?: audio.firstOrNull { it.selected }
                val same = inLang.ifEmpty { audio.filter { it.label.substringBefore(" · ") == base?.label?.substringBefore(" · ") } }
                same.maxByOrNull { it.channels }?.let { if (it.channels > (base?.channels ?: 0)) target = it }
            }
            target?.let { if (!it.selected) engine.select(it) }
            audioPrefDone = true
            return@LaunchedEffect // la sélection relance l'effet avec les pistes à jour
        }
        if (audioPrefDone && !textPrefDone) {
            val audioFr = engine.audioTracks().firstOrNull { it.selected }?.let { trackIsLang(it.label, 1) } ?: false
            val texts = engine.textTracks()
            when (vm.subtitleMode) {
                0 -> textPrefDone = true
                1 -> { if (!engine.isTextDisabled()) engine.disableText(); textPrefDone = true }
                else -> {
                    if (vm.subtitleMode == 3 && audioFr) {
                        if (!engine.isTextDisabled()) engine.disableText()
                        textPrefDone = true
                    } else if (texts.isNotEmpty()) {
                        val fr = texts.firstOrNull { trackIsLang(it.label, 1) }
                        if (fr != null) { if (!fr.selected) engine.select(fr) } else if (vm.subtitleMode == 3) Unit
                        textPrefDone = true
                    }
                }
            }
        }
    }

    // AFR (boîtiers TV) : une fois l'image lancée, la sortie HDMI prend la fréquence de la vidéo.
    // Rien ne change entre deux chaînes de même fréquence ; à la sortie du lecteur, le système reprend la main.
    val afrActivity = remember(context) { context.findActivityOrNull() }
    androidx.compose.runtime.DisposableEffect(afrActivity) {
        // Pas de retour immédiat : en changeant de chaîne depuis la liste, l'écran garde sa fréquence
        onDispose { if (afrActivity != null) Afr.releaseLater(afrActivity, 4000) }
    }
    LaunchedEffect(engine, liveIndex, vod, useAlt) {
        val act = afrActivity ?: return@LaunchedEffect
        if (!isTv || !vm.afrEnabled) return@LaunchedEffect
        // Le temps de mesurer la cadence, on garde la fréquence actuelle
        Afr.releaseLater(act, 25_000)
        // Un même message n'est affiché qu'une fois de suite (pas à chaque chaîne)
        fun notice(msg: String) { if (vm.afrLastNotice != msg) { vm.afrLastNotice = msg; infoToast = msg } }
        var fps = 0f
        for (i in 0 until 20) { // jusqu'à 20 s pour que le moteur connaisse la cadence
            delay(1000)
            if (!readySeen) continue
            fps = engine.videoFrameRate()
            if (fps > 0f) break
        }
        // Chaque cas affiche un court message : ça permet de savoir pourquoi l'AFR agit ou non
        fun hz(r: Float) = "%.2f".format(r).trimEnd('0').trimEnd('.', ',')
        if (fps <= 0f) {
            // Avec VLC : prévenu une seule fois par session ; sinon cadence vraiment inconnue
            if (!useVlc) notice("AFR : cadence de la vidéo inconnue")
            else if (!vm.afrVlcNoticeShown) { vm.afrVlcNoticeShown = true; vm.afrLastNotice = null; infoToast = "AFR : fonctionne avec le moteur EXO (pas avec VLC)" }
            Afr.cancelRelease(); Afr.apply(act, 0)
            return@LaunchedEffect
        }
        val d = Afr.display(act) ?: return@LaunchedEffect
        val mode = Afr.pickMode(d, fps)
        if (mode == null) {
            val cur = d.mode
            val rates = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .map { hz(it.refreshRate) }.distinct().joinToString(", ")
            notice("AFR : vidéo à ${hz(fps)} i/s, mais le boîtier ne propose que $rates Hz en ${cur.physicalWidth}×${cur.physicalHeight}")
            Afr.cancelRelease(); Afr.apply(act, 0)
            return@LaunchedEffect
        }
        Afr.cancelRelease()
        // Message seulement si l'écran n'était pas déjà à cette fréquence
        val already = Afr.alreadyAt(d, mode)
        Afr.apply(act, mode.modeId)
        if (already) vm.afrLastNotice = null
        else notice("AFR : passage en ${hz(mode.refreshRate)} Hz (vidéo à ${hz(fps)} i/s)")
    }

    // Minutages des génériques : demandés une fois la durée connue (elle dit si c'est la même version de l'épisode)
    LaunchedEffect(vod) {
        val v = vod ?: return@LaunchedEffect
        if (!v.resumeKey.startsWith("ep:") || vm.skipIntroMode == 2) return@LaunchedEffect
        skipStatus = "recherche…"
        // La durée aide à choisir la bonne version, mais si le lecteur ne la donne pas vite, on cherche sans
        val d = kotlinx.coroutines.withTimeoutOrNull(10_000) {
            androidx.compose.runtime.snapshotFlow { duration }.first { it > 0 }
        } ?: 0L
        val r = vm.skipSegmentsFor(v, d)
        segs = r.segments
        skipStatus = r.status
    }
    // Dans un générique ou le résumé : bouton « Passer », ou saut automatique (une seule fois : si on y revient, on a le bouton)
    // (clé « engine » aussi : si on bascule EXO/VLC pendant l'épisode, le saut vise le nouveau lecteur)
    LaunchedEffect(vod, engine) {
        if (vod == null) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            val sg = segs
            if (sg == null || vm.skipIntroMode == 2 || seeking) null // barre qui défile : rien à passer tant qu'on n'est pas arrivé
            else skipAt(sg, position, duration, card = nextEp != null && vm.autoNextEpisode)
        }.collect { s ->
            if (s?.toMs != null && vm.skipIntroMode == 1 && autoSkipped.add(s.id)) {
                jumpTo(s.toMs)
                skipTarget = null
                infoToast = s.done
            } else {
                skipTarget = s
            }
        }
    }

    // Épisodes de la série (panneau « Épisodes »), puis épisode suivant, tiré de la même liste
    LaunchedEffect(vod) {
        if (vod == null || !vod.resumeKey.startsWith("ep:")) return@LaunchedEffect
        episodeList = vm.episodesFor(vod)
        nextEp = vm.nextEpisodeFor(vod)
    }
    // Dans les 20 dernières secondes : la carte apparaît, compte à rebours de 10 s puis lancement
    // (la position est suivie dans l'effet, pas en clé : sinon tout le lecteur se recomposait deux fois par seconde)
    // Quand le minutage du générique de fin est connu, elle apparaît dès qu'il commence, sauf s'il est suivi d'une scène :
    // on laisse alors l'épisode aller jusqu'au bout.
    LaunchedEffect(nextEp) {
        if (nextEp == null) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { if (seeking) null else Triple(position, duration, segs) }.collect { now ->
            val (pos, dur, sg) = now ?: return@collect // en plein saut : la position affichée n'est pas celle du film
            if (nextCancelled || nextLaunched || dur < 120_000) return@collect
            val known = sg?.takeIf { vm.skipIntroMode != 2 }
            val credits = known?.creditsAt(pos, dur)
            nextInCredits = credits != null && credits.sceneMs == null
            val tail = if (known?.endings(dur)?.any { it.sceneMs != null } == true) NEXT_COUNTDOWN_MS + 1_000 else 20_000
            val zone = nextInCredits || dur - pos <= tail
            if (zone != nextZone) {
                nextZone = zone
                nextLeftMs = NEXT_COUNTDOWN_MS // revenu en arrière dans l'épisode : la carte disparaît et repart de 10 s
            }
        }
    }
    // Le compte à rebours s'arrête pendant une pause
    LaunchedEffect(nextVisible, engine) {
        if (!nextVisible) return@LaunchedEffect
        while (nextLeftMs > 0) {
            delay(250)
            if (engine.isPlaying) nextLeftMs -= 250
        }
        playNext()
    }

    // Position de lecture (films / séries) + sauvegarde régulière pour la reprise
    LaunchedEffect(engine) {
        var tick = 0
        while (true) {
            tick++
            position = currentPos()
            // Pendant une erreur, le lecteur annonce une durée inconnue : on garde la bonne
            totalMs().let { if (it > 0 || errorText == null) duration = it }
            if (vod != null && readySeen && position > 0 && errorText == null && !seeking) {
                lastPos = position
                // Une minute sans coupure : les reprises automatiques redeviennent disponibles
                if (cuts > 0 && position > lastCutAt + 60_000) cuts = 0
            }
            if (showInfo) techInfo = engine.techInfo() + if (skipStatus.isNotEmpty()) "\nGénériques : $skipStatus" else ""
            if (videoInfo.isEmpty() && tick % 4 == 0) {
                val h = engine.videoHeight
                if (h > 0) videoInfo = when {
                    h >= 2000 -> "4K"
                    h >= 1000 -> "FHD"
                    h >= 700 -> "HD"
                    else -> "SD"
                }
            }
            if (vod != null && vod.resumeKey.isNotEmpty() && tick % 20 == 0 && duration > 0 && !seeking) {
                vm.recordProgress(vod, watchedMs(position, duration), duration)
            }
            delay(500)
        }
    }

    // Masquage automatique des commandes (le temps de choisir, si le menu des sauts est ouvert)
    LaunchedEffect(controlsVisible, interaction, showList, dialogOpen, isPlaying, stepMenu, vm.panelSeconds) {
        if (controlsVisible && !showList && !dialogOpen && isPlaying) {
            delay(if (stepMenu) 10_000L else vm.panelSeconds * 1000L)
            controlsVisible = false
        }
    }
    LaunchedEffect(resizeToast) {
        if (resizeToast != null) {
            delay(1500)
            resizeToast = null
        }
    }

    // Petite fenêtre : la vidéo seule, sans commandes ni panneaux
    LaunchedEffect(vm.inPip) {
        if (vm.inPip) {
            controlsVisible = false; showList = false; showTracks = false; showSubStyle = false; showPicture = false
            showMore = false; showSleep = false; showDelay = false; showRecord = false; showEpgInfo = false; guideMode = false; stepMenu = false
        }
    }

    // Mise en arrière-plan : on coupe le direct (libère la connexion), on met en pause un film
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (live != null) {
            engine.stopStream()
            stoppedInBackground = true
        } else {
            seekPaused = false // saut en cours : il se fera, mais la lecture ne repart pas toute seule
            engine.pause()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (live != null && stoppedInBackground) {
            stoppedInBackground = false
            engine.restart()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Choix d'un autre lecteur annulé : la chaîne reprend
        if (vm.leaving && live != null) engine.play()
        vm.leaving = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { onRemoteKey(it) }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        // Commandes affichées : les sous-titres remontent au-dessus, au lieu de passer derrière
        val screenH = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
        val barH = with(androidx.compose.ui.platform.LocalDensity.current) { (if (vod != null) 122.dp else 82.dp).toPx() }
        val lift = if (controlsVisible && !guideMode && screenH > 0) barH / screenH else 0f
        val ratio = RESIZE_MODES[resizeIdx].second.takeIf { !guideMode && !vm.inPip }
        key(engine) {
            AndroidView(
                factory = { ctx -> engine.createView(ctx) },
                update = { engine.configureView(it, if (vm.inPip) 0 else if (ratio != null) 1 else resizeIdx, vm.subtitleStyle, lift) },
                onRelease = { engine.releaseView(it) },
                modifier = if (guideMode && vm.guideOpacity >= 100) {
                    Modifier
                        .padding(start = GUIDE_VIDEO_PAD, top = GUIDE_VIDEO_PAD)
                        .size(GUIDE_VIDEO_W, GUIDE_VIDEO_H)
                } else if (ratio != null) {
                    // 16:9 ou 4:3 imposés : la plus grande image de cette forme, au milieu de l'écran
                    Modifier.align(Alignment.Center).aspectRatio(ratio)
                } else Modifier.fillMaxSize(),
            )
        }
        if (vm.inPip) return@Box

        // Couche des gestes : appui = afficher/masquer, double appui = reculer ou avancer, glisser = changer de chaîne
        Box(
            Modifier
                .fillMaxSize()
                // « engine » : sans lui, après un passage EXO <-> VLC, le double appui s'adressait encore à l'ancien lecteur
                .pointerInput(live != null, engine) {
                    detectTapGestures(
                        onTap = {
                            if (controlsVisible) controlsVisible = false else poke()
                        },
                        onDoubleTap = { off ->
                            if (live == null) {
                                val step = vm.seekStepSeconds * 1000L
                                if (off.x < size.width / 2) seekBy(-step) else seekBy(step)
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    var total = 0f
                    var rightSide = true
                    var start = 0f
                    detectVerticalDragGestures(
                        onDragStart = { off ->
                            total = 0f
                            rightSide = off.x > size.width / 2
                            if (vm.swipeMode == 0) {
                                start = if (rightSide) {
                                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                } else {
                                    currentBrightness()
                                }
                                gaugeType = if (rightSide) 1 else 2
                                gaugeValue = start
                            }
                        },
                        onDragEnd = {
                            if (vm.swipeMode == 1) {
                                if (live != null) {
                                    val dir = if (vm.swipeInverted) -1 else 1
                                    if (total < -120f) zap(dir) else if (total > 120f) zap(-dir)
                                }
                            } else {
                                if (!rightSide) vm.prefs.playerBrightness = gaugeValue
                                gaugeTick++
                            }
                        },
                        onDragCancel = { gaugeTick++ },
                        onVerticalDrag = { change, dy ->
                            total += dy
                            if (vm.swipeMode == 0) {
                                change.consume()
                                // une course de 60 % de la hauteur de l'écran = de 0 à 100 %
                                val v = (start - total / (size.height * 0.6f)).coerceIn(0f, 1f)
                                gaugeValue = v
                                if (rightSide) setVolume(v) else setBrightness(v)
                            }
                        },
                    )
                }
        )

        if (gaugeType != 0) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 90.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when {
                        gaugeType == 2 -> Icons.Filled.BrightnessMedium
                        gaugeValue <= 0f -> Icons.AutoMirrored.Filled.VolumeOff
                        else -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(14.dp))
                LinearProgressIndicator(
                    progress = { gaugeValue },
                    modifier = Modifier
                        .width(220.dp)
                        .height(6.dp),
                    color = Accent, trackColor = Surface3, drawStopIndicator = {},
                )
                Spacer(Modifier.width(14.dp))
                Text("${(gaugeValue * 100).roundToInt()} %", color = Color.White, fontSize = 16.sp, modifier = Modifier.width(52.dp))
            }
        }

        if (buffering && errorText == null && !guideMode) {
            CircularProgressIndicator(color = Accent, modifier = Modifier
                .align(Alignment.Center)
                .size(56.dp))
        }
        errorText?.takeIf { !guideMode }?.let {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 600.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(it, color = Color.White, fontSize = 17.sp, lineHeight = 24.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (errorFinal) {
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.padding(top = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        com.razhalpox.iptvtablette.ui.PrimaryButton(
                            "Réessayer",
                            {
                                retries = 0
                                cuts = 0
                                errorText = null
                                buffering = true
                                // Film : on repart de là où on en était (avant, il recommençait au début)
                                if (live != null) switched = false else if (lastPos > 0) resumeAt = lastPos
                                reloadKey++
                            },
                            Modifier.focusRequester(retryFocus), icon = Icons.Filled.Refresh, height = 48.dp,
                        )
                        com.razhalpox.iptvtablette.ui.GhostButton(
                            if (useVlc) "Essayer avec ExoPlayer" else "Essayer avec VLC",
                            {
                                triedVlc = true
                                switched = false
                                useVlc = !useVlc
                                if (live != null && channel != null) vm.setManualEngine(channel, useVlc)
                            },
                            height = 48.dp,
                        )
                    }
                }
            }
        }
        infoToast?.let {
            Text(
                it, color = Color.White, fontSize = 16.sp, lineHeight = 22.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 24.dp, end = 24.dp, bottom = 120.dp)
                    .widthIn(max = 640.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        resizeToast?.let {
            Text(
                "Format : $it", color = Color.White, fontSize = 18.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible && !guideMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                // ---- Bandeau du haut ----
                Row(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        // Le dégradé descend plus bas que le texte : la 2e et la 3e ligne se lisent aussi sur une image claire
                        .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.6f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent))
                        .avoidCutout()
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 38.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.back() }, modifier = Modifier.focusRing(24.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    if (channel != null) {
                        ChannelLogo(channel.logo, channel.name, 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (vm.showChannelNumbers) "${channel.num}  ${channel.name}" else channel.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val p = vm.nowProgramme(channel)
                            if (p != null) {
                                Text("${formatTime(p.start)} – ${formatTime(p.stop)}  ${p.title}", color = Color(0xFFDDE3EA), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val f = ((vm.now - p.start).toFloat() / (p.stop - p.start).toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { f },
                                    modifier = Modifier
                                        .width(320.dp)
                                        .padding(vertical = 5.dp)
                                        .height(3.dp),
                                    color = Accent, trackColor = Surface3, drawStopIndicator = {},
                                )
                            }
                            vm.nextProgramme(channel)?.let { n ->
                                Text("Ensuite : ${formatTime(n.start)}  ${n.title}", color = Color(0xFFC9D1DC), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else if (vod != null) {
                        Column(Modifier.weight(1f)) {
                            Text(vod.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (vod.subtitle.isNotBlank()) Text(vod.subtitle, color = Color(0xFFDDE3EA), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (recordingId != null) {
                        Icon(Icons.Filled.FiberManualRecord, contentDescription = "Enregistrement en cours", tint = LiveRed, modifier = Modifier.size(20.dp))
                        Text("REC", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, end = 14.dp))
                    }
                    if (videoInfo.isNotEmpty()) {
                        Text(
                            videoInfo, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                    }
                    Text(formatTime(vm.now), color = Color.White, fontSize = 18.sp)
                }

                if (livePaused && errorText == null) {
                    RoundButton(Icons.Filled.PlayArrow, "Reprendre le direct", 84, Modifier.align(Alignment.Center)) { togglePlay() }
                }
                // ---- Boutons centraux (films / séries), sauf pendant un message d'erreur : ils passaient par-dessus ----
                // (téléphone et télé : le choix du saut prend leur place)
                val room = !stepMenu || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 560
                if (vod != null && errorText == null && room) {
                    Row(
                        Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SeekButton(vm.seekStepSeconds, forward = false) { seekBy(-vm.seekStepSeconds * 1000L) }
                        RoundButton(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Lecture/Pause", 84, Modifier.focusRequester(playFocus),
                        ) { togglePlay() }
                        SeekButton(vm.seekStepSeconds, forward = true) { seekBy(vm.seekStepSeconds * 1000L) }
                    }
                }

                // ---- Bandeau du bas ----
                Column(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.88f)))
                        .avoidCutout()
                        .padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 12.dp),
                ) {
                    var stepX by remember { mutableIntStateOf(0) } // milieu de la pastille « 10 s »
                    if (vod != null && stepMenu) {
                        StepMenu(vm.seekStepSeconds, stepX, stepChoice) { seconds ->
                            vm.setSeekStepPref(seconds)
                            stepMenu = false
                            if (isTv) {
                                // Les flèches servent tout de suite à avancer et reculer
                                navMode = false
                                infoToast = "Flèches ◀ ▶ : sauts de ${seekStepLabel(seconds)}"
                            }
                            poke()
                        }
                    }
                    if (vod != null) {
                        SeekBar(
                            position = { position },
                            duration = { duration },
                            onDrag = { ms -> startSeek(); seekTarget = ms; position = ms },
                            onDrop = { endSeek() },
                            onArrow = { direction, key -> barKey(direction, key) },
                            onOk = { togglePlay() },
                            modifier = Modifier.onFocusChanged { onSeekBar = it.isFocused },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (live != null) {
                            BarButton(Icons.Filled.SkipPrevious, "Chaîne précédente", modifier = Modifier.focusRequester(barFocus)) { zap(-1) }
                            BarButton(Icons.Filled.SkipNext, "Chaîne suivante") { zap(+1) }
                            BarButton(Icons.AutoMirrored.Filled.List, "Liste des chaînes", modifier = Modifier.focusRequester(listFocus)) { showList = true; poke() }
                            BarButton(Icons.Filled.DateRange, "Guide TV") { controlsVisible = false; guideMode = true }
                            if (channel != null && vm.canReplay(channel)) {
                                BarButton(Icons.Filled.History, "Replay de la chaîne") { vm.navigate(Screen.Replay(channel)) }
                            }
                            if (channel != null) {
                                val fav = vm.isFavorite(channel.key)
                                BarButton(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favori", if (fav) Color(0xFFFFC94D) else Color.White) {
                                    vm.toggleFavorite(channel.key); poke()
                                }
                            }
                        }
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            if (vod != null) {
                                SeekTime({ position }, { duration }, jump = { if (seeking) seekTarget - seekFrom else null }, Modifier.padding(end = 16.dp))
                            }
                            Text(
                                when {
                                    isTv && seeking -> if (navMode && !onSeekBar) "Retour : annuler" else "OK : y aller · Retour : annuler"
                                    isTv && livePaused -> "OK : reprendre"
                                    isTv && live != null -> if (navMode) "Retour : quitter les commandes" else "OK : guide · ▲▼ : menu · Ch/Pg : zapper · ◀ : liste · Info"
                                    isTv && stepMenu -> "◀ ▶ ▲ ▼ : choisir · OK : valider · Retour : fermer"
                                    isTv && onSeekBar -> "◀ ▶ : 1 min, maintenir pour défiler · OK : pause"
                                    isTv -> if (navMode) "Retour : quitter les commandes" else "OK : pause · ◀ ▶ : ${seekStepLabel(vm.seekStepSeconds)} · ▲▼ : commandes"
                                    vm.swipeMode == 0 -> "Glisser à droite : volume · à gauche : luminosité"
                                    live != null -> "Glisse vers le haut ou le bas pour changer de chaîne"
                                    else -> ""
                                },
                                color = Color(0xFFC9D1DC), fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                // Prend seulement la place libre : elle ne pousse plus les boutons de droite hors de l'écran
                                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).ifWider(110.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        if (vod != null) {
                            StepPill(
                                seekStepLabel(vm.seekStepSeconds),
                                Modifier
                                    .onPlaced { stepX = (it.positionInParent().x + it.size.width / 2f).roundToInt() }
                                    .focusRequester(stepFocus),
                            ) { stepMenu = !stepMenu; poke() }
                            Spacer(Modifier.width(10.dp))
                        }
                        // Bascule ExoPlayer <-> VLC
                        Text(
                            if (useVlc) "VLC" else "EXO",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .focusRing(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (useVlc) Color(0xFFFF8800) else Surface3)
                                .pillClickable {
                                    triedVlc = true
                                    switched = false
                                    useVlc = !useVlc
                                    if (live != null && channel != null) vm.setManualEngine(channel, useVlc)
                                    poke()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        // Toujours là, même quand le minutage du générique de fin est inconnu
                        if (nextEp != null) BarButton(Icons.Filled.SkipNext, "Épisode suivant") { playNext() }
                        if (live == null && episodeList != null) BarButton(Icons.Filled.VideoLibrary, "Épisodes", modifier = Modifier.focusRequester(listFocus)) { showList = true; poke() }
                        if (useVlc) BarButton(Icons.Filled.Tune, "Réglages de l'image") { showPicture = true; poke() }
                        BarButton(Icons.Filled.Info, "Infos techniques") { showInfo = !showInfo; techInfo = engine.techInfo() + if (skipStatus.isNotEmpty()) "\nGénériques : $skipStatus" else ""; poke() }
                        BarButton(Icons.Filled.Subtitles, "Audio et sous-titres") { showTracks = true; poke() }
                        BarButton(Icons.Filled.AspectRatio, "Format de l'image") { nextFormat() }
                        BarButton(Icons.Filled.MoreVert, "Plus de fonctions") { showMore = true; poke() }
                    }
                }
            }
        }

        if (vm.playerClock && !controlsVisible && !guideMode) PlayerClock(vm.now, Modifier.align(Alignment.TopEnd).avoidCutout())

        if (showInfo && techInfo.isNotEmpty()) {
            Text(
                techInfo, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 100.dp, end = 20.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(12.dp),
            )
        }

        if (showEpgInfo && !guideMode) {
            InfoPanel(vm, channel, vod, Modifier.align(Alignment.BottomStart))
        }
        // ---- Passer un générique / le résumé ----
        val sk = skipTarget
        if (sk != null && !nextVisible && !guideMode) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = if (stepMenu) STEP_MENU_TOP else 110.dp)
            ) {
                com.razhalpox.iptvtablette.ui.PrimaryButton(
                    if (isTv && !controlsVisible) "${sk.label} (OK)" else sk.label,
                    { skipNow(sk) },
                    icon = Icons.Filled.SkipNext, height = 50.dp,
                )
            }
        }
        // ---- Épisode suivant ----
        val n = nextEp
        if (nextVisible && n != null) {
            NextEpisodeCard(
                n, { nextLeftMs }, onPlay = { playNext() }, onCancel = { nextCancelled = true },
                // OK et Retour agissent sur la carte, sauf si on se déplace dans les commandes
                keys = isTv && !navMode, credits = nextInCredits,
                Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = if (stepMenu) STEP_MENU_TOP else 110.dp),
            )
        }
        if (guideMode && live != null && channels.isNotEmpty()) {
            GuideOverlay(
                vm = vm, channels = channels, playingIndex = liveIndex.coerceIn(0, channels.lastIndex),
                onClose = { guideMode = false; poke() },
                onZap = { i ->
                    liveIndex = i
                    vm.liveIndexMemory[request] = i
                    guideMode = false
                    poke()
                },
                onCatchup = { ch, p -> guideMode = false; vm.playCatchup(ch, p) },
            )
        }

        if (numEntry.isNotEmpty()) {
            Text(
                numEntry, color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(36.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 26.dp, vertical = 8.dp),
            )
        }

        if (showList && live != null) {
            ChannelPanel(
                vm = vm, channels = channels, current = liveIndex,
                onPick = { liveIndex = it; vm.liveIndexMemory[request] = it; showList = false; poke() },
                onClose = { showList = false },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        val eps = episodeList
        if (showList && live == null && eps != null) {
            EpisodePanel(
                vm = vm, list = eps,
                onPick = { e ->
                    showList = false
                    if (e.id != eps.currentId) vm.playEpisodeFromPlayer(eps.series, e)
                },
                onClose = { showList = false },
            )
        }
    }

    if (showTracks) {
        TracksDialog(engine, tracksVersion, onStyle = { showTracks = false; showSubStyle = true }) { showTracks = false; poke() }
    }
    val episode = vod?.resumeKey?.startsWith("ep:") == true
    if (showMore) {
        val p = channel?.let { vm.nowProgramme(it) }
        fun item(icon: ImageVector, label: String, state: String? = null, action: () -> Unit) = MoreItem(icon, label, state) { showMore = false; action() }
        MoreMenu(
            listOfNotNull(
                if (channel != null && p != null && vm.canStartOver(channel, p)) item(Icons.Filled.Replay, "Revoir depuis le début") { vm.playCatchup(channel, p) } else null,
                if (channel != null) {
                    if (recordingId != null) item(Icons.Filled.Stop, "Arrêter l'enregistrement") { doAction(com.razhalpox.iptvtablette.ui.RemoteAction.RECORD) }
                    else item(Icons.Filled.FiberManualRecord, "Enregistrer") { showRecord = true }
                } else null,
                if (channel != null) item(Icons.Filled.GridView, "Multi-écrans") { vm.navigate(Screen.Multi(channel)) } else null,
                if (live != null) vm.previousChannel(channel)?.let { prev -> item(Icons.Filled.SwapHoriz, "Chaîne précédente", prev.name) { lastChannel() } } else null,
                if (live != null && readySeen) item(if (livePaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (livePaused) "Reprendre le direct" else "Mettre en pause") { togglePlay() } else null,
                item(Icons.Filled.Bedtime, "Minuterie de veille", sleepLabel(vm, episode)) { showSleep = true },
                item(Icons.Filled.GraphicEq, "Décalage du son", delayLabel(vm.audioDelayMs).takeIf { vm.audioDelayMs != 0 }) { showDelay = true },
                if (remember { pipSupported(context) }) item(Icons.Filled.PictureInPictureAlt, "Image dans l'image") { smallWindow() } else null,
                item(Icons.AutoMirrored.Filled.OpenInNew, "Ouvrir dans un autre lecteur") { openElsewhere() },
            ),
        ) { showMore = false; poke() }
    }
    if (showRecord && channel != null) {
        com.razhalpox.iptvtablette.ui.RecordDialog(vm, channel, { infoToast = "$it · à retrouver dans TV en direct → Enregistrements" }) { showRecord = false; poke() }
    }
    if (showDelay) {
        SoundDelayDialog(vm.audioDelayMs, { vm.setAudioDelayPref(it); engine.setAudioDelay(vm.audioDelayMs) }) { showDelay = false; poke() }
    }
    if (showSleep) SleepDialog(vm, channel?.let { vm.nowProgramme(it)?.stop }, vod != null, episode) { showSleep = false; poke() }
    if (showPicture) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (isTv) first.requestWhenReady() }
        NxDialog(
            onDismissRequest = { showPicture = false; poke() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .padding(24.dp),
            containerColor = Surface2.copy(alpha = 0.94f),
            title = { Text("Réglages de l'image (VLC)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Désentrelacement", color = Color.White, fontSize = 15.sp)
                    com.razhalpox.iptvtablette.ui.ChoiceBar(
                        listOf("Désactivé", "Standard", "Fluide (50 i/s)"), vm.deinterlaceMode, { vm.setDeinterlacePref(it) }, fontSize = 14.sp, focus = first,
                    )
                    Text(
                        "« Fluide » est conseillé pour le sport et les chaînes FHD. La chaîne redémarre à chaque changement.\n" +
                            "Si des images se perdent (panneau ⓘ), passe sur « Standard ».",
                        color = TextDim, fontSize = 13.sp,
                    )
                }
            },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { showPicture = false; poke() }) { Text("Fermer") } },
        )
    }
    if (showSubStyle) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (isTv) first.requestWhenReady() }
        NxDialog(
            onDismissRequest = { showSubStyle = false; poke() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .widthIn(max = 760.dp)
                .padding(24.dp),
            containerColor = Surface2.copy(alpha = 0.94f),
            title = { Text("Style des sous-titres") },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { SubtitleStyleControls(vm, showPreview = false, firstFocus = first) } },
            confirmButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = { showSubStyle = false; poke() }) { Text("Fermer") } },
        )
    }
}

@Composable
private fun RoundButton(icon: ImageVector, desc: String, sizeDp: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(sizeDp.dp)
            .focusRing((sizeDp / 2).dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .pillClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size((sizeDp * 0.6f).dp))
    }
}

/** Reculer / avancer, avec le saut réglé : le nombre dans la flèche, et « min » dessous pour des minutes. */
@Composable
private fun SeekButton(seconds: Int, forward: Boolean, onClick: () -> Unit) {
    val minutes = seconds >= 60
    val up = if (minutes) (-5).dp else 0.dp
    Box(
        Modifier
            .size(64.dp)
            .focusRing(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .pillClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Replay, contentDescription = (if (forward) "Avancer de " else "Reculer de ") + seekStepWords(seconds),
            tint = Color.White,
            modifier = Modifier.offset(y = up).size(44.dp).graphicsLayer { scaleX = if (forward) -1f else 1f },
        )
        Text(
            (if (minutes) seconds / 60 else seconds).toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            // Un peu plus bas que le milieu : la pointe de la flèche touchait le chiffre
            modifier = Modifier.offset(y = up + 4.dp),
        )
        if (minutes) {
            Text(
                "min", color = Color.White, fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
            )
        }
    }
}

/** Pastille de la barre : saut actuel des flèches ◀ ▶, des boutons ronds et du double appui. Elle ouvre [StepMenu]. */
@Composable
private fun StepPill(label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .focusRing(8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Surface3)
            .pillClickable(onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.FastRewind, contentDescription = "Choisir le saut", tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(horizontal = 5.dp))
        Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * Choix du saut, juste au-dessus de la pastille ([anchorX] : son milieu) sans sortir de l'écran : une ligne de secondes et
 * une ligne de minutes, aux cases alignées.
 */
@Composable
private fun StepMenu(current: Int, anchorX: Int, currentFocus: FocusRequester, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val rows = remember { SEEK_STEPS.partition { it < 60 }.toList() }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        // Dix cases de front, même sur un petit téléphone
        val cell = ((maxWidth - STEP_TITLE - 28.dp) / rows.maxOf { it.size } - STEP_GAP).coerceIn(32.dp, 54.dp)
        Column(
            Modifier
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0))
                    layout(constraints.maxWidth, p.height) {
                        p.place((anchorX - p.width / 2).coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0)), 0)
                    }
                }
                .keepFocus()
                .clip(shape)
                .background(Color(0xF2101722))
                .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(STEP_GAP),
        ) {
            rows.forEachIndexed { i, steps ->
                Row(horizontalArrangement = Arrangement.spacedBy(STEP_GAP), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (i == 0) "Secondes" else "Minutes", color = Color(0xFFC9D1DC), fontSize = 13.sp, maxLines = 1,
                        modifier = Modifier.width(STEP_TITLE - STEP_GAP),
                    )
                    steps.forEach { seconds ->
                        StepCell(
                            seconds, seconds == current, if (seconds == current) Modifier.focusRequester(currentFocus) else Modifier, cell,
                        ) { onPick(seconds) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCell(seconds: Int, chosen: Boolean, modifier: Modifier, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .focusRing(12.dp)
            .then(if (chosen) Modifier.selection(12.dp, 10.dp) else Modifier.clip(shape).background(Color.White.copy(alpha = 0.08f)))
            .clip(shape)
            .pillClickable(onClick)
            .size(width, 42.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (seconds >= 60) seconds / 60 else seconds).toString(),
            color = Color.White, fontSize = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { contentDescription = seekStepWords(seconds); selected = chosen },
        )
    }
}

/** Téléphone tenu à l'horizontale : les commandes évitent l'appareil photo, sur le côté de l'écran. */
@Composable
private fun Modifier.avoidCutout(): Modifier = this.windowInsetsPadding(
    WindowInsets.displayCutout.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)
)

@Composable
private fun BarButton(icon: ImageVector, desc: String, tint: Color = Color.White, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.focusRing(28.dp).size(56.dp)) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun ChannelPanel(
    vm: AppViewModel,
    channels: List<Channel>,
    current: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 3).coerceAtLeast(0))
    Box(Modifier.fillMaxSize()) {
        // zone transparente à gauche : appui = fermer (pas sélectionnable à la télécommande)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        )
        val currentFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { currentFocus.requestWhenReady() }
        Column(
            modifier
                .width(400.dp)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .keepFocus()
                .background(Surface1.copy(alpha = (vm.guideOpacity / 100f).coerceIn(0.3f, 0.96f)))
        ) {
            Text("Chaînes", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(16.dp))
            LazyColumn(state = state) {
                itemsIndexed(channels) { i, ch ->
                    val p = vm.nowProgramme(ch)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (i == current) Modifier.focusRequester(currentFocus) else Modifier)
                            .background(if (i == current) Accent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { onPick(i) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (vm.showChannelNumbers) Text(ch.num.toString(), color = TextDim, fontSize = 13.sp, modifier = Modifier.width(40.dp))
                        ChannelLogo(ch.logo, ch.name, 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, color = if (i == current) AccentText else Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p != null) Text(p.title, color = TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (i == current) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(LiveRed)
                            )
                        }
                    }
                    HorizontalDivider(color = Surface2)
                }
            }
        }
    }
}

/** « Épisode suivant dans 8 s ». Seule cette carte se redessine quand le compte à rebours avance. */
@Composable
private fun NextEpisodeCard(
    n: AppViewModel.NextEpisode, leftMs: () -> Long, onPlay: () -> Unit, onCancel: () -> Unit, keys: Boolean, credits: Boolean, modifier: Modifier,
) {
    Row(
        modifier
            .width(if (credits) 560.dp else 460.dp) // « Passer le générique » prend plus de place que « Lire »
            .clip(RoundedCornerShape(18.dp))
            .background(com.razhalpox.iptvtablette.ui.Bg.copy(alpha = 0.92f))
            .border(1.5.dp, AccentBright.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(130.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.DarkGray),
        ) {
            if (!n.image.isNullOrBlank()) coil.compose.AsyncImage(model = n.image, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Épisode suivant dans ${(leftMs().coerceAtLeast(0) + 999) / 1000} s", color = AccentBright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(n.label, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            androidx.compose.foundation.layout.FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                com.razhalpox.iptvtablette.ui.PrimaryButton(
                    (if (credits) "Passer le générique" else "Lire") + if (keys) " (OK)" else "", onPlay,
                    icon = if (credits) Icons.Filled.SkipNext else Icons.Filled.PlayArrow, height = 42.dp,
                )
                com.razhalpox.iptvtablette.ui.GhostButton(if (keys) "Retour" else "Annuler", onCancel, height = 42.dp)
            }
        }
    }
}

/** Panneau à droite du lecteur : saisons et épisodes de la série, pour en lancer un directement. */
@Composable
private fun EpisodePanel(
    vm: AppViewModel,
    list: AppViewModel.EpisodeList,
    onPick: (com.razhalpox.iptvtablette.data.Episode) -> Unit,
    onClose: () -> Unit,
) {
    val currentSeason = list.seasons.indexOfFirst { (_, eps) -> eps.any { it.id == list.currentId } }.coerceAtLeast(0)
    var seasonIdx by remember { mutableIntStateOf(currentSeason) }
    val episodes = list.seasons.getOrNull(seasonIdx)?.second.orEmpty()
    Box(Modifier.fillMaxSize()) {
        // zone transparente à gauche : appui = fermer
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        )
        Column(
            Modifier
                .width(430.dp)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .keepFocus()
                .background(Surface1.copy(alpha = (vm.guideOpacity / 100f).coerceIn(0.3f, 0.96f)))
        ) {
            Text("Épisodes", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
            Text(
                com.razhalpox.iptvtablette.data.Tmdb.displayTitle(list.series.name), color = TextDim, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (list.seasons.size > 1) {
                androidx.compose.foundation.lazy.LazyRow(
                    state = rememberLazyListState((currentSeason - 1).coerceAtLeast(0)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(list.seasons) { i, (num, _) ->
                        com.razhalpox.iptvtablette.ui.NxChip(com.razhalpox.iptvtablette.ui.seasonLabel(num), { seasonIdx = i }, filled = i == seasonIdx)
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
            HorizontalDivider(color = Surface2)
            val start = episodes.indexOfFirst { it.id == list.currentId }.coerceAtLeast(0)
            // Nouvelle saison : la liste repart au début (ou sur l'épisode en cours)
            val state = remember(seasonIdx) { androidx.compose.foundation.lazy.LazyListState((start - 1).coerceAtLeast(0)) }
            val focus = remember { FocusRequester() }
            // À l'ouverture, la télécommande arrive sur l'épisode en cours
            LaunchedEffect(Unit) { focus.requestWhenReady() }
            LazyColumn(state = state) {
                itemsIndexed(episodes) { i, e ->
                    val cur = e.id == list.currentId
                    val resume = remember(e.id) { vm.prefs.getResume("ep:${e.id}") }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (i == start && seasonIdx == currentSeason) Modifier.focusRequester(focus) else Modifier)
                            .background(if (cur) Accent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { onPick(e) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(128.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Surface2),
                            contentAlignment = Alignment.Center,
                        ) {
                            val img = e.image ?: list.series.cover
                            if (!img.isNullOrBlank()) {
                                coil.compose.AsyncImage(model = img, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            if (cur) {
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                                    Text("En cours", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Épisode ${e.number}", color = if (cur) AccentText else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            val t = remember(e.id) { com.razhalpox.iptvtablette.data.Tmdb.episodeTitle(e.title, list.series.name) }
                            if (t.isNotEmpty()) Text(t, color = TextDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (resume > 0 && !cur) Text("Reprise à ${formatDuration(resume)}", color = AccentBright, fontSize = 12.sp)
                        }
                        if (vm.isSeen("ep:${e.id}")) com.razhalpox.iptvtablette.ui.SeenBadge(Modifier.padding(start = 8.dp))
                    }
                    HorizontalDivider(color = Surface2)
                }
            }
        }
    }
}

@Composable
private fun TracksDialog(engine: Engine, version: Int, onStyle: () -> Unit, onDismiss: () -> Unit) {
    var local by remember { mutableIntStateOf(0) }
    val audio = remember(version, local) { engine.audioTracks() }
    val text = remember(version, local) { engine.textTracks() }
    val textOff = remember(version, local) { engine.isTextDisabled() }

    NxDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .padding(24.dp),
        containerColor = Surface2,
        title = { Text("Audio et sous-titres") },
        text = {
            // Chaque colonne défile : certains films ont plus de vingt pistes (la fin de la liste était coupée)
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Audio", color = AccentText, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                    if (audio.isEmpty()) Text("Aucune piste", color = TextDim)
                    Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        audio.forEachIndexed { i, o ->
                            TrackLine(o.label, o.selected, Modifier.initialFocus(o.selected || (i == 0 && audio.none { it.selected }))) { engine.select(o); local++ }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Sous-titres", color = AccentText, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                    Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        TrackLine("Désactivés", textOff || text.none { it.selected }) { engine.disableText(); local++ }
                        text.forEach { o ->
                            TrackLine(o.label, o.selected && !textOff) { engine.select(o); local++ }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = onStyle) { Text("Style des sous-titres") }
                TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Fermer") }
            }
        },
    )
}

@Composable
private fun TrackLine(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // C'est toute la ligne qui se touche : le rond était un second arrêt invisible à la télécommande
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 15.sp, lineHeight = 20.sp, color = Color.White)
    }
}

/** Fiche d'infos (touche Info) : programme en cours et suivant pour une chaîne, résumé pour un film ou un épisode. */
@Composable
private fun InfoPanel(vm: AppViewModel, channel: Channel?, vod: PlayRequest.Vod?, modifier: Modifier) {
    val plot by androidx.compose.runtime.produceState(initialValue = "", vod?.parentKey) {
        val key = vod?.parentKey.orEmpty()
        if (key.isEmpty()) return@produceState
        vm.awaitCatalog()
        val series = vm.seriesByKey(key)
        if (series != null) {
            value = series.plot
            return@produceState
        }
        val movie = vm.movieByKey(key) ?: return@produceState
        val c = vm.config ?: return@produceState
        value = try {
            vm.repo.movieInfo(c, movie).plot
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
    }
    Column(
        modifier
            .padding(start = 32.dp, end = 32.dp, bottom = 120.dp)
            .widthIn(max = 760.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(com.razhalpox.iptvtablette.ui.Bg.copy(alpha = 0.94f))
            .border(1.dp, com.razhalpox.iptvtablette.ui.Separator, RoundedCornerShape(18.dp))
            .padding(24.dp),
    ) {
        if (channel != null) {
            val now = vm.now
            val p = vm.nowProgramme(channel, now)
            val n = vm.nextProgramme(channel, now)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(channel.logo, channel.name, 56.dp)
                Spacer(Modifier.width(16.dp))
                Text(channel.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (p == null) {
                Text("Pas d'informations de programme pour cette chaîne.", color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 14.dp))
            } else {
                Text(
                    "${formatTime(p.start)} – ${formatTime(p.stop)}   ${p.title}",
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp),
                )
                val f = ((now - p.start).toFloat() / (p.stop - p.start).toFloat()).coerceIn(0f, 1f)
                com.razhalpox.iptvtablette.ui.GlowProgress(f, Modifier.fillMaxWidth().padding(vertical = 6.dp))
                if (p.desc.isNotBlank()) Text(p.desc, color = Color(0xFFDDE3EA), fontSize = 16.sp, lineHeight = 23.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            if (n != null) {
                Text(
                    "Ensuite : ${formatTime(n.start)}   ${n.title}",
                    color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (vod != null) {
            Text(vod.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (vod.subtitle.isNotBlank()) Text(vod.subtitle, color = AccentBrightColor, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp))
            if (plot.isNotBlank()) {
                Text(plot, color = Color(0xFFDDE3EA), fontSize = 16.sp, lineHeight = 23.sp, maxLines = 7, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
            }
        }
        Text("Info ou Retour pour fermer", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
    }
}

private val AccentBrightColor: Color get() = com.razhalpox.iptvtablette.ui.AccentBright

/** Bouton « Passer ». [toMs] null = fin de l'épisode : on lance le suivant, ou on revient à la fiche s'il n'y en a pas. */
private data class Skip(val id: String, val label: String, val done: String, val toMs: Long?)

/** Ce qu'on peut passer à cet instant. [card] : la carte « Épisode suivant » s'occupe de la fin de l'épisode. */
private fun skipAt(sg: com.razhalpox.iptvtablette.data.IntroDb.Segments, pos: Long, dur: Long, card: Boolean): Skip? {
    sg.recap?.let { g -> if (g.endMs != null && pos >= g.startMs && pos < g.endMs - 1500) return Skip("recap", "Passer le résumé", "Résumé passé", g.endMs) }
    sg.intro?.let { g -> if (g.endMs != null && pos >= g.startMs && pos < g.endMs - 1500) return Skip("intro", "Passer le générique", "Générique passé", g.endMs) }
    val c = sg.creditsAt(pos, dur) ?: return null
    return if (c.sceneMs == null && card) null else Skip("fin${c.startMs}", "Passer le générique", "Générique passé", c.sceneMs)
}

/** N'affiche rien s'il reste moins de [min] en largeur (petit téléphone) : plutôt qu'un mot coupé. */
private fun Modifier.ifWider(min: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    if (constraints.maxWidth < min.roundToPx()) layout(constraints.minWidth, constraints.minHeight) {}
    else measurable.measure(constraints).let { layout(it.width, it.height) { it.place(0, 0) } }
}

/** Délai après le dernier appui avant de déplacer la vidéo : le temps d'ajuster à la télécommande ; au doigt, on va plus vite. */
private const val SEEK_WAIT_TV_MS = 2_000L
private const val SEEK_WAIT_MS = 700L

/** Barre de lecture à la télécommande : ce qu'avance un appui, et temps pour la parcourir en entier, touche maintenue. */
private const val BAR_STEP_MS = 60_000L
private const val BAR_SWEEP_MS = 4_000L

/** Saut plus grand que ce qui reste : on s'arrête à cette distance de la fin. */
private const val END_MARGIN_MS = 15_000L

/** Choix du saut : largeur des titres « Secondes » et « Minutes », espace entre les cases, haut du menu depuis le bas de l'écran. */
private val STEP_TITLE = 76.dp
private val STEP_GAP = 6.dp
private val STEP_MENU_TOP = 236.dp

private const val NO_REPLAY_HERE = "Ton fournisseur n'a pas ce passage du replay"

/** Replay : durée gardée en mémoire derrière ce qu'on regarde, pour reculer sans rien redemander au serveur. */
private const val REPLAY_KEEP_MS = 25_000
/** Émission en cours reprise depuis le début : à moins de 3 minutes du direct, le serveur n'a rien à donner ; on passe au direct. */
private const val REPLAY_LIVE_MS = 180_000L

/** Compte à rebours avant l'épisode suivant. */
private const val NEXT_COUNTDOWN_MS = 10_000L

/** Message affiché tant que l'appareil n'a plus de réseau. */
private const val NO_NETWORK = "Pas de connexion internet. La lecture reprendra dès son retour."

private val UP_DOWN = setOf(AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_DPAD_DOWN)

/** Touches laissées aux boutons du panneau d'erreur. */
private val ERROR_PANEL_KEYS = setOf(
    AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_DPAD_RIGHT, AndroidKey.KEYCODE_DPAD_CENTER,
    AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
)

/** Chaînes UHD / 4K / HDR (repérées à leur nom). */
private val UHD_NAME = Regex("""(?i)\b(UHD|4K|2160P?|HDR)\b""")

/**
 * La piste est-elle dans la langue voulue ? [lang] : 1 français, 2 anglais.
 * Reconnaît les noms des deux moteurs (« Français · AAC », « Piste 1 - [French] », « fre », « VFF »…).
 */
private fun trackIsLang(label: String, lang: Int): Boolean {
    val words = label.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
    val fr = setOf("fr", "fra", "fre", "français", "francais", "french", "vf", "vff", "vfi", "vfq", "truefrench")
    val en = setOf("en", "eng", "english", "anglais", "vo")
    return words.any { it in (if (lang == 1) fr else en) }
}
