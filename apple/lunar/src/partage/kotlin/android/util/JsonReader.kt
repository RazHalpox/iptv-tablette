package android.util

import java.io.Closeable
import java.io.IOException
import java.io.Reader

enum class JsonToken { BEGIN_ARRAY, END_ARRAY, BEGIN_OBJECT, END_OBJECT, NAME, STRING, NUMBER, BOOLEAN, NULL, END_DOCUMENT }

class MalformedJsonException(message: String) : IOException(message)

/** Lecture d'un fichier JSON au fil de l'eau, sans jamais le garder en entier en mémoire. */
class JsonReader(private val source: Reader) : Closeable {
    var isLenient = false

    private val buf = CharArray(32 * 1024)
    private var pos = 0
    private var end = 0

    /** Genre de chaque niveau ouvert : tableau ou objet, et si un élément y a déjà été lu. */
    private var genres = BooleanArray(32)   // vrai : objet
    private var entames = BooleanArray(32)
    private var niveau = 0
    private var attendu: JsonToken? = null  // prochain élément, déjà reconnu
    private var apresNom = false            // on vient de lire « "nom": »

    private fun remplir(): Boolean {
        end = source.read(buf, 0, buf.size).coerceAtLeast(0)
        pos = 0
        return end > 0
    }

    private fun suivant(): Int = if (pos < end || remplir()) buf[pos++].code else -1

    /** Premier caractère utile, sans avancer dessus (-1 : fin du fichier). */
    private fun utile(): Int {
        while (true) {
            if (pos >= end && !remplir()) return -1
            val c = buf[pos]
            if (c > ' ' && c != '\uFEFF') return c.code
            pos++
        }
    }

    private fun erreur(quoi: String): Nothing = throw MalformedJsonException("JSON illisible : $quoi")

    fun peek(): JsonToken {
        attendu?.let { return it }
        if (niveau > 0 && !apresNom) {
            val objet = genres[niveau - 1]
            var c = utile()
            if (c == ','.code || c == ';'.code) {
                pos++
                c = utile()
            } else if (entames[niveau - 1] && c != ']'.code && c != '}'.code && c != -1) erreur("virgule absente")
            if (c == (if (objet) '}' else ']').code) return (if (objet) JsonToken.END_OBJECT else JsonToken.END_ARRAY).also { attendu = it }
            if (c == -1) erreur("fin du fichier")
            entames[niveau - 1] = true
            if (objet) return JsonToken.NAME.also { attendu = it }
        }
        val c = utile()
        return when {
            c == -1 -> JsonToken.END_DOCUMENT
            c == '{'.code -> JsonToken.BEGIN_OBJECT
            c == '['.code -> JsonToken.BEGIN_ARRAY
            c == '"'.code || c == '\''.code -> JsonToken.STRING
            c == 't'.code || c == 'f'.code || c == 'T'.code || c == 'F'.code -> JsonToken.BOOLEAN
            c == 'n'.code || c == 'N'.code -> JsonToken.NULL
            c == '-'.code || c == '+'.code || c == '.'.code || c in '0'.code..'9'.code -> JsonToken.NUMBER
            else -> JsonToken.STRING
        }.also { attendu = it }
    }

    private fun prendre(t: JsonToken) {
        val vu = peek()
        if (vu != t) erreur("$t attendu, $vu trouvé")
        attendu = null
        apresNom = false
    }

    private fun ouvrir(objet: Boolean) {
        pos++
        if (niveau == genres.size) {
            genres = genres.copyOf(niveau * 2)
            entames = entames.copyOf(niveau * 2)
        }
        genres[niveau] = objet
        entames[niveau] = false
        niveau++
    }

    fun beginArray() { prendre(JsonToken.BEGIN_ARRAY); ouvrir(false) }
    fun beginObject() { prendre(JsonToken.BEGIN_OBJECT); ouvrir(true) }
    fun endArray() { prendre(JsonToken.END_ARRAY); pos++; niveau-- }
    fun endObject() { prendre(JsonToken.END_OBJECT); pos++; niveau-- }

    fun hasNext(): Boolean = peek().let { it != JsonToken.END_ARRAY && it != JsonToken.END_OBJECT && it != JsonToken.END_DOCUMENT }

