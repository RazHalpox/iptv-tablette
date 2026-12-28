package com.razhalpox.iptvtablette.player

import android.net.Uri
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import java.io.EOFException

/**
 * Réglages de lecture pour l'IPTV, surtout le MPEG-TS (chaînes, replays, enregistrements).
 *
 * En H.264, presque tous les flux annoncent chaque image par un séparateur (« AUD »). Pour les rares flux qui n'en ont
 * pas, ExoPlayer sait trouver lui-même où commence chaque image, mais faire les deux à la fois coupe chaque image en
 * deux envois, dont un sans image : certains décodeurs ne rendent jamais celui-là, et se bloquent au bout de quelques
 * images (image figée, le son continue). On regarde donc le début du flux avant de choisir.
 */
class IptvExtractors : ExtractorsFactory {
    private val delimited = factory(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
    private val searched = factory(
        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
    )

    private fun factory(tsFlags: Int) = DefaultExtractorsFactory()
        .setTsExtractorFlags(tsFlags)
        .setConstantBitrateSeekingEnabled(true)

    override fun createExtractors(): Array<Extractor> = withChoice(delimited.createExtractors())

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        withChoice(delimited.createExtractors(uri, responseHeaders))

    private fun isTs(e: Extractor) = e.underlyingImplementation is TsExtractor

    private fun withChoice(list: Array<Extractor>): Array<Extractor> =
        Array(list.size) { i -> list[i].let { e -> if (isTs(e)) TsChooser(e) { searched.createExtractors().first(::isTs) } else e } }

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        delimited.setSubtitleParserFactory(subtitleParserFactory)
        searched.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }
}

/** Choisit, à la première lecture, l'extracteur qui convient au flux. */
private class TsChooser(private val delimited: Extractor, private val searched: () -> Extractor) : Extractor {
    private var chosen: Extractor? = null
    private var output: ExtractorOutput? = null
    private var start: Pair<Long, Long>? = null // position demandée avant le choix

    override fun sniff(input: ExtractorInput): Boolean = delimited.sniff(input)
    override fun getSniffFailureDetails() = delimited.sniffFailureDetails

    override fun init(output: ExtractorOutput) {
        this.output = output
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val e = chosen ?: (if (picturesAreDelimited(input)) delimited else searched()).also { e ->
            output?.let { e.init(it) }
            start?.let { (position, timeUs) -> e.seek(position, timeUs) }
            chosen = e
        }
        return e.read(input, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) {
        chosen?.seek(position, timeUs) ?: run { start = position to timeUs }
    }

    override fun release() = (chosen ?: delimited).release()

    override fun getUnderlyingImplementation(): Extractor = (chosen ?: delimited).underlyingImplementation
}

private const val PACKET = 188
private const val SYNC = 0x47.toByte()
private const val ACCESS_UNIT_DELIMITER = 9
/** Images regardées avant de choisir. */
private const val PICTURES = 3
/** 1,5 Mo : au-delà, on choisit avec ce qu'on a vu. */
private const val MAX_PACKETS = 8_000
/** Paquets de son reçus sans aucune image : c'est une radio, inutile d'attendre. */
private const val SOUND_ONLY = 5

/** Les premières images du flux sont-elles toutes annoncées par un séparateur ? Rien n'est consommé. */
private fun picturesAreDelimited(input: ExtractorInput): Boolean {
    val p = ByteArray(PACKET)
    val sounds = HashMap<Int, Int>()
    var found = 0
    try {
        repeat(MAX_PACKETS) {
            if (!input.peekFully(p, 0, PACKET, true) || p[0] != SYNC) return found > 0
            val unitStart = p[1].toInt() and 0x40 != 0
            val control = p[3].toInt() shr 4 and 3 // 1 : données, 2 : en-tête seul, 3 : les deux
            if (!unitStart || control and 1 == 0) return@repeat
            var i = if (control == 3) 5 + (p[4].toInt() and 0xFF) else 4
            if (i + 9 > PACKET || p[i] != 0.toByte() || p[i + 1] != 0.toByte() || p[i + 2] != 1.toByte()) return@repeat
            if (p[i + 3].toInt() and 0xF0 != 0xE0) {
                val pid = p[1].toInt() and 0x1F shl 8 or (p[2].toInt() and 0xFF)
                val n = (sounds[pid] ?: 0) + 1
                sounds[pid] = n
                if (n >= SOUND_ONLY && found == 0) return false
                return@repeat
            }
            // Première unité de l'image : 00 00 01 (ou 00 00 00 01), puis son type
            i += 9 + (p[i + 8].toInt() and 0xFF)
            val from = i
            while (i < PACKET && p[i] == 0.toByte()) i++
            val delimiter = i - from >= 2 && i + 1 < PACKET && p[i] == 1.toByte() && p[i + 1].toInt() and 0x1F == ACCESS_UNIT_DELIMITER
            if (!delimiter) return false
            if (++found == PICTURES) return true
        }
        return found > 0
    } catch (_: EOFException) {
        return found > 0
    } finally {
        input.resetPeekPosition()
    }
}
