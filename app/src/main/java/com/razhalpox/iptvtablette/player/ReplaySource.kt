package com.razhalpox.iptvtablette.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractorInput
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.TsExtractor
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/*
 * Replay d'une chaîne (MPEG-TS envoyé d'un trait par le serveur, sans durée ni possibilité de reprendre plus loin).
 *
 * ExoPlayer considère un tel flux comme impossible à parcourir : tout saut le ramenait à zéro. Ici :
 * - il a le droit de se déplacer dans ce qui est déjà en mémoire (petits sauts, sans rien redemander) ;
 * - il ne redemande jamais le flux de lui-même : il le reprendrait au début. Un saut plus long, ou une coupure, repasse par
 *   PlayerScreen, qui redemande l'émission à partir de la bonne minute.
 */

/** La connexion a été coupée en route : le replay est à redemander. */
class ReplayCutException : IOException("replay à redemander")

/** Un replay demandé au serveur, à partir d'une minute. */
class ReplayStream(url: String, http: DataSource.Factory, extractors: ExtractorsFactory) {
    /** Vrai pour du MPEG-TS, le format habituel : pour les autres (MP4…), ExoPlayer garde son fonctionnement normal. */
    @Volatile internal var oneWay = false
    @Volatile internal var opened = false
    /** Le serveur a tout envoyé. */
    @Volatile var complete = false
        internal set
    /** Dernier instant reçu de chaque piste (image et son), en microsecondes. */
    internal val received = ConcurrentHashMap<Int, Long>()

    /** Jusqu'où il est en mémoire, à compter de cette minute. En pause, le lecteur ne le dit qu'une fois par seconde. */
    val loadedMs: Long get() = (received.values.minOrNull() ?: 0L) / 1000

    val source: MediaSource = ProgressiveMediaSource.Factory({ ReplayDataSource(http.createDataSource(), this) }, ReplayExtractors(extractors, this))
        .setLoadErrorHandlingPolicy(ReplayErrors)
        .createMediaSource(MediaItem.fromUri(url))
}

private class ReplayDataSource(private val http: DataSource, private val request: ReplayStream) : DataSource {
    override fun open(dataSpec: DataSpec): Long {
        if (request.oneWay && request.opened) throw ReplayCutException()
        http.open(dataSpec)
        request.opened = true
        // Longueur « connue » : sinon ExoPlayer se croit en direct et refuse même les sauts en mémoire
        return ENDLESS
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        http.read(buffer, offset, length).also { if (it == C.RESULT_END_OF_INPUT) request.complete = true }

    override fun addTransferListener(transferListener: TransferListener) = http.addTransferListener(transferListener)
    override fun getUri(): Uri? = http.uri
    override fun getResponseHeaders(): Map<String, List<String>> = http.responseHeaders
    override fun close() = http.close()

    private companion object {
        const val ENDLESS = Long.MAX_VALUE / 4
    }
}

/** « On peut se déplacer », sans dire où dans le fichier : ne sert que pour ce qui est en mémoire. */
private object InMemoryOnly : SeekMap {
    override fun isSeekable() = true
    override fun getDurationUs() = C.TIME_UNSET
    override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint.START)
}

private class ReplayTsExtractor(private val ts: Extractor, private val request: ReplayStream) : Extractor {
    private var source: ExtractorInput? = null
    private var endless: ExtractorInput? = null

    override fun sniff(input: ExtractorInput): Boolean = ts.sniff(input)
    override fun getSniffFailureDetails() = ts.sniffFailureDetails

    override fun init(output: ExtractorOutput) {
        request.oneWay = true // appelé seulement si c'est bien du MPEG-TS
        ts.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type).let {
                if (type == C.TRACK_TYPE_VIDEO || type == C.TRACK_TYPE_AUDIO) Watched(it, id, request) else it
            }
            override fun endTracks() = output.endTracks()
            override fun seekMap(seekMap: SeekMap) = output.seekMap(InMemoryOnly)
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (source !== input) {
            source = input
            // La vraie longueur est inconnue : il ne va pas chercher la durée à la fin
            endless = object : ForwardingExtractorInput(input) {
                override fun getLength(): Long = C.LENGTH_UNSET.toLong()
            }
        }
        return ts.read(endless!!, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) = ts.seek(position, timeUs)
    override fun release() = ts.release()
    override fun getUnderlyingImplementation(): Extractor = ts.underlyingImplementation
}

/** Note au passage jusqu'où une piste est chargée. */
private class Watched(output: TrackOutput, private val id: Int, private val request: ReplayStream) : ForwardingTrackOutput(output) {
    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        super.sampleMetadata(timeUs, flags, size, offset, cryptoData)
        if (timeUs > (request.received[id] ?: -1L)) request.received[id] = timeUs
    }
}

private class ReplayExtractors(private val all: ExtractorsFactory, private val request: ReplayStream) : ExtractorsFactory {
    private fun adapt(list: Array<Extractor>): Array<Extractor> =
        Array(list.size) { i -> list[i].let { if (it.underlyingImplementation is TsExtractor) ReplayTsExtractor(it, request) else it } }

    override fun createExtractors(): Array<Extractor> = adapt(all.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> = adapt(all.createExtractors(uri, responseHeaders))
}

/** Inutile d'insister sur une demande coupée (on la refera à partir de la bonne minute) ou sur un passage que le serveur n'a pas. */
private object ReplayErrors : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val e = loadErrorInfo.exception
        val absent = e is HttpDataSource.InvalidResponseCodeException && (e.responseCode == 404 || e.responseCode == 410)
        return if (e is ReplayCutException || absent) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }
}
