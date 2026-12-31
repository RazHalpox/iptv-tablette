package com.razhalpox.iptvtablette.player

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.razhalpox.iptvtablette.data.SubtitleStyle
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

/** Ce que le lecteur signale à l'écran. */
class EngineCallbacks {
    var onBuffering: (Boolean) -> Unit = {}
    var onReady: () -> Unit = {}
    var onPlayingChanged: (Boolean) -> Unit = {}
    var onEnded: () -> Unit = {}
    var onError: (String) -> Unit = {}
    /** Vrai si la dernière erreur vient du réseau (serveur injoignable), et non du fichier ou d'un refus. */
    var networkError = false
    /** Vrai si le serveur a répondu, mais sans rien donner de lisible (introuvable, vide). */
    var nothingThere = false
    var onQuality: (String) -> Unit = {}
    var onTracksChanged: () -> Unit = {}
    /** Replay : [Engine.seekInBuffer] a attendu ce passage en vain, il vaut mieux le redemander au serveur. */
    var onTooSlow: (Long) -> Unit = {}
}

/** [channels] : nombre de canaux d'une piste audio (0 si inconnu). */
class TrackItem(val label: String, val selected: Boolean, val isText: Boolean, val ref: Any, val channels: Int = 0)

/** Un moteur de lecture : ExoPlayer (rapide) ou VLC (lit presque tout, désentrelace le 1080i). */
interface Engine {
    val label: String
    val callbacks: EngineCallbacks
    fun createView(context: Context): View
    fun releaseView(view: View)
    /** [lift] : hauteur occupée par les commandes en bas de l'écran (part de la hauteur) ; les sous-titres passent au-dessus. */
    fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float = 0f)
    fun load(url: String, startMs: Long)
    /** Le flux a une image, mais cet appareil ne sait pas la décoder avec ce lecteur : écran noir, avec le son. */
    val pictureUnreadable: Boolean get() = false
    /** Replay : [url] le donne d'un trait, à partir d'une minute. [skipMs] : début de cette minute à passer, si [canSkip]. */
    fun loadReplay(url: String, skipMs: Long) = load(url, 0L)
    /** Replay : vaut-il la peine d'attendre un peu pour passer les [ms] premières millisecondes de la minute demandée ? */
    fun canSkip(ms: Long): Boolean = false
    /** Replay : va à [ms] (dans ce qui a été demandé) si ce passage est en mémoire, ou va y être ; sinon ne fait rien et renvoie faux. */
    fun seekInBuffer(ms: Long): Boolean = false
    fun play()
    fun pause()
    fun stopStream()
    fun restart()
    fun seekTo(ms: Long)
    val positionMs: Long
    val durationMs: Long
    val isPlaying: Boolean
    /** Mis en pause par l'utilisateur (et non en attente de données). */
    val paused: Boolean
    /** Qualité de l'image : « 4K », « FHD », « HD » ou « SD » (vide si inconnue). */
    val quality: String
    fun audioTracks(): List<TrackItem>
    fun textTracks(): List<TrackItem>
    fun select(t: TrackItem)
    fun disableText()
    fun isTextDisabled(): Boolean
    /** Décalage du son en millisecondes (positif : le son arrive plus tard que l'image). */
    fun setAudioDelay(ms: Int)
    /** Volume de cette lecture seule (0 = muet, 1 = normal). */
    fun setVolume(v: Float)
    fun techInfo(): String
    /** Images affichées et perdues depuis le début (0, 0 si inconnu). */
    fun frameStats(): Pair<Long, Long>
    /** Codec vidéo en cours (texte, vide si inconnu). */
    fun videoCodec(): String
    /** Images par seconde de la vidéo (0 si inconnu), pour l'AFR. */
    fun videoFrameRate(): Float
    fun release()
}

/**
 * Qualité d'une image de cette taille. La largeur compte autant que la hauteur : un film au format cinéma est moins haut, car
 * ses bandes noires ne font pas partie de l'image (3840×1740 en 4K, 1920×800 en Full HD).
 */
