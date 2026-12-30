package android.net

import com.razhalpox.iptvtablette.apple.Plateforme
import java.io.File

/** Adresse d'un fichier ou d'une page. */
class Uri private constructor(private val adresse: String) {
    /** Valeur d'un paramètre « ?nom=valeur », décodée. */
    fun getQueryParameter(name: String): String? {
        val q = adresse.substringAfter('?', "").substringBefore('#')
        for (p in q.split('&')) if (decode(p.substringBefore('=')) == name) return decode(p.substringAfter('=', ""))
        return null
    }

    /** Chemin du fichier, si c'en est un. */
    val chemin: String? get() = if (adresse.startsWith("file://")) decode(adresse.removePrefix("file://"), plus = false) else null

    override fun toString() = adresse
    override fun equals(other: Any?) = other is Uri && other.adresse == adresse
    override fun hashCode() = adresse.hashCode()

    companion object {
        fun parse(s: String) = Uri(s)

        fun fromFile(f: File): Uri = Uri(
            "file://" + buildString {
                for (b in f.path.encodeToByteArray()) {
                    val c = (b.toInt() and 255).toChar()
                    if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "/-_.~!$&'()*+,;=:@") append(c)
                    else append('%').append((b.toInt() and 255).toString(16).uppercase().padStart(2, '0'))
                }
            },
        )

        private fun decode(s: String, plus: Boolean = true): String {
            if ('%' !in s && (!plus || '+' !in s)) return s
            val out = ArrayList<Byte>(s.length)
            val b = s.encodeToByteArray()
            var i = 0
            while (i < b.size) {
                val c = b[i].toInt().toChar()
                val code = if (c == '%' && i + 2 < b.size) s16(b[i + 1]) * 16 + s16(b[i + 2]) else -1
                if (code >= 0) {
                    out.add(code.toByte())
                    i += 3
                } else {
                    out.add(if (plus && c == '+') ' '.code.toByte() else b[i])
                    i++
                }
            }
            return out.toByteArray().decodeToString()
        }

        private fun s16(b: Byte): Int = b.toInt().toChar().digitToIntOrNull(16) ?: -1000
    }
}

class ConnectivityManager {
    /** Null si l'appareil n'est relié à aucun réseau. */
    val activeNetwork: Any? get() = if (Plateforme.enLigne()) this else null
}
