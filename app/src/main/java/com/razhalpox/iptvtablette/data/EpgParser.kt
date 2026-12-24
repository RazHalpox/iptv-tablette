package com.razhalpox.iptvtablette.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.GZIPInputStream

/** Lecture d'un guide TV au format XMLTV (éventuellement compressé en .gz). */
object EpgParser {

    class Result(
        val programmes: Map<String, List<Programme>>,   // clé = id de chaîne en minuscules
        val nameToId: Map<String, String>,              // nom affiché (minuscules) -> id
        val keyToId: Map<String, String>,               // nom réduit (ChannelNames.guideKey) -> id
    )

    /**
     * [wantedIds] / [wantedNames] (en minuscules) : seules les chaînes demandées sont gardées, les autres
     * programmes sont sautés sans être décodés. Null = tout garder. [wantedKeys] : noms réduits des chaînes
     * à retrouver même si leur nom ne s'écrit pas tout à fait pareil dans le guide.
     */
    fun parse(
        file: File, from: Long, to: Long, wantedIds: Set<String>? = null, wantedNames: Set<String>? = null, wantedKeys: Set<String> = emptySet(),
    ): Result {
        val raw = BufferedInputStream(FileInputStream(file), 128 * 1024)
        raw.mark(4)
        val b1 = raw.read()
        val b2 = raw.read()
        raw.reset()
        val input: InputStream = if (b1 == 0x1f && b2 == 0x8b) BufferedInputStream(GZIPInputStream(raw, 64 * 1024), 128 * 1024) else raw
        return input.use { parseStream(it, from, to, wantedIds, wantedNames, wantedKeys) }
    }

    private fun parseStream(
        input: InputStream, from: Long, to: Long, wantedIds: Set<String>?, wantedNames: Set<String>?, wantedKeys: Set<String>,
    ): Result {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)

        val progs = HashMap<String, ArrayList<Programme>>()
        val names = HashMap<String, String>()
        val keys = HashMap<String, String>()
        // Identifiants retenus grâce au nom de la chaîne (quand le fournisseur ne donne pas l'identifiant du guide)
        val byName = HashSet<String>()

        var inChannel = false
        var channelId = ""
        var inProg = false
        var pChannel = ""
        var pStart = 0L
        var pStop = 0L
        var pTitle = ""
        var pDesc = ""

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            try {
                if (ev == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "channel" -> {
                            inChannel = true
                            channelId = parser.getAttributeValue(null, "id") ?: ""
                        }
                        "display-name" -> if (inChannel && channelId.isNotEmpty()) {
                            val n = parser.nextText().trim().lowercase()
                            if (n.isNotEmpty() && n !in names) names[n] = channelId.lowercase()
                            if (wantedNames != null && n in wantedNames) byName.add(channelId.lowercase())
                            if (wantedKeys.isNotEmpty()) {
                                val k = ChannelNames.guideKey(n)
                                if (k != null && k in wantedKeys && k !in keys) {
                                    keys[k] = channelId.lowercase()
                                    byName.add(channelId.lowercase())
                                }
                            }
                        }
                        "programme" -> {
                            pChannel = (parser.getAttributeValue(null, "channel") ?: "").lowercase()
                            if (wantedIds != null && pChannel !in wantedIds && pChannel !in byName) {
                                // Chaîne non affichée : on saute tout le programme sans le décoder
                                skipSubtree(parser)
                                ev = parser.next()
                                continue
                            }
                            inProg = true
                            pStart = parseTime(parser.getAttributeValue(null, "start"))
                            pStop = parseTime(parser.getAttributeValue(null, "stop"))
                            pTitle = ""
                            pDesc = ""
                        }
                        "title" -> if (inProg && pTitle.isEmpty()) pTitle = parser.nextText().trim()
                        "desc" -> if (inProg && pDesc.isEmpty()) pDesc = parser.nextText().trim()
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    when (parser.name) {
                        "channel" -> inChannel = false
                        "programme" -> {
                            inProg = false
                            if (pChannel.isNotEmpty() && pStop > from && pStart < to && pStop > pStart) {
                                progs.getOrPut(pChannel) { ArrayList() }.add(Programme(pStart, pStop, pTitle, pDesc))
                            }
                        }
                    }
                }
                ev = parser.next()
            } catch (e: Exception) {
                // Une balise mal formée ne doit pas faire échouer tout le guide
                ev = try { parser.next() } catch (e2: Exception) { XmlPullParser.END_DOCUMENT }
            }
        }
        val sorted = HashMap<String, List<Programme>>(progs.size)
        for ((k, v) in progs) {
            v.sortBy { it.start }
            sorted[k] = v
        }
        return Result(sorted, names, keys)
    }

    /** Saute la balise ouverte et tout son contenu (le curseur finit sur sa balise de fin). */
    private fun skipSubtree(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    /** Format XMLTV : "20261216203000 +0100" */
    fun parseTime(s: String?): Long {
        if (s == null || s.length < 12) return 0L
        return try {
            val y = s.substring(0, 4).toInt()
            val mo = s.substring(4, 6).toInt()
            val d = s.substring(6, 8).toInt()
            val h = s.substring(8, 10).toInt()
            val mi = s.substring(10, 12).toInt()
            val se = if (s.length >= 14 && s[12].isDigit()) s.substring(12, 14).toInt() else 0
            var millis = LocalDateTime.of(y, mo, d, h, mi, se).toEpochSecond(ZoneOffset.UTC) * 1000L
            val signIdx = s.indexOfAny(charArrayOf('+', '-'), 12)
            if (signIdx > 0) {
                val off = s.substring(signIdx + 1).trim().replace(":", "")
                val oh = off.take(2).toIntOrNull() ?: 0
                val om = off.drop(2).take(2).toIntOrNull() ?: 0
                val sign = if (s[signIdx] == '-') -1 else 1
                millis -= sign * (oh * 60L + om) * 60_000L
            }
            millis
        } catch (e: Exception) {
            0L
        }
    }
}