private fun qualityLabel(width: Int, height: Int): String {
    val lines = maxOf(height, width * 9 / 16) // hauteur de la même image en 16/9
    return when {
        lines >= 2000 -> "4K"
        lines >= 1000 -> "FHD"
        lines >= 700 -> "HD"
        lines > 0 -> "SD"
        else -> ""
    }
}

// ======================================================================
// ExoPlayer
// ======================================================================

class ExoEngine(context: Context, private val userAgent: String, private val options: PlayerOptions) : Engine {
    override val label = "ExoPlayer"
    override val callbacks = EngineCallbacks()
    private var sink: DelayedAudioSink? = null
    private val player = PlayerFactory.build(context, userAgent, options) { sink = it }
    private var released = false
    override val paused: Boolean get() = !released && (if (skipTo >= 0) skipPaused else !player.playWhenReady)
    private var decoderName = ""
    private var dropped = 0L

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = callbacks.onPlayingChanged(isPlaying)
            override fun onPlaybackStateChanged(state: Int) {
                if (skipTo >= 0) { // début de minute en train d'être passé : pas encore prêt
                    if (state != Player.STATE_ENDED) return
                    skipTo = -1L
                }
                callbacks.onBuffering(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) callbacks.onReady()
                if (state == Player.STATE_ENDED) callbacks.onEnded()
            }
            override fun onPlayerError(error: PlaybackException) {
                skipTo = -1L
                val cut = error.cause is ReplayCutException
                callbacks.networkError = cut || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                callbacks.nothingThere = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || PlayerFactory.httpStatus(error) in listOf(404, 410)
                callbacks.onError(if (cut) "La connexion avec le serveur a été coupée." else PlayerFactory.friendlyError(error))
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) = callbacks.onQuality(qualityLabel(videoSize.width, videoSize.height))
            override fun onTracksChanged(tracks: Tracks) = callbacks.onTracksChanged()
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                this@ExoEngine.decoderName = decoderName
            }

            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                dropped += droppedFrames
            }
        })
    }

    override fun createView(context: Context): View = PlayerView(context).apply {
        useController = false
        player = this@ExoEngine.player
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        keepScreenOn = true
    }

    override fun releaseView(view: View) {
        (view as? PlayerView)?.player = null
    }

    override fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float) {
        val pv = view as? PlayerView ?: return
        pv.resizeMode = when (resizeIdx) {
            1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        applySubtitleStyle(pv, style, lift)
    }

    private fun newMedia() {
        lastPtsUs = -1L; deltaSumUs = 0L; deltaCount = 0
        dropped = 0
        replay = null
        skipTo = -1L
    }

    override fun load(url: String, startMs: Long) {
        if (released) return
        newMedia()
        player.setMediaItem(MediaItem.fromUri(url), startMs)
        player.prepare()
        player.play()
    }

    // ---- Replay : déplacements dans ce qui est en mémoire (voir ReplaySource.kt) ----
    override val pictureUnreadable: Boolean
        get() = player.currentTracks.let { it.containsType(C.TRACK_TYPE_VIDEO) && !it.isTypeSupported(C.TRACK_TYPE_VIDEO, /* allowExceedsCapabilities = */ true) }

    private var replay: ReplayStream? = null
    private fun loadedMs(): Long = maxOf(player.bufferedPosition, replay?.loadedMs ?: 0L)
    /** Point le plus loin atteint : au-delà de [PlayerOptions.keepBehindMs] derrière lui, c'est effacé. */
    private var farthest = 0L
    /** Passage pas encore reçu, attendu pour y aller (-1 : aucun). */
    private var skipTo = -1L
    private var skipLoading = false // attendu dès le chargement : ce qui est avant n'a pas été vu
    private var skipPaused = false // demandé pendant ce temps : pause ou lecture
    private var skipStart = 0L     // première image reçue (heure), et ce qui était alors en mémoire
    private var skipLoaded = 0L
    /** Secondes de vidéo reçues par seconde, mesurées pendant la dernière attente. */
    private var serverSpeed = 0f
    private var speedAt = 0L
    /** Temps nécessaire pour recevoir [ms] de vidéo, 0 si la vitesse du serveur n'est pas connue (mesure de plus d'une minute oubliée). */
    private fun timeToGet(ms: Long): Long =
        if (serverSpeed == 0f || android.os.SystemClock.uptimeMillis() - speedAt > 60_000) 0L else (ms / serverSpeed).toLong()
    // Même si l'on n'arrive qu'à une partie du chemin, on est plus près du but qu'au début de la minute
    override fun canSkip(ms: Long): Boolean = timeToGet(ms) <= 4 * SKIP_WAIT_MS
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    override fun loadReplay(url: String, skipMs: Long) {
        if (released) return
        newMedia()
        farthest = 0L
        val stream = ReplayStream(url, PlayerFactory.http(userAgent), IptvExtractors())
        replay = stream
        player.setMediaSource(stream.source)
        player.prepare()
        // Le serveur ne part que d'une minute entière : l'image reste figée le temps de recevoir le début, puis on y va
        skipLoading = skipMs > 0
        if (skipLoading) waitFor(skipMs, paused = false) else player.play()
    }

    private fun waitFor(ms: Long, paused: Boolean) {
        skipTo = ms
        skipPaused = paused
        skipStart = 0L
        player.pause()
        main.removeCallbacks(skipStep)
        main.post(skipStep)
    }

    private val skipStep: Runnable = object : Runnable {
        override fun run() {
            val to = skipTo
            if (released || to < 0) return
            val loaded = loadedMs()
            if (player.playbackState == Player.STATE_READY) {
                val now = android.os.SystemClock.uptimeMillis()
                if (skipStart == 0L) { skipStart = now; skipLoaded = loaded }
                val spent = now - skipStart
                val missing = to + 300 - loaded
                if (spent > 300) {
                    serverSpeed = ((loaded - skipLoaded).toFloat() / spent).coerceAtLeast(0.1f)
                    speedAt = now
                }
                // Presque arrivé : on attend encore un peu
                val late = replay?.complete == true || spent > SKIP_WAIT_MS && (skipLoading || missing > serverSpeed * 2_000 || spent > 2 * SKIP_WAIT_MS)
                if (missing <= 0 || late) {
                    skipTo = -1L
                    if (missing <= 0) player.seekTo(to)
                    else if (skipLoading) player.seekTo((loaded - 1_500).coerceAtLeast(player.currentPosition))
                    if (!skipPaused) player.play()
                    if (missing > 0 && !skipLoading) callbacks.onTooSlow(to)
                    return
                }
                // Mémoire bien remplie : on avance dedans, pour qu'elle continue de se remplir
                if (loaded - player.currentPosition > 20_000) {
                    player.seekTo(loaded - 1_000)
                    farthest = maxOf(farthest, loaded - 1_000)
                }
            }
            main.postDelayed(this, 100)
        }
    }

    override fun seekInBuffer(ms: Long): Boolean {
        if (released || replay == null) return false
        if (player.playbackState != Player.STATE_READY && player.playbackState != Player.STATE_BUFFERING) return false
        farthest = maxOf(farthest, player.currentPosition)
        if (ms < (farthest - options.keepBehindMs + 1_000).coerceAtLeast(0)) return false
        val missing = ms + 300 - loadedMs()
        val waiting = skipTo >= 0
        if (missing <= 0 && !waiting) {
            player.seekTo(ms)
            return true
        }
        // Pas encore reçu : l'attendre est plus rapide que de redemander la minute où il se trouve ?
        if (missing > ms % 60_000 + 10_000 || missing > 0 && replay?.complete == true) return false
        if (!waiting && timeToGet(missing) > SKIP_WAIT_MS) return false
        if (!waiting) skipLoading = false
        waitFor(ms, if (waiting) skipPaused else !player.playWhenReady)
        callbacks.onBuffering(true)
        return true
    }

    override fun play() { if (skipTo >= 0) skipPaused = false else if (!released) player.play() }
    override fun pause() { if (skipTo >= 0) skipPaused = true else if (!released) player.pause() }
    override fun stopStream() { skipTo = -1L; if (!released) player.stop() }

    override fun restart() {
        if (released) return
        player.seekToDefaultPosition()
        player.prepare()
        player.play()
    }

    override fun seekTo(ms: Long) { if (!released) player.seekTo(ms) }

    override val positionMs: Long get() = if (released) 0 else if (skipTo >= 0) skipTo else player.currentPosition
    override val durationMs: Long
        get() = if (released) 0 else player.duration.let { if (it == C.TIME_UNSET || it < 0) 0L else it }
    override val isPlaying: Boolean get() = !released && player.isPlaying
    override val quality: String get() = if (released) "" else player.videoSize.let { qualityLabel(it.width, it.height) }

    override fun audioTracks() = if (released) emptyList() else
        TrackHelper.options(player, C.TRACK_TYPE_AUDIO).map { TrackItem(it.label, it.selected, false, it, it.channels) }

    override fun textTracks() = if (released) emptyList() else
        TrackHelper.options(player, C.TRACK_TYPE_TEXT).map { TrackItem(it.label, it.selected, true, it) }

    override fun select(t: TrackItem) {
        if (released) return
        TrackHelper.select(player, if (t.isText) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO, t.ref as TrackOption)
    }

    override fun disableText() { if (!released) TrackHelper.disable(player, C.TRACK_TYPE_TEXT) }
    override fun isTextDisabled() = !released && TrackHelper.isDisabled(player, C.TRACK_TYPE_TEXT)

    override fun setAudioDelay(ms: Int) { sink?.delayUs = ms * 1000L }
    override fun setVolume(v: Float) { if (!released) player.volume = v }

    override fun techInfo(): String = buildString {
        appendLine("Lecteur : ExoPlayer")
        val v = player.videoFormat
        if (v != null) {
            append("Vidéo : ${v.width}×${v.height}")
            if (v.frameRate > 0) append(" · ${"%.0f".format(v.frameRate)} i/s")
            append(" · ${v.sampleMimeType?.substringAfter('/') ?: "?"}")
            if (v.bitrate > 0) append(" · ${v.bitrate / 1000} kb/s")
            appendLine()
        }
        if (decoderName.isNotEmpty()) appendLine("Décodeur : $decoderName")
        val a = player.audioFormat
        if (a != null) appendLine("Audio : ${a.sampleMimeType?.substringAfter('/') ?: "?"} · ${a.channelCount} canaux · ${a.sampleRate} Hz")
        append("Images perdues : $dropped")
    }

    override fun frameStats(): Pair<Long, Long> = 0L to dropped

    override fun videoCodec(): String = if (released) "" else player.videoFormat?.sampleMimeType ?: ""
    // Cadence mesurée sur les images réellement décodées (les flux TS en direct l'annoncent rarement)
    @Volatile private var lastPtsUs = -1L
    @Volatile private var deltaSumUs = 0L
    @Volatile private var deltaCount = 0
    private val deltas = LongArray(240)
    private val frameListener = androidx.media3.exoplayer.video.VideoFrameMetadataListener { pts, _, _, _ ->
        val last = lastPtsUs
        lastPtsUs = pts
        if (last >= 0 && deltaCount < deltas.size) {
            val d = pts - last
            if (d in 4_000..100_000) { deltas[deltaCount] = d; deltaSumUs += d; deltaCount++ }
        }
    }
    init { player.setVideoFrameMetadataListener(frameListener) }

    override fun videoFrameRate(): Float {
        if (released) return 0f
        player.videoFormat?.frameRate?.takeIf { it > 0f }?.let { return it }
        // Médiane des écarts entre images (une image sautée de temps en temps ne fausse pas le résultat),
        // puis cadence standard la plus proche (23,976 / 24 / 25 / 29,97 / 30 / 50 / 59,94 / 60)
        val n = deltaCount
        if (n < 40) return 0f
        val median = deltas.copyOf(n).sorted()[n / 2]
        val raw = 1_000_000f / median
        val std = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f)
        val best = std.minByOrNull { kotlin.math.abs(it - raw) } ?: return raw
        return if (kotlin.math.abs(best - raw) / best < 0.04f) best else raw
    }

    override fun release() {
        if (released) return
        released = true
        main.removeCallbacks(skipStep)
        player.release()
    }

    private companion object {
        /** Attente la plus longue, image figée, pour arriver au passage voulu d'un replay. */
        const val SKIP_WAIT_MS = 3_000L
    }
}

