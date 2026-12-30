package java.text

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.decomposedStringWithCompatibilityMapping
import platform.Foundation.precomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCompatibilityMapping

class SimpleDateFormat(modele: String, locale: Locale = Locale.FRANCE) {
    private val f = DateTimeFormatter.ofPattern(modele, locale)
    fun format(d: Date): String = f.format(Instant.ofEpochMilli(d.time).atZone(ZoneId.systemDefault()))
}

/** Sépare les lettres de leurs accents, pour les comparer sans eux. */
object Normalizer {
    enum class Form { NFC, NFD, NFKC, NFKD }

    @Suppress("CAST_NEVER_SUCCEEDS")
    fun normalize(texte: CharSequence, forme: Form): String {
        val s = texte.toString()
        if (s.all { it.code < 128 }) return s // rien à faire : le cas de presque tous les titres
        val n = s as NSString
        return when (forme) {
            Form.NFC -> n.precomposedStringWithCanonicalMapping
            Form.NFD -> n.decomposedStringWithCanonicalMapping
            Form.NFKC -> n.precomposedStringWithCompatibilityMapping
            Form.NFKD -> n.decomposedStringWithCompatibilityMapping
        }
    }
}
