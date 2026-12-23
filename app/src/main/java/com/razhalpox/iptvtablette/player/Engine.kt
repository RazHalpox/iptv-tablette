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
    var onVideoHeight: (Int) -> Unit = {}
    var onTracksChanged: () -> Unit = {}
}

class TrackItem(val label: String, val selected: Boolean, val isText: Boolean, val ref: Any)

/** Un moteur de lecture : ExoPlayer (rapide) ou VLC (lit presque tout, désentrelace le 1080i). */
interface Engine {
    val label: String
    val callbacks: EngineCallbacks
    fun createView(context: Context): View
    fun releaseView(view: View)
    /** [lift] : hauteur occupée par les commandes en bas de l'écran (part de la hauteur) ; les sous-titres passent au-dessus. */
    fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float = 0f)
    fun load(url: String, startMs: Long)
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
    /** Hauteur de l'image en pixels (0 si inconnue). */
    val videoHeight: Int
    fun audioTracks(): List<TrackItem>
    fun textTracks(): List<TrackItem>
    fun select(t: TrackItem)
    fun disableText()
    fun isTextDisabled(): Boolean
    fun techInfo(): String
    /** Images affichées et perdues depuis le début (0, 0 si inconnu). */
    fun frameStats(): Pair<Long, Long>
    /** Codec vidéo en cours (texte, vide si inconnu). */
    fun videoCodec(): String
    /** Images par seconde de la vidéo (0 si inconnu), pour l'AFR. */
    fun videoFrameRate(): Float
    fun release()
}

// ======================================================================
// ExoPlayer
// ======================================================================

class ExoEngine(context: Context, userAgent: String, bufferSize: Int) : Engine {
    override val label = "ExoPlayer"
    override val callbacks = EngineCallbacks()
    private val player = PlayerFactory.build(context, userAgent, bufferSize)
    private var released = false
    override val paused: Boolean get() = !released && !player.playWhenReady
    private var decoderName = ""
    private var dropped = 0L

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = callbacks.onPlayingChanged(isPlaying)
            override fun onPlaybackStateChanged(state: Int) {
                callbacks.onBuffering(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) callbacks.onReady()
                if (state == Player.STATE_ENDED) callbacks.onEnded()
            }
            override fun onPlayerError(error: PlaybackException) {
                callbacks.networkError = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                callbacks.onError(PlayerFactory.friendlyError(error))
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) = callbacks.onVideoHeight(videoSize.height)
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

    override fun load(url: String, startMs: Long) {
        lastPtsUs = -1L; deltaSumUs = 0L; deltaCount = 0
        if (released) return
        dropped = 0
        player.setMediaItem(MediaItem.fromUri(url), startMs)
        player.prepare()
        player.play()
    }

    override fun play() { if (!released) player.play() }
    override fun pause() { if (!released) player.pause() }
    override fun stopStream() { if (!released) player.stop() }

    override fun restart() {
        if (released) return
        player.seekToDefaultPosition()
        player.prepare()
        player.play()
    }

    override fun seekTo(ms: Long) { if (!released) player.seekTo(ms) }

    override val positionMs: Long get() = if (released) 0 else player.currentPosition
    override val durationMs: Long
        get() = if (released) 0 else player.duration.let { if (it == C.TIME_UNSET || it < 0) 0L else it }
    override val isPlaying: Boolean get() = !released && player.isPlaying
    override val videoHeight: Int get() = if (released) 0 else player.videoSize.height

    override fun audioTracks() = if (released) emptyList() else
        TrackHelper.options(player, C.TRACK_TYPE_AUDIO).map { TrackItem(it.label, it.selected, false, it) }

    override fun textTracks() = if (released) emptyList() else
        TrackHelper.options(player, C.TRACK_TYPE_TEXT).map { TrackItem(it.label, it.selected, true, it) }

    override fun select(t: TrackItem) {
        if (released) return
        TrackHelper.select(player, if (t.isText) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO, t.ref as TrackOption)
    }

