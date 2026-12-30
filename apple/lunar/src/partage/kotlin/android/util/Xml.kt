package android.util

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.InputStream

object Xml {
    fun newPullParser(): XmlPullParser = LecteurXml()
}

/**
 * Lecture d'un fichier XML balise par balise. Les guides TV font souvent plusieurs centaines de Mo : on travaille sur les
 * octets, et un texte n'est décodé que si on le demande ([nextText]).
 */
private class LecteurXml : XmlPullParser {
    private lateinit var source: InputStream
    private val buf = ByteArray(128 * 1024)
    private var pos = 0
    private var end = 0
    private var latin = false

    override var eventType = XmlPullParser.START_DOCUMENT
        private set
    override var name: String? = null
        private set
    private val noms = ArrayList<String>()
    private val valeurs = ArrayList<String>()
    private var vide = false // « <balise/> » : sa fin suit aussitôt

    override fun setFeature(name: String, state: Boolean) = Unit

    override fun setInput(input: InputStream, encoding: String?) {
        source = input
        if (encoding != null) latin = estLatin(encoding)
    }

    private fun estLatin(nom: String) = nom.lowercase().let { it.startsWith("iso-8859") || it.startsWith("windows-125") || it == "latin1" }

    private fun octet(): Int {
        if (pos >= end) {
            end = source.read(buf, 0, buf.size).coerceAtLeast(0)
            pos = 0
            if (end == 0) return -1
        }
        return buf[pos++].toInt() and 255
    }

    // Texte en cours de lecture
    private var mot = ByteArray(256)
    private var taille = 0

    private fun garder(b: Int) {
        if (taille == mot.size) mot = mot.copyOf(taille * 2)
        mot[taille++] = b.toByte()
    }

    private fun lettres(): String {
        if (!latin) return mot.decodeToString(0, taille)
        val c = CharArray(taille) { (mot[it].toInt() and 255).toChar() }
        return c.concatToString()
    }

    override fun getAttributeValue(namespace: String?, name: String): String? {
        val i = noms.indexOf(name)
        return if (i < 0) null else valeurs[i]
    }

    override fun next(): Int {
        if (vide) {
            vide = false
            eventType = XmlPullParser.END_TAG
            return eventType
        }
        while (true) {
            // Texte entre deux balises : sauté sans être lu
            while (true) {
                if (pos >= end) {
                    if (octet() < 0) return fin()
                    pos--
                }
                var i = pos
                while (i < end && buf[i] != CHEVRON) i++
                pos = i
                if (i < end) {
                    pos++
                    break
                }
            }
            if (balise()) return eventType
            if (eventType == XmlPullParser.END_DOCUMENT) return eventType
        }
    }

    private fun fin(): Int {
        eventType = XmlPullParser.END_DOCUMENT
        name = null
        return eventType
    }

    /** Lit une balise, après « < ». Faux si ce n'en est pas une (commentaire, déclaration…). */
    private fun balise(): Boolean {
        when (val c = octet()) {
            -1 -> { fin(); return false }
            '?'.code -> { declaration(); return false }
            '!'.code -> { special(null); return false }
            '/'.code -> {
                taille = 0
                while (true) {
                    val b = octet()
                    if (b < 0) { fin(); return false }
                    if (b == '>'.code) break
                    if (b > 32) garder(b)
                }
                name = lettres()
                eventType = XmlPullParser.END_TAG
                return true
            }
            else -> {
                taille = 0
                garder(c)
                var b = 0
                while (true) {
                    b = octet()
                    if (b < 0) { fin(); return false }
                    if (b <= 32 || b == '>'.code || b == '/'.code) break
                    garder(b)
                }
                name = lettres()
                attributs(b)
                eventType = XmlPullParser.START_TAG
                return true
            }
        }
    }

    private fun attributs(premier: Int) {
        noms.clear()
        valeurs.clear()
        vide = false
        var b = premier
        while (true) {
            while (b in 0..32) b = octet()
            when (b) {
                -1, '>'.code -> return
                '/'.code -> { vide = true; b = octet(); continue }
            }
            vide = false
            taille = 0
            while (b > 32 && b != '='.code && b != '>'.code && b != '/'.code) { garder(b); b = octet() }
            val nom = lettres()
            while (b in 0..32) b = octet()
            if (b != '='.code) continue // attribut sans valeur
            b = octet()
            while (b in 0..32) b = octet()
            if (b != '"'.code && b != '\''.code) throw XmlPullParserException("valeur d'attribut sans guillemets")
            val guillemet = b
            taille = 0
            var code = false
            while (true) {
                b = octet()
                if (b < 0) return
                if (b == guillemet) break
                if (b == '&'.code) code = true
                garder(b)
            }
            noms.add(nom)
            valeurs.add(lettres().let { if (code) sansEntites(it) else it })
            b = octet()
        }
    }

