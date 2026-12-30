package org.json

/*
 * Même bibliothèque JSON que celle d'Android : mêmes noms, mêmes conversions (« 12 » lu comme un nombre, valeur absente
 * qui donne "" ou 0…), et l'ordre d'écriture est gardé.
 */

class JSONException(message: String) : Exception(message)

class JSONObject() {
    private val valeurs = LinkedHashMap<String, Any>()

    constructor(source: Map<*, *>) : this() {
        for ((k, v) in source) valeurs[k as? String ?: throw JSONException("clé nulle")] = emballer(v)
    }

    constructor(json: String) : this() {
        val o = Lecteur(json).document()
        if (o !is JSONObject) throw JSONException("ce n'est pas un objet JSON")
        valeurs.putAll(o.valeurs)
    }

    fun length(): Int = valeurs.size
    fun keys(): Iterator<String> = valeurs.keys.toList().iterator()
    fun has(name: String): Boolean = name in valeurs
    fun isNull(name: String): Boolean = valeurs[name].let { it == null || it === NULL }

    /** Une valeur nulle enlève l'entrée. */
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) valeurs.remove(name) else valeurs[name] = verifier(value)
        return this
    }

    fun remove(name: String): Any? = valeurs.remove(name)
    fun opt(name: String): Any? = valeurs[name]
    fun get(name: String): Any = valeurs[name] ?: throw JSONException("pas de valeur pour $name")

    fun optString(name: String, fallback: String = ""): String = valeurs[name]?.let { enTexte(it) } ?: fallback
    fun getString(name: String): String = enTexte(get(name))
    fun optInt(name: String, fallback: Int = 0): Int = enNombre(valeurs[name])?.toInt() ?: fallback
    fun getInt(name: String): Int = enNombre(get(name))?.toInt() ?: throw JSONException("$name n'est pas un nombre")
    fun optLong(name: String, fallback: Long = 0L): Long = enLong(valeurs[name]) ?: fallback
    fun getLong(name: String): Long = enLong(get(name)) ?: throw JSONException("$name n'est pas un nombre")
    fun optDouble(name: String, fallback: Double = Double.NaN): Double = enNombre(valeurs[name])?.toDouble() ?: fallback
    fun optBoolean(name: String, fallback: Boolean = false): Boolean = enBooleen(valeurs[name]) ?: fallback
    fun optJSONObject(name: String): JSONObject? = valeurs[name] as? JSONObject
    fun getJSONObject(name: String): JSONObject = optJSONObject(name) ?: throw JSONException("$name n'est pas un objet")
    fun optJSONArray(name: String): JSONArray? = valeurs[name] as? JSONArray
    fun getJSONArray(name: String): JSONArray = optJSONArray(name) ?: throw JSONException("$name n'est pas une liste")

    override fun toString(): String = StringBuilder().also { ecrire(it) }.toString()

    internal fun ecrire(o: StringBuilder) {
        o.append('{')
        var premier = true
        for ((k, v) in valeurs) {
            if (!premier) o.append(',')
            premier = false
            citer(o, k)
            o.append(':')
            ecrireValeur(o, v)
        }
        o.append('}')
    }

    internal fun ajouter(name: String, value: Any) { valeurs[name] = value }

    companion object {
        val NULL: Any = object {
            override fun equals(other: Any?) = other == null || other === this
            override fun hashCode() = 0
            override fun toString() = "null"
        }
    }
}

class JSONArray() {
    private val valeurs = ArrayList<Any?>()

    constructor(source: Collection<*>) : this() {
        source.forEach { valeurs.add(emballer(it)) }
    }

    constructor(json: String?) : this() {
        val a = Lecteur(json ?: throw JSONException("texte absent")).document()
        if (a !is JSONArray) throw JSONException("ce n'est pas une liste JSON")
        valeurs.addAll(a.valeurs)
    }

    fun length(): Int = valeurs.size

    fun put(value: Any?): JSONArray {
        valeurs.add(value?.let { verifier(it) })
        return this
    }

    fun opt(index: Int): Any? = valeurs.getOrNull(index)
    fun get(index: Int): Any = opt(index) ?: throw JSONException("pas de valeur à la place $index")
    fun optString(index: Int, fallback: String = ""): String = opt(index)?.let { enTexte(it) } ?: fallback
    fun getString(index: Int): String = enTexte(get(index))
    fun optInt(index: Int, fallback: Int = 0): Int = enNombre(opt(index))?.toInt() ?: fallback
    fun optLong(index: Int, fallback: Long = 0L): Long = enLong(opt(index)) ?: fallback
    fun optDouble(index: Int, fallback: Double = Double.NaN): Double = enNombre(opt(index))?.toDouble() ?: fallback
    fun optBoolean(index: Int, fallback: Boolean = false): Boolean = enBooleen(opt(index)) ?: fallback
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject
    fun getJSONObject(index: Int): JSONObject = optJSONObject(index) ?: throw JSONException("pas d'objet à la place $index")
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    override fun toString(): String = StringBuilder().also { ecrire(it) }.toString()

    internal fun ecrire(o: StringBuilder) {
        o.append('[')
        valeurs.forEachIndexed { i, v ->
            if (i > 0) o.append(',')
            ecrireValeur(o, v)
        }
        o.append(']')
    }

    internal fun ajouter(value: Any) { valeurs.add(value) }
}

// ---------- Conversions ----------

private fun verifier(v: Any): Any {
    if (v is Double && (v.isNaN() || v.isInfinite()) || v is Float && (v.isNaN() || v.isInfinite())) throw JSONException("nombre interdit : $v")
    return v
}