    override fun disableText() { if (!released) TrackHelper.disable(player, C.TRACK_TYPE_TEXT) }
    override fun isTextDisabled() = !released && TrackHelper.isDisabled(player, C.TRACK_TYPE_TEXT)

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
        player.release()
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
    private val sharpen: Int,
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

    // Après un saut, VLC annonce la position demandée, parfois encore l'ancienne, puis 0, et enfin la vraie. Un appui sur
    // ▶ à cet instant comptait à partir de 0 : on se retrouvait au début du film.
    private var seekTarget = -1L // position demandée, tant que VLC n'a pas vraiment repris ; -1 = aucun saut en cours
    private var seekAt = 0L
    private var lastTime = 0L // dernière position sûre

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
        callbacks.onBuffering(false)
        callbacks.onReady()
        callbacks.onVideoHeight(videoHeight)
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
        seekTarget = -1L
        lastTime = startMs.coerceAtLeast(0)
        val m = Media(libVlc, Uri.parse(url))
        m.setHWDecoderEnabled(hardware, false)
        if (needsFilters) {
            // décodage toujours par la puce, mais l'image repasse par VLC pour être filtrée
            m.addOption(":no-mediacodec-dr")
            m.addOption(":no-omxil-dr")
        }
        m.addOption(":network-caching=$cachingMs")
        if (startMs > 0) m.addOption(":start-time=${startMs / 1000.0}")
        mp.setMedia(m)
        m.release()
        mp.play()
    }

    override fun play() {
        if (paused) seekAt = android.os.SystemClock.elapsedRealtime() // un saut fait en pause ne commence que maintenant
        paused = false
        if (!released) mp.play()
    }
    override fun pause() { paused = true; if (!released) mp.pause() }
    override fun stopStream() { if (!released) mp.stop() }

    override fun restart() {
        if (released) return
        readyFired = false
        seekTarget = -1L
        lastTime = 0L
        mp.stop()
        mp.play()
    }

    override fun seekTo(ms: Long) {
        if (released) return
        seekTarget = ms
        seekAt = android.os.SystemClock.elapsedRealtime()
        lastTime = ms
        val avant = mp.time
        mp.setTime(ms)
        if (com.razhalpox.iptvtablette.BuildConfig.INTRO_TEST.isNotEmpty()) { // MESURE
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            val t0 = android.os.SystemClock.elapsedRealtime()
            val sb = StringBuilder("saut de $avant vers $ms, pause=$paused :")
            var dernier = -99L
            h.post(object : Runnable {
                override fun run() {
                    if (released) return
                    val age = android.os.SystemClock.elapsedRealtime() - t0
                    val t = mp.time
                    if (t != dernier) { sb.append(" [").append(age).append("ms ").append(t).append("]"); dernier = t }
                    if (age < 3000) h.postDelayed(this, 25) else android.util.Log.i("VLCPOS", sb.toString())
                }
            })
        } // MESURE
    }

    override val positionMs: Long
        get() {
            if (released) return 0
            val t = mp.time
            if (seekTarget >= 0) {
                // VLC a repris quand il annonce une position proche de celle demandée, autre que la demande elle-même.
                // (de moins en moins proche avec le temps : il peut s'arrêter sur l'image clé la plus proche)
                val age = android.os.SystemClock.elapsedRealtime() - seekAt
                val resumed = t > 0 && t != seekTarget && age > 700 && kotlin.math.abs(t - seekTarget) < 4_000 + age
                if (paused || (!resumed && age < 20_000)) return seekTarget
                seekTarget = -1L
            }
            if (t > 0) lastTime = t // 0 = « pas encore connue » : on garde la précédente
            return lastTime
        }
    override val durationMs: Long get() = if (released) 0 else mp.length.coerceAtLeast(0)
    override val isPlaying: Boolean get() = !released && mp.isPlaying
    override val videoHeight: Int get() = videoTrack()?.height ?: 0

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
}