    /** « <?xml version="1.0" encoding="ISO-8859-1"?> » */
    private fun declaration() {
        taille = 0
        var avant = 0
        while (true) {
            val b = octet()
            if (b < 0) { fin(); return }
            if (b == '>'.code && avant == '?'.code) break
            if (taille < 400) garder(b)
            avant = b
        }
        val t = mot.decodeToString(0, taille)
        if (t.startsWith("xml")) Regex("""encoding\s*=\s*["']([^"']+)""").find(t)?.let { latin = estLatin(it.groupValues[1]) }
    }

    /** Commentaire, CDATA ou DOCTYPE, après « <! ». Le texte d'un CDATA est ajouté à [texte]. */
    private fun special(texte: StringBuilder?) {
        val a = octet()
        if (a == '-'.code) {
            octet()
            var p = 0
            var q = 0
            while (true) {
                val b = octet()
                if (b < 0) { fin(); return }
                if (b == '>'.code && p == '-'.code && q == '-'.code) return
                q = p
                p = b
            }
        }
        if (a == '['.code) {
            repeat(6) { octet() } // CDATA[
            taille = 0
            while (true) {
                val b = octet()
                if (b < 0) { fin(); return }
                if (b == '>'.code && taille >= 2 && mot[taille - 1] == CROCHET && mot[taille - 2] == CROCHET) break
                garder(b)
            }
            taille -= 2
            texte?.append(lettres())
            return
        }
        var ouverts = 0
        while (true) {
            when (octet()) {
                -1 -> { fin(); return }
                '['.code -> ouverts++
                ']'.code -> ouverts--
                '>'.code -> if (ouverts <= 0) return
            }
        }
    }

    /** Texte de la balise ouverte, jusqu'à sa fin (les balises à l'intérieur sont ignorées). */
    override fun nextText(): String {
        if (eventType != XmlPullParser.START_TAG) throw XmlPullParserException("pas au début d'une balise")
        val balise = name
        if (vide) {
            next()
            return ""
        }
        val texte = StringBuilder()
        var dedans = 0
        while (true) {
            taille = 0
            var code = false
            while (true) {
                val b = octet()
                if (b < 0) { fin(); throw XmlPullParserException("fin du fichier") }
                if (b == CHEVRON.toInt()) break
                if (b == '&'.code) code = true
                garder(b)
            }
            if (taille > 0) texte.append(lettres().let { if (code) sansEntites(it) else it })
            // « <! » : commentaire ou CDATA, dont le texte compte
            val b = octet()
            if (b == '!'.code) {
                special(texte)
                if (eventType == XmlPullParser.END_DOCUMENT) throw XmlPullParserException("fin du fichier")
                continue
            }
            if (b < 0) { fin(); throw XmlPullParserException("fin du fichier") }
            pos--
            if (!balise()) continue
            if (eventType == XmlPullParser.START_TAG) {
                if (vide) vide = false else dedans++
            } else if (dedans == 0) {
                name = balise
                return texte.toString()
            } else dedans--
        }
    }

    private companion object {
        const val CHEVRON = '<'.code.toByte()
        const val CROCHET = ']'.code.toByte()

        fun sansEntites(s: String): String {
            val out = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                val f = if (c == '&') s.indexOf(';', i) else -1
                if (f < 0 || f - i > 10) {
                    out.append(c)
                    i++
                    continue
                }
                val e = s.substring(i + 1, f)
                val lu = when {
                    e == "amp" -> "&"
                    e == "lt" -> "<"
                    e == "gt" -> ">"
                    e == "quot" -> "\""
                    e == "apos" -> "'"
                    e == "nbsp" -> "\u00a0"
                    e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { lettre(it) }
                    e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { lettre(it) }
                    else -> null
                }
                if (lu == null) {
                    out.append(c)
                    i++
                } else {
                    out.append(lu)
                    i = f + 1
                }
            }
            return out.toString()
        }

        fun lettre(code: Int): String? = when (code) {
            in 1..0xFFFF -> code.toChar().toString()
            in 0x10000..0x10FFFF -> charArrayOf((0xD800 + ((code - 0x10000) shr 10)).toChar(), (0xDC00 + ((code - 0x10000) and 0x3FF)).toChar()).concatToString()
            else -> null
        }
    }
}