private fun emballer(v: Any?): Any = when (v) {
    null -> JSONObject.NULL
    is JSONObject, is JSONArray, is String, is Boolean, is Number -> v
    is Map<*, *> -> JSONObject(v)
    is Collection<*> -> JSONArray(v)
    else -> v.toString()
}

private fun enTexte(v: Any): String = when (v) {
    is String -> v
    is Number -> nombre(v)
    else -> v.toString()
}

private fun enNombre(v: Any?): Number? = when (v) {
    is Number -> v
    is String -> v.trim().toDoubleOrNull()
    else -> null
}

/** Sans passer par un nombre à virgule, qui perdrait les derniers chiffres des grands nombres. */
private fun enLong(v: Any?): Long? = when (v) {
    is Number -> v.toLong()
    is String -> v.trim().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    else -> null
}

private fun enBooleen(v: Any?): Boolean? = when (v) {
    is Boolean -> v
    is String -> if (v.equals("true", true)) true else if (v.equals("false", true)) false else null
    else -> null
}

/** « 5 » et non « 5.0 ». */
private fun nombre(n: Number): String {
    if (n is Double || n is Float) {
        val d = n.toDouble()
        val l = d.toLong()
        if (d == l.toDouble() && l < 1L shl 53 && l > -(1L shl 53)) return l.toString()
    }
    return n.toString()
}

private fun ecrireValeur(o: StringBuilder, v: Any?) {
    when (v) {
        null -> o.append("null")
        is JSONObject -> v.ecrire(o)
        is JSONArray -> v.ecrire(o)
        is Boolean -> o.append(v.toString())
        is Number -> o.append(nombre(v))
        else -> if (v === JSONObject.NULL) o.append("null") else citer(o, v.toString())
    }
}

private fun citer(o: StringBuilder, s: String) {
    o.append('"')
    for (c in s) when {
        c == '"' || c == '\\' -> o.append('\\').append(c)
        c == '\n' -> o.append("\\n")
        c == '\r' -> o.append("\\r")
        c == '\t' -> o.append("\\t")
        c < ' ' -> o.append("\\u").append(c.code.toString(16).padStart(4, '0'))
        else -> o.append(c)
    }
    o.append('"')
}

// ---------- Lecture ----------

private class Lecteur(private val s: String) {
    private var i = 0

    private fun erreur(quoi: String): Nothing = throw JSONException("$quoi à la place $i")

    private fun utile(): Char {
        while (i < s.length && (s[i] <= ' ' || s[i] == '\uFEFF')) i++
        return if (i < s.length) s[i] else '\u0000'
    }

    fun document(): Any {
        if (utile() == '\u0000') erreur("rien à lire")
        return valeur()
    }

    private fun valeur(): Any = when (val c = utile()) {
        '{' -> objet()
        '[' -> liste()
        '"', '\'' -> { i++; chaine(c) }
        '\u0000' -> erreur("fin inattendue")
        else -> mot()
    }

    private fun objet(): JSONObject {
        val o = JSONObject()
        i++
        if (utile() == '}') { i++; return o }
        while (true) {
            val c = utile()
            val nom = if (c == '"' || c == '\'') { i++; chaine(c) } else mot().toString()
            if (utile() != ':') erreur("deux-points attendus")
            i++
            o.ajouter(nom, valeur())
            when (utile()) {
                ',', ';' -> { i++; if (utile() == '}') { i++; return o } }
                '}' -> { i++; return o }
                else -> erreur("objet mal fermé")
            }
        }
    }

    private fun liste(): JSONArray {
        val a = JSONArray()
        i++
        if (utile() == ']') { i++; return a }
        while (true) {
            a.ajouter(valeur())
            when (utile()) {
                ',', ';' -> { i++; if (utile() == ']') { i++; return a } }
                ']' -> { i++; return a }
                else -> erreur("liste mal fermée")
            }
        }
    }

    private fun chaine(fin: Char): String {
        val debut = i
        while (i < s.length && s[i] != fin && s[i] != '\\') i++
        if (i >= s.length) erreur("texte non fermé")
        if (s[i] == fin) return s.substring(debut, i++)
        val o = StringBuilder(s.substring(debut, i))
        while (true) {
            if (i >= s.length) erreur("texte non fermé")
            val c = s[i++]
            if (c == fin) return o.toString()
            if (c != '\\') {
                o.append(c)
                continue
            }
            if (i >= s.length) erreur("texte non fermé")
            when (val e = s[i++]) {
                'n' -> o.append('\n')
                't' -> o.append('\t')
                'r' -> o.append('\r')
                'b' -> o.append('\b')
                'f' -> o.append('\u000C')
                'u' -> {
                    if (i + 4 > s.length) erreur("caractère \\u incomplet")
                    o.append((s.substring(i, i + 4).toIntOrNull(16) ?: erreur("caractère \\u")).toChar())
                    i += 4
                }
                else -> o.append(e)
            }
        }
    }

    /** Nombre, booléen, null, ou mot sans guillemets. */
    private fun mot(): Any {
        val debut = i
        while (i < s.length && s[i] > ' ' && s[i] !in ",:;]}[{\"") i++
        val m = s.substring(debut, i)
        if (m.isEmpty()) erreur("valeur attendue")
        return when {
            m.equals("null", true) -> JSONObject.NULL
            m.equals("true", true) -> true
            m.equals("false", true) -> false
            '.' in m || 'e' in m || 'E' in m -> m.toDoubleOrNull() ?: m
            else -> m.toLongOrNull()?.let { l -> if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l } ?: m.toDoubleOrNull() ?: m
        }
    }
}