// ======================================================================
// VLC
// ======================================================================

class VlcEngine(
    context: Context,
    userAgent: String,
    style: SubtitleStyle,
    bufferSize: Int,
    private val hardware: Boolean,
    private val deinterlace: Int,
    private val passthrough: Boolean,
    private var audioDelayMs: Int,
) : Engine {
    /** Le désentrelacement exige que l'image passe par VLC (le filtre de netteté n'existe pas dans VLC Android). */
    private val needsFilters = deinterlace > 0
    private val cachingMs = when (bufferSize) { 0 -> 1000; 2 -> 5000; else -> 2000 }
    override val label = "VLC"
    override val callbacks = EngineCallbacks()
    private val libVlc: LibVLC
    private val mp: MediaPlayer
    private var released = false
    override var paused = false
        private set
    private var readyFired = false
    private var attached = false

    init {
        val base = arrayListOf(
            "--network-caching=$cachingMs",
            "--http-reconnect",
            "--http-user-agent=$userAgent",
        )
        if (deinterlace > 0) {
            base.add("--deinterlace=1")
            base.add("--deinterlace-mode=" + if (deinterlace == 2) "yadif2x" else "yadif")
        } else {
            base.add("--deinterlace=0")
        }

        val subs = arrayListOf(
            "--freetype-rel-fontsize=" + listOf(18, 16, 13, 11, 8).getOrElse(style.size) { 16 },
            "--freetype-color=" + when (style.color) { 1 -> 0xFFE14D; 2 -> 0x6FE7FF; else -> 0xFFFFFF },
            "--freetype-background-opacity=" + when (style.background) { 1 -> 140; 2 -> 255; else -> 0 },
            "--freetype-background-color=0",
            "--freetype-outline-thickness=" + if (style.edge == 0) 4 else 0,
            "--freetype-shadow-opacity=" + if (style.edge == 1) 160 else 0,
        )
        if (style.bold) subs.add("--freetype-bold")
        // Une seule option refusée empêche VLC de démarrer : on retente avec de moins en moins d'options
        libVlc = try {
            LibVLC(context.applicationContext, ArrayList(base + subs))
        } catch (e: Throwable) {
            try {
                LibVLC(context.applicationContext, base)
            } catch (e2: Throwable) {
                LibVLC(context.applicationContext, arrayListOf("--network-caching=$cachingMs"))
            }
        }
        mp = MediaPlayer(libVlc)
        // Dolby et DTS vers l'ampli : seulement si la prise HDMI annonce qu'elle les accepte
        if (passthrough) mp.setAudioDigitalOutputEnabled(true)
        mp.setEventListener { ev ->
            if (released) return@setEventListener
            when (ev.type) {
                MediaPlayer.Event.Buffering -> callbacks.onBuffering(ev.buffering < 100f)
                MediaPlayer.Event.Playing -> callbacks.onPlayingChanged(true)
                MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> callbacks.onPlayingChanged(false)
                MediaPlayer.Event.Vout -> if (ev.voutCount > 0) fireReady()
                MediaPlayer.Event.TimeChanged -> if (ev.timeChanged > 0) fireReady()
                MediaPlayer.Event.EndReached -> callbacks.onEnded()
                MediaPlayer.Event.EncounteredError -> callbacks.onError("VLC n'a pas pu lire ce flux.")
                MediaPlayer.Event.ESAdded -> callbacks.onTracksChanged()
            }
        }
    }

    private fun fireReady() {
        if (readyFired) return
        readyFired = true
        // VLC n'accepte le décalage qu'une fois le son lancé, et l'oublie à chaque nouvelle vidéo
        if (audioDelayMs != 0) mp.setAudioDelay(audioDelayMs * 1000L)
        callbacks.onBuffering(false)
        callbacks.onReady()
        callbacks.onQuality(quality)
    }

    /** La piste vidéo, avec sa taille réelle (VLC ne la donne pas toujours via currentVideoTrack). */
    private fun videoTrack(requireSize: Boolean = true): IMedia.VideoTrack? {
        if (released) return null
        try {
            val cur = mp.currentVideoTrack
            if (cur != null && (cur.width > 0 || !requireSize)) return cur
        } catch (e: Exception) {
            // on essaie l'autre méthode
        }
        val m = try { mp.media } catch (e: Exception) { null } ?: return null
        try {
            for (i in 0 until m.trackCount) {
                val t = m.getTrack(i)
                if (t is IMedia.VideoTrack && (t.width > 0 || !requireSize)) return t
            }
        } catch (e: Exception) {
            // pistes pas encore connues
        } finally {
            m.release()
        }
        return null
    }

    override fun createView(context: Context): View {
        val layout = VLCVideoLayout(context)
        layout.keepScreenOn = true
        if (!released) {
            mp.attachViews(layout, null, true, false)
            attached = true
        }
        return layout
    }

    override fun releaseView(view: View) {
        if (attached && !released) {
            mp.detachViews()
            attached = false
        }
    }

    override fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float) {
        if (released) return
        mp.setVideoScale(
            when (resizeIdx) {
                1 -> MediaPlayer.ScaleType.SURFACE_FILL
                2 -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
                else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            }
        )
    }

    override fun load(url: String, startMs: Long) {
        if (released) return
        paused = false
        readyFired = false
        val m = Media(libVlc, Uri.parse(url))
        m.setHWDecoderEnabled(hardware, false)
        if (needsFilters) {
            // décodage toujours par la puce, mais l'image repasse par VLC pour être filtrée
            m.addOption(":no-mediacodec-dr")
            m.addOption(":no-omxil-dr")
        }
        m.addOption(":network-caching=$cachingMs")
        if (startMs > 0) m.addOption(":start-time=${startMs / 1000.0}")
        goal = -1L
        mp.setMedia(m)
        m.release()
        mp.play()
    }

    override fun play() { paused = false; if (!released) mp.play() }
    override fun pause() { paused = true; if (!released) mp.pause() }
    override fun stopStream() { if (!released) mp.stop() }

    override fun restart() {
        if (released) return
        readyFired = false
        mp.stop()
        mp.play()
    }

    // Dernier saut : position demandée (-1 : aucun), vers l'avant ou non, heure
    private var goal = -1L
    private var goalAhead = false
    private var goalAt = 0L

    override fun seekTo(ms: Long) {
        if (released) return
        goalAhead = ms >= positionMs
        goal = ms
        goalAt = android.os.SystemClock.uptimeMillis()
        mp.setTime(ms)
    }

    /**
     * Juste après un saut, VLC annonce parfois encore l'ancienne position : un saut fait à cet instant partait de là, et le
     * précédent était perdu. On donne donc la position demandée tant qu'il n'y est pas.
     */
    override val positionMs: Long
        get() {
            if (released) return 0
            val t = mp.time.coerceAtLeast(0)
            val age = android.os.SystemClock.uptimeMillis() - goalAt
            if (goal < 0 || age > SEEK_LAG_MS) return t
            return if (if (goalAhead) t < goal - 1_500 else t > goal + age + 1_500) goal else t
        }
    override val durationMs: Long get() = if (released) 0 else mp.length.coerceAtLeast(0)
    override val isPlaying: Boolean get() = !released && mp.isPlaying
    override val quality: String get() = videoTrack()?.let { qualityLabel(it.width, it.height) }.orEmpty()

    override fun audioTracks(): List<TrackItem> {
        if (released) return emptyList()
        val cur = mp.audioTrack
        return (mp.audioTracks ?: emptyArray()).filter { it.id >= 0 }
            .map { TrackItem(it.name ?: "Piste ${it.id}", it.id == cur, false, it.id) }
    }

    override fun textTracks(): List<TrackItem> {
        if (released) return emptyList()
        val cur = mp.spuTrack
        return (mp.spuTracks ?: emptyArray()).filter { it.id >= 0 }
            .map { TrackItem(it.name ?: "Sous-titres ${it.id}", it.id == cur, true, it.id) }
    }

    override fun select(t: TrackItem) {
        if (released) return
        val id = t.ref as Int
        if (t.isText) mp.setSpuTrack(id) else mp.setAudioTrack(id)
        callbacks.onTracksChanged()
    }

    override fun disableText() {
        if (released) return
        mp.setSpuTrack(-1)
        callbacks.onTracksChanged()
    }

    override fun isTextDisabled() = !released && mp.spuTrack < 0

    override fun setAudioDelay(ms: Int) {
        audioDelayMs = ms
        if (!released && readyFired) mp.setAudioDelay(ms * 1000L)
    }

    override fun setVolume(v: Float) { if (!released) mp.setVolume((v * 100).toInt()) }

    /** L'AFR n'est pas utilisé avec VLC (changer la fréquence de l'écran pendant sa lecture n'est pas sûr). */
    override fun videoFrameRate(): Float = 0f

    override fun techInfo(): String = buildString {
        append("Lecteur : VLC")
        val filters = listOfNotNull(
            when (deinterlace) { 1 -> "désentrelacement standard"; 2 -> "désentrelacement fluide 50 i/s"; else -> null },
        )
        appendLine(if (filters.isEmpty()) " (mode performance)" else " (${filters.joinToString(", ")})")
        try {
            val t = videoTrack(requireSize = false)
            if (t != null) {
                append("Vidéo : ")
                if (t.width > 0) append("${t.width}×${t.height} · ")
                append(t.codec ?: "?")
                if (t.frameRateDen > 0 && t.frameRateNum > 0) append(" · ${t.frameRateNum / t.frameRateDen} i/s")
                appendLine()
            }
        } catch (e: Exception) {
            // rien
        }
        val m = try { mp.media } catch (e: Exception) { null }
        if (m != null) {
            try {
                val st = m.stats
                if (st != null) {
                    val kbps = (st.inputBitrate * 8000f).toInt()
                    appendLine("Débit reçu : ${if (kbps > 0) "$kbps kb/s" else "…"}")
                    append("Images affichées : ${st.displayedPictures} · perdues : ${st.lostPictures}")
                    if (st.demuxCorrupted > 0 || st.demuxDiscontinuity > 0) {
                        appendLine()
                        append("Paquets abîmés : ${st.demuxCorrupted} · coupures : ${st.demuxDiscontinuity}")
                    }
                }
            } catch (e: Exception) {
                // statistiques indisponibles
            } finally {
                m.release()
            }
        }
    }.trimEnd()

    override fun frameStats(): Pair<Long, Long> {
        if (released) return 0L to 0L
        val m = try { mp.media } catch (e: Exception) { null } ?: return 0L to 0L
        return try {
            val st = m.stats
            if (st == null) 0L to 0L else st.displayedPictures.toLong() to st.lostPictures.toLong()
        } catch (e: Exception) {
            0L to 0L
        } finally {
            m.release()
        }
    }

    override fun videoCodec(): String = try {
        videoTrack(requireSize = false)?.codec ?: ""
    } catch (e: Exception) {
        ""
    }

    override fun release() {
        if (released) return
        released = true
        try {
            mp.setEventListener(null)
            mp.stop()
            if (attached) mp.detachViews()
            mp.release()
            libVlc.release()
        } catch (e: Exception) {
            // déjà libéré
        }
    }

    private companion object {
        /** Au-delà, la position annoncée par VLC est forcément la bonne. */
        const val SEEK_LAG_MS = 3_000L
    }
}
