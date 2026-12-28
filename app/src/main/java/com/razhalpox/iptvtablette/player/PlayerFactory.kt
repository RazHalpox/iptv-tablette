package com.razhalpox.iptvtablette.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import android.graphics.Typeface
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.razhalpox.iptvtablette.data.SubtitleStyle
import java.util.Locale

/** Réglages du lecteur au moment où il est créé. [buffer] : 0 petit, 1 moyen, 2 grand. */
class PlayerOptions(
    val buffer: Int = 1,
    /** Son décodé par l'appli (FFmpeg) plutôt que par l'appareil. */
    val softAudio: Boolean = false,
    /** Image décodée par le processeur plutôt que par la puce vidéo. */
    val softVideo: Boolean = false,
    /** Dolby et DTS envoyés tels quels à l'ampli, s'il les accepte. */
    val passthrough: Boolean = true,
    val audioDelayMs: Int = 0,
    /** Demander à Android de couper le son des autres applis (pas dans le multi-écrans, qui le fait une fois pour toutes). */
    val audioFocus: Boolean = true,
    /** Ce qui vient d'être lu reste en mémoire pendant ce temps (replays : reculer sans rien redemander au serveur). */
    val keepBehindMs: Int = 0,
)

/**
 * Sortie son avec un décalage réglable : le lecteur cale l'image sur l'heure annoncée par le son, il suffit donc
 * d'annoncer une heure décalée. Elle permet aussi de refuser le son brut (Dolby, DTS), qui est alors décodé ici.
 */
class DelayedAudioSink(sink: AudioSink, private val passthrough: Boolean, delayMs: Int) : ForwardingAudioSink(sink) {
    @Volatile var delayUs: Long = delayMs * 1000L

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val t = super.getCurrentPositionUs(sourceEnded)
        return if (t == AudioSink.CURRENT_POSITION_NOT_SET) t else t + delayUs
    }

    private fun refused(format: Format) = !passthrough && format.sampleMimeType != MimeTypes.AUDIO_RAW

    override fun supportsFormat(format: Format): Boolean = !refused(format) && super.supportsFormat(format)

    override fun getFormatSupport(format: Format): Int =
        if (refused(format)) AudioSink.SINK_FORMAT_UNSUPPORTED else super.getFormatSupport(format)
}

object PlayerFactory {

    fun http(userAgent: String): DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)

    /** Réglages qui aident beaucoup de flux IPTV en MPEG-TS. */
    fun extractors(): DefaultExtractorsFactory = DefaultExtractorsFactory()
        .setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
        )
        .setConstantBitrateSeekingEnabled(true)

    /** [onSink] reçoit la sortie son, pour changer le décalage pendant la lecture. */
    fun build(context: Context, userAgent: String, options: PlayerOptions = PlayerOptions(), onSink: (DelayedAudioSink) -> Unit = {}): ExoPlayer {
        val bufferSize = options.buffer
        val dataSource = DefaultDataSource.Factory(context, http(userAgent))

        // Décodeur logiciel FFmpeg utilisé quand la tablette ne sait pas lire un son (AC3, E-AC3, DTS…)
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
                super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
                    ?.let { DelayedAudioSink(it, options.passthrough, options.audioDelayMs).also(onSink) }
        }
            .setExtensionRendererMode(
                if (options.softAudio) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            )
            .setEnableDecoderFallback(true)
        if (options.softVideo) {
            // Les décodeurs logiciels d'abord ; ceux de l'appareil restent en secours
            renderers.setMediaCodecSelector { mime, secure, tunneling ->
                val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
                if (mime.startsWith("video/")) all.sortedByDescending { it.softwareOnly } else all
            }
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                when (bufferSize) { 0 -> 10_000; 2 -> 40_000; else -> 20_000 },
                when (bufferSize) { 0 -> 30_000; 2 -> 120_000; else -> 60_000 },
                when (bufferSize) { 0 -> 1_000; 2 -> 3_000; else -> 1_500 },
                when (bufferSize) { 0 -> 2_000; 2 -> 6_000; else -> 3_000 },
            )
            .setBackBuffer(options.keepBehindMs, /* retainBackBufferFromKeyframe = */ options.keepBehindMs > 0)
            .build()

        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource, extractors()))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                options.audioFocus,
            )
            .build()
            .apply {
                playWhenReady = true
                // Quand un flux propose plusieurs qualités (HLS adaptatif), on prend toujours la meilleure
                // dès le départ, au lieu de commencer bas et de monter selon le débit estimé
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setForceHighestSupportedBitrate(true)
                    .build()
            }
    }

    /** Code de refus du serveur (404, 403…), 0 si l'erreur vient d'ailleurs. */
    fun httpStatus(e: PlaybackException): Int = generateSequence<Throwable>(e) { it.cause }.take(6)
        .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode ?: 0

    fun friendlyError(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            when (val code = httpStatus(e)) {
                404, 410 -> "Introuvable sur le serveur ($code) : ton fournisseur l'a sans doute retiré ou déplacé."
                401, 403 -> "Le serveur refuse la lecture ($code) : abonnement expiré, ou trop de connexions en même temps."
                in 500..599 -> "Le serveur du fournisseur a un problème ($code). Réessaie plus tard."
                else -> "Le serveur refuse la lecture" + if (code > 0) " ($code)." else "."
            }
        }
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Connexion au serveur impossible. Vérifie ta connexion internet."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "Format non reconnu par ce lecteur. Essaie avec l'autre."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            "Cet appareil ne sait pas décoder cette vidéo avec ce lecteur. Essaie avec l'autre."
        else -> "Lecture impossible (${e.errorCodeName})"
    }
}