    fun nextName(): String {
        prendre(JsonToken.NAME)
        val c = utile()
        val nom = if (c == '"'.code || c == '\''.code) { pos++; chaine(c.toChar()) } else brut()
        if (utile() != ':'.code) erreur("deux-points absents")
        pos++
        apresNom = true
        return nom
    }

    fun nextString(): String {
        val t = peek()
        if (t != JsonToken.STRING && t != JsonToken.NUMBER && t != JsonToken.BOOLEAN) erreur("texte attendu, $t trouvé")
        prendre(t)
        val c = utile()
        return if (c == '"'.code || c == '\''.code) { pos++; chaine(c.toChar()) } else brut()
    }

    fun nextBoolean(): Boolean {
        prendre(JsonToken.BOOLEAN)
        return when (brut().lowercase()) {
            "true" -> true
            "false" -> false
            else -> erreur("vrai ou faux attendu")
        }
    }

    fun nextNull() {
        prendre(JsonToken.NULL)
        if (brut().lowercase() != "null") erreur("null attendu")
    }

    /** Saute l'élément suivant et tout ce qu'il contient. */
    fun skipValue() {
        val t = peek()
        if (t == JsonToken.NAME) { nextName(); return }
        prendre(t)
        when (t) {
            JsonToken.BEGIN_ARRAY, JsonToken.BEGIN_OBJECT -> sauterBloc()
            JsonToken.END_DOCUMENT -> Unit
            JsonToken.END_ARRAY, JsonToken.END_OBJECT -> erreur("rien à sauter")
            else -> {
                val c = utile()
                if (c == '"'.code || c == '\''.code) { pos++; sauterChaine(c.toChar()) } else brut()
            }
        }
    }

    private fun sauterBloc() {
        var profondeur = 0
        while (true) {
            when (val c = suivant()) {
                -1 -> erreur("fin du fichier")
                '{'.code, '['.code -> profondeur++
                '}'.code, ']'.code -> if (--profondeur == 0) return
                '"'.code, '\''.code -> sauterChaine(c.toChar())
            }
        }
    }

    private fun sauterChaine(fin: Char) {
        while (true) {
            when (suivant()) {
                -1 -> erreur("fin du fichier")
                '\\'.code -> suivant()
                fin.code -> return
            }
        }
    }

    private val texte = StringBuilder()

    private fun chaine(fin: Char): String {
        // Cas courant : tout le texte est déjà là, sans caractère échappé
        var i = pos
        while (i < end) {
            val c = buf[i]
            if (c == fin) {
                val s = buf.concatToString(pos, i)
                pos = i + 1
                return s
            }
            if (c == '\\') break
            i++
        }
        texte.setLength(0)
        while (true) {
            val c = suivant()
            when {
                c == -1 -> erreur("fin du fichier")
                c == fin.code -> return texte.toString()
                c != '\\'.code -> texte.append(c.toChar())
                else -> when (val e = suivant()) {
                    'n'.code -> texte.append('\n')
                    't'.code -> texte.append('\t')
                    'r'.code -> texte.append('\r')
                    'b'.code -> texte.append('\b')
                    'f'.code -> texte.append('\u000C')
                    'u'.code -> {
                        var n = 0
                        repeat(4) {
                            val h = suivant()
                            val d = if (h < 0) null else h.toChar().digitToIntOrNull(16)
                            n = n * 16 + (d ?: erreur("caractère \\u"))
                        }
                        texte.append(n.toChar())
                    }
                    -1 -> erreur("fin du fichier")
                    else -> texte.append(e.toChar())
                }
            }
        }
    }

    /** Nombre, booléen, null ou mot sans guillemets. */
    private fun brut(): String {
        texte.setLength(0)
        while (true) {
            if (pos >= end && !remplir()) break
            val c = buf[pos]
            if (c <= ' ' || c == ',' || c == ':' || c == ';' || c == ']' || c == '}' || c == '[' || c == '{') break
            texte.append(c)
            pos++
        }
        if (texte.isEmpty()) erreur("valeur vide")
        return texte.toString()
    }

    override fun close() = source.close()
}
