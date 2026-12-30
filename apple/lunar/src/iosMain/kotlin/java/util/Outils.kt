@file:OptIn(ExperimentalNativeApi::class)

package java.util

import java.lang.System
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.identityHashCode
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.languageCode

/** Langue des nombres et des dates. */
class Locale private constructor(private val langue: String) {
    internal val francais: Boolean get() = langue == "fr"
    override fun toString() = langue

    companion object {
        val FRANCE = Locale("fr")
        val FRENCH = FRANCE
        val US = Locale("en")
        val ENGLISH = US
        val ROOT = US
        private val ici by lazy { if (NSLocale.currentLocale.languageCode == "fr") FRANCE else US }
        fun getDefault(): Locale = ici
    }
}

class Date(val time: Long = System.currentTimeMillis())

/** Date dont on change les morceaux un à un. */
class Calendar private constructor(private var jour: LocalDate, private val h: IntArray) {
    fun set(champ: Int, valeur: Int) { h[champ] = valeur }

    fun add(champ: Int, n: Int) {
        if (champ == DAY_OF_MONTH) jour = jour.plusDays(n.toLong()) else throw IllegalArgumentException("champ $champ")
    }

    val timeInMillis: Long
        get() = jour.atStartOfDay(ZoneId.systemDefault()).withHour(h[HOUR_OF_DAY]).withMinute(h[MINUTE]).withSecond(h[SECOND]).toInstant().toEpochMilli() + h[MILLISECOND]

    companion object {
        const val HOUR_OF_DAY = 0
        const val MINUTE = 1
        const val SECOND = 2
        const val MILLISECOND = 3
        const val DAY_OF_MONTH = 4

        fun getInstance(): Calendar = Instant.now().atZone(ZoneId.systemDefault()).let { Calendar(it.toLocalDate(), intArrayOf(it.hour, it.minute, it.second, 0)) }
    }
}

/** Carte où deux clés ne sont les mêmes que s'il s'agit du même objet. */
class IdentityHashMap<K : Any, V> {
    private class Cle(val objet: Any) {
        private val h = objet.identityHashCode()
        override fun equals(other: Any?) = other is Cle && other.objet === objet
        override fun hashCode() = h
    }

    private val m = HashMap<Cle, V>()
    operator fun get(k: K): V? = m[Cle(k)]
    operator fun set(k: K, v: V) { m[Cle(k)] = v }
    fun remove(k: K): V? = m.remove(Cle(k))
    fun containsKey(k: K): Boolean = m.containsKey(Cle(k))
    fun clear() = m.clear()
    val size: Int get() = m.size
}