/** Applique le style choisi (fond, taille, couleur…) aux sous-titres, en ignorant celui imposé par le fichier. */
fun applySubtitleStyle(view: PlayerView, s: SubtitleStyle, lift: Float = 0f) {
    val sv = view.subtitleView ?: return
    val fg = when (s.color) {
        1 -> 0xFFFFE14D.toInt()
        2 -> 0xFF6FE7FF.toInt()
        else -> android.graphics.Color.WHITE
    }
    val bg = when (s.background) {
        1 -> 0x8C000000.toInt()
        2 -> android.graphics.Color.BLACK
        else -> android.graphics.Color.TRANSPARENT
    }
    val edge = when (s.edge) {
        0 -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        1 -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    val factor = listOf(0.8f, 1f, 1.25f, 1.5f, 1.8f).getOrElse(s.size) { 1f }
    sv.setApplyEmbeddedStyles(false)
    sv.setStyle(
        CaptionStyleCompat(
            fg, bg, android.graphics.Color.TRANSPARENT, edge, android.graphics.Color.BLACK,
            if (s.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT,
        )
    )
    sv.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * factor)
    sv.setBottomPaddingFraction(maxOf(lift, if (s.raised) 0.16f else SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION))
}

class TrackOption(val label: String, val group: Tracks.Group, val index: Int, val selected: Boolean, val channels: Int = 0)

object TrackHelper {

    fun options(player: Player, type: Int): List<TrackOption> {
        val out = ArrayList<TrackOption>()
        for (g in player.currentTracks.groups) {
            if (g.type != type) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val name = labelOf(g.getTrackFormat(i), out.size + 1, type)
                // Deux pistes identiques : on les numérote pour les distinguer
                val same = out.count { it.label == name || it.label.startsWith("$name (") }
                out.add(TrackOption(if (same > 0) "$name (${same + 1})" else name, g, i, g.isTrackSelected(i), g.getTrackFormat(i).channelCount.coerceAtLeast(0)))
            }
        }
        return out
    }

    fun select(player: Player, type: Int, option: TrackOption) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.index))
            .build()
    }

    fun disable(player: Player, type: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, true)
            .build()
    }

    fun isDisabled(player: Player, type: Int): Boolean =
        player.trackSelectionParameters.disabledTrackTypes.contains(type)

    /** Nom courant d'un format audio (« MP4A-LATM » ou « EAC3-JOC » ne parlent à personne). */
    private fun audioName(mime: String?): String = when (mime?.lowercase()?.substringBefore(';')) {
        null -> ""
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/ac3" -> "Dolby Digital"
        "audio/eac3" -> "Dolby Digital+"
        "audio/eac3-joc" -> "Dolby Atmos"
        "audio/ac4" -> "Dolby AC-4"
        "audio/true-hd" -> "Dolby TrueHD"
        "audio/vnd.dts" -> "DTS"
        "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/mpeg" -> "MP3"
        "audio/mpeg-l1", "audio/mpeg-l2" -> "MP2"
        "audio/raw" -> "PCM"
        else -> mime.substringAfter('/').uppercase()
    }

    private fun labelOf(f: Format, n: Int, type: Int): String {
        val parts = ArrayList<String>()
        val lang = f.language
        if (!lang.isNullOrBlank() && lang != "und") {
            val name = Locale.forLanguageTag(lang).getDisplayLanguage(Locale.FRANCE)
            parts.add(name.replaceFirstChar { it.uppercase() }.ifBlank { lang })
        }
        if (!f.label.isNullOrBlank()) parts.add(f.label!!)
        if (type == C.TRACK_TYPE_TEXT) {
            if (f.selectionFlags and C.SELECTION_FLAG_FORCED != 0) parts.add("forcés")
            if (f.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND) != 0) parts.add("malentendants")
        } else audioName(f.sampleMimeType).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        if (f.channelCount != Format.NO_VALUE && f.channelCount > 0) {
            parts.add(
                when (f.channelCount) {
                    1 -> "mono"; 2 -> "stéréo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${f.channelCount} canaux"
                }
            )
        }
        return if (parts.isEmpty()) "Piste $n" else parts.distinct().joinToString(" · ")
    }
}
