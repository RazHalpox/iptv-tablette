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
    )

    fun parse(file: File, from: Long, to: Long): Result {
        val raw = BufferedInputStream(FileInputStream(file), 128 * 1024)
        raw.mark(4)
        val b1 = raw.read()
        val b2 = raw.read()
        raw.reset()
        val input: InputStream = if (b1 == 0x1f && b2 == 0x8b) BufferedInputStream(GZIPInputStream(raw, 64 * 1024), 128 * 1024) else raw
        return input.use { parseStream(it, from, to) }
    }

    private fun parseStream(input: InputStream, from: Long, to: Long): Result {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)

        val progs = HashMap<String, ArrayList<Programme>>()
        val names = HashMap<String, String>()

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
                        }
                        "programme" -> {
                            inProg = true
                            pChannel = (parser.getAttributeValue(null, "channel") ?: "").lowercase()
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
        return Result(sorted, names)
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
