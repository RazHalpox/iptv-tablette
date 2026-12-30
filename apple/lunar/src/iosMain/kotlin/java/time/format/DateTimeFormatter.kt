package java.time.format

import java.time.ZonedDateTime
import java.util.Locale

/** Date écrite selon un modèle : « HH:mm », « EEE d MMM », « dd/MM/yyyy 'à' HH:mm »… Les noms sont en français. */
class DateTimeFormatter private constructor(private val modele: String) {
    fun format(d: ZonedDateTime): String = buildString {
        var i = 0
        while (i < modele.length) {
            val c = modele[i]
            if (c == '\'') {
                val fin = modele.indexOf('\'', i + 1).let { if (it < 0) modele.length else it }
                append(if (fin == i + 1) "'" else modele.substring(i + 1, fin))
                i = fin + 1
                continue
            }
            var n = 1
            while (i + n < modele.length && modele[i + n] == c) n++
            i += n
            val jour = d.toLocalDate()
            fun nombre(v: Int) { append(v.toString().padStart(n, '0')) }
            when (c) {
                'y', 'u' -> if (n == 2) append((jour.year % 100).toString().padStart(2, '0')) else nombre(jour.year)
                'M', 'L' -> when {
                    n <= 2 -> nombre(jour.monthValue)
                    n == 3 -> append(MOIS_COURTS[jour.monthValue - 1])
                    else -> append(MOIS[jour.monthValue - 1])
                }
                'd' -> nombre(jour.dayOfMonth)
                'E' -> append(if (n <= 3) JOURS[jour.jourSemaine - 1].take(3) + "." else JOURS[jour.jourSemaine - 1])
                'H' -> nombre(d.hour)
                'm' -> nombre(d.minute)
                's' -> nombre(d.second)
                else -> repeat(n) { append(c) }
            }
        }
    }

    companion object {
        fun ofPattern(modele: String, @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.FRANCE) = DateTimeFormatter(modele)

        private val JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
        private val MOIS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
        private val MOIS_COURTS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
    }
}
