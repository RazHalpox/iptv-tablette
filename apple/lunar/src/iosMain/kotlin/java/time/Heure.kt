package java.time

import java.time.format.DateTimeFormatter
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeZoneWithName

private const val JOUR = 86_400L

/** Fuseau horaire. */
open class ZoneId internal constructor(private val fuseau: NSTimeZone?, private val decalage: Int = 0) {
    /** Avance sur l'heure universelle à cet instant, en secondes (heure d'été comprise). */
    internal fun avance(seconde: Long): Int =
        fuseau?.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(seconde.toDouble()))?.toInt() ?: decalage

    companion object {
        fun systemDefault(): ZoneId = ZoneId(NSTimeZone.localTimeZone)
        fun of(nom: String): ZoneId = ZoneId(NSTimeZone.timeZoneWithName(nom) ?: throw IllegalArgumentException("fuseau inconnu : $nom"))
    }
}

class ZoneOffset private constructor(secondes: Int) : ZoneId(null, secondes) {
    internal val secondes = secondes

    companion object {
        val UTC = ZoneOffset(0)
    }
}

class Instant private constructor(private val ms: Long) {
    fun toEpochMilli(): Long = ms
    fun atZone(zone: ZoneId): ZonedDateTime {
        val s = ms.floorDiv(1000)
        val locale = s + zone.avance(s)
        return ZonedDateTime(LocalDateTime(LocalDate.ofEpochDay(locale.floorDiv(JOUR)), locale.mod(JOUR).toInt(), ms.mod(1000L).toInt()), zone)
    }

    companion object {
        fun now() = Instant(java.lang.System.currentTimeMillis())
        fun ofEpochMilli(ms: Long) = Instant(ms)
    }
}

/** Jour du calendrier. */
class LocalDate private constructor(val year: Int, val monthValue: Int, val dayOfMonth: Int) : Comparable<LocalDate> {
    /** Jours depuis le 1er janvier 1970. */
    fun toEpochDay(): Long {
        val a = (if (monthValue <= 2) year - 1 else year).toLong()
        val siecles = a.floorDiv(400L)
        val an = a - siecles * 400
        val jour = (153 * (monthValue + (if (monthValue > 2) -3 else 9)) + 2) / 5 + dayOfMonth - 1
        return siecles * 146_097 + an * 365 + an / 4 - an / 100 + jour - 719_468
    }

    /** 1 : lundi … 7 : dimanche. */
    internal val jourSemaine: Int get() = (toEpochDay() + 3).mod(7L).toInt() + 1

    fun plusDays(n: Long) = ofEpochDay(toEpochDay() + n)
    fun minusDays(n: Long) = plusDays(-n)
    fun plusMonths(n: Long): LocalDate {
        val m = year * 12L + monthValue - 1 + n
        val a = m.floorDiv(12L).toInt()
        val mois = m.mod(12L).toInt() + 1
        return LocalDate(a, mois, minOf(dayOfMonth, longueur(a, mois)))
    }
    fun minusMonths(n: Long) = plusMonths(-n)
    fun plusYears(n: Long) = plusMonths(12 * n)
    fun minusYears(n: Long) = plusMonths(-12 * n)

    fun atStartOfDay(zone: ZoneId) = ZonedDateTime(LocalDateTime(this, 0, 0), zone)

    override fun compareTo(other: LocalDate) = toEpochDay().compareTo(other.toEpochDay())
    override fun equals(other: Any?) = other is LocalDate && compareTo(other) == 0
    override fun hashCode() = toEpochDay().hashCode()
    override fun toString() = "${year.toString().padStart(4, '0')}-${monthValue.toString().padStart(2, '0')}-${dayOfMonth.toString().padStart(2, '0')}"

    companion object {
        fun now(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.now().atZone(zone).toLocalDate()

        fun of(annee: Int, mois: Int, jour: Int): LocalDate {
            if (mois !in 1..12 || jour !in 1..longueur(annee, mois)) throw IllegalArgumentException("date impossible : $annee-$mois-$jour")
            return LocalDate(annee, mois, jour)
        }

        fun ofEpochDay(n: Long): LocalDate {
            val z = n + 719_468
            val siecles = z.floorDiv(146_097L)
            val j = z - siecles * 146_097
            val an = (j - j / 1460 + j / 36_524 - j / 146_096) / 365
            val reste = (j - (365 * an + an / 4 - an / 100)).toInt()
            val mp = (5 * reste + 2) / 153
            val mois = if (mp < 10) mp + 3 else mp - 9
            return LocalDate((an + siecles * 400 + (if (mois <= 2) 1 else 0)).toInt(), mois, reste - (153 * mp + 2) / 5 + 1)
        }

        private fun longueur(a: Int, m: Int) = when (m) {
            2 -> if (a % 4 == 0 && (a % 100 != 0 || a % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
}

class LocalDateTime internal constructor(private val date: LocalDate, internal val seconde: Int, internal val ms: Int) {
    fun toLocalDate() = date
    val hour: Int get() = seconde / 3600
    val minute: Int get() = seconde % 3600 / 60
    val second: Int get() = seconde % 60

    fun toEpochSecond(decalage: ZoneOffset): Long = date.toEpochDay() * JOUR + seconde - decalage.secondes

    companion object {
        fun of(annee: Int, mois: Int, jour: Int, heure: Int, minute: Int, seconde: Int = 0): LocalDateTime {
            if (heure !in 0..23 || minute !in 0..59 || seconde !in 0..59) throw IllegalArgumentException("heure impossible : $heure:$minute:$seconde")
            return LocalDateTime(LocalDate.of(annee, mois, jour), heure * 3600 + minute * 60 + seconde, 0)
        }
    }
}

/** Date et heure dans un fuseau. */
class ZonedDateTime internal constructor(internal val locale: LocalDateTime, private val zone: ZoneId) {
    val hour: Int get() = locale.hour
    val minute: Int get() = locale.minute
    val second: Int get() = locale.second
    val dayOfMonth: Int get() = locale.toLocalDate().dayOfMonth
    fun toLocalDate() = locale.toLocalDate()

    fun toInstant(): Instant {
        val s = locale.toEpochSecond(ZoneOffset.UTC)
        // L'avance dépend de l'instant cherché : on part de celle de l'heure locale, puis on corrige
        var utc = s - zone.avance(s)
        utc = s - zone.avance(utc)
        return Instant.ofEpochMilli(utc * 1000 + locale.ms)
    }

    // Les jours gardent la même heure au changement d'heure ; les minutes et les heures sont du temps qui passe
    fun plusDays(n: Long) = ZonedDateTime(LocalDateTime(locale.toLocalDate().plusDays(n), locale.seconde, locale.ms), zone)
    fun plusMinutes(n: Long) = Instant.ofEpochMilli(toInstant().toEpochMilli() + n * 60_000).atZone(zone)
    fun plusHours(n: Long) = plusMinutes(n * 60)

    private fun avec(h: Int, m: Int, s: Int, ms: Int) = ZonedDateTime(LocalDateTime(locale.toLocalDate(), h * 3600 + m * 60 + s, ms), zone)
    fun withHour(h: Int) = avec(h, minute, second, locale.ms)
    fun withMinute(m: Int) = avec(hour, m, second, locale.ms)
    fun withSecond(s: Int) = avec(hour, minute, s, locale.ms)
    fun withNano(n: Int) = avec(hour, minute, second, n / 1_000_000)

    fun format(f: DateTimeFormatter): String = f.format(this)
}
