@file:OptIn(ExperimentalForeignApi::class)

package com.razhalpox.iptvtablette.apple.jvm

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.cinterop.ExperimentalForeignApi

/** Codage d'un texte en octets. */
class Charset internal constructor(val nom: String) {
    fun lire(b: ByteArray, de: Int = 0, nombre: Int = b.size): String =
        if (this === Charsets.ISO_8859_1) CharArray(nombre) { (b[de + it].toInt() and 255).toChar() }.concatToString() else b.decodeToString(de, de + nombre)

    fun ecrire(s: String): ByteArray =
        if (this === Charsets.ISO_8859_1) ByteArray(s.length) { if (s[it].code < 256) s[it].code.toByte() else '?'.code.toByte() } else s.encodeToByteArray()
}

object Charsets {
    val UTF_8 = Charset("UTF-8")
    val ISO_8859_1 = Charset("ISO-8859-1")
    val US_ASCII = Charset("US-ASCII")
}

@Suppress("FunctionName")
fun String(b: ByteArray, charset: Charset = Charsets.UTF_8): String = charset.lire(b)
@Suppress("FunctionName")
fun String(b: ByteArray, offset: Int, length: Int, charset: Charset = Charsets.UTF_8): String = charset.lire(b, offset, length)

fun String.toByteArray(charset: Charset = Charsets.UTF_8): ByteArray = charset.ecrire(this)
fun ByteArray.toString(charset: Charset): String = charset.lire(this)

/** Nom de la classe, pour les messages techniques. */
val Any.nomClasse: String get() = this::class.simpleName ?: "?"

// ---------- « %02d », « %.1f »… ----------

fun String.format(vararg args: Any?): String = mettreEnForme(Locale.getDefault(), this, args)
fun String.format(locale: Locale?, vararg args: Any?): String = mettreEnForme(locale ?: Locale.US, this, args)
fun String.Companion.format(format: String, vararg args: Any?): String = mettreEnForme(Locale.getDefault(), format, args)
fun String.Companion.format(locale: Locale?, format: String, vararg args: Any?): String = mettreEnForme(locale ?: Locale.US, format, args)

private val MODELE = Regex("""%([-,+0 #]*)(\d+)?(?:\.(\d+))?([a-zA-Z%])""")

/** Les formes dont se sert l'appli : %d, %s, %f, %x, avec largeur, zéros devant, séparateur de milliers et décimales. */
private fun mettreEnForme(locale: Locale, modele: String, args: Array<out Any?>): String {
    var i = 0
    return MODELE.replace(modele) { m ->
        val (options, largeur, decimales, genre) = m.destructured
        if (genre == "%") return@replace "%"
        val a = args.getOrNull(i++)
        val brut = when (genre) {
            "d" -> {
                val n = (a as? Number)?.toLong() ?: 0L
                val chiffres = abs(n).toString().let { if (',' in options) milliers(it, locale) else it }
                (if (n < 0) "-" else if ('+' in options) "+" else "") + chiffres
            }
            "f" -> decimal((a as? Number)?.toDouble() ?: 0.0, decimales.toIntOrNull() ?: 6, locale, ',' in options)
            "x" -> (a as? Number)?.toLong()?.toString(16).orEmpty()
            "X" -> (a as? Number)?.toLong()?.toString(16).orEmpty().uppercase()
            else -> a.toString()
        }
        val l = largeur.toIntOrNull() ?: 0
        when {
            brut.length >= l -> brut
            '-' in options -> brut.padEnd(l)
            '0' in options && brut.startsWith("-") -> "-" + brut.drop(1).padStart(l - 1, '0')
            '0' in options -> brut.padStart(l, '0')
            else -> brut.padStart(l)
        }
    }
}

private fun milliers(chiffres: String, locale: Locale): String =
    chiffres.reversed().chunked(3).joinToString(if (locale.francais) "\u202F" else ",") { it }.reversed()

private fun decimal(x: Double, decimales: Int, locale: Locale, groupes: Boolean): String {
    if (x.isNaN() || x.isInfinite()) return x.toString()
    var facteur = 1L
    repeat(decimales) { facteur *= 10 }
    val arrondi = floor(abs(x) * facteur + 0.5).toLong()
    val entier = (arrondi / facteur).toString().let { if (groupes) milliers(it, locale) else it }
    val reste = if (decimales == 0) "" else (if (locale.francais) "," else ".") + (arrondi % facteur).toString().padStart(decimales, '0')
    return (if (x < 0 && arrondi != 0L) "-" else "") + entier + reste
}
