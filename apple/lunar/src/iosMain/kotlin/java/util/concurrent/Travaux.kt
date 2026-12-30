package java.util.concurrent

import com.razhalpox.iptvtablette.apple.Verrou
import java.lang.Runnable
import kotlin.concurrent.Volatile
import platform.Foundation.NSCondition
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow

enum class TimeUnit(internal val ms: Double) {
    MILLISECONDS(1.0), SECONDS(1000.0), MINUTES(60_000.0), HOURS(3_600_000.0);

    fun toMillis(n: Long): Long = (n * ms).toLong()
}

class TimeoutException(message: String? = null) : Exception(message)
class ExecutionException(cause: Throwable) : Exception(cause.message, cause)

/** Travail fait par un autre fil, et son résultat. */
class FutureTask<T>(private val travail: () -> T) : Runnable {
    private val attente = NSCondition()
    @Volatile private var resultat: Result<T>? = null
    val isDone: Boolean get() = resultat != null

    override fun run() {
        val r = runCatching(travail)
        attente.lock()
        resultat = r
        attente.broadcast()
        attente.unlock()
    }

    private fun rendre(r: Result<T>): T = r.getOrElse { throw ExecutionException(it) }

    fun get(): T {
        attente.lock()
        while (resultat == null) attente.wait()
        attente.unlock()
        return rendre(resultat!!)
    }

    fun get(n: Long, unite: TimeUnit): T {
        attente.lock()
        val limite = NSDate.dateWithTimeIntervalSinceNow(unite.toMillis(n) / 1000.0)
        while (resultat == null) if (!attente.waitUntilDate(limite)) break
        attente.unlock()
        return rendre(resultat ?: throw TimeoutException())
    }
}

/** Carte lue et modifiée par plusieurs fils à la fois. Ses listes ([keys], [values], [entries]) sont des copies. */
class ConcurrentHashMap<K, V> : MutableMap<K, V> {
    private val m = HashMap<K, V>()
    private val verrou = Verrou()

    override val size: Int get() = verrou.tenir { m.size }
    override fun isEmpty(): Boolean = size == 0
    override fun get(key: K): V? = verrou.tenir { m[key] }
    override fun containsKey(key: K): Boolean = verrou.tenir { m.containsKey(key) }
    override fun containsValue(value: V): Boolean = verrou.tenir { m.containsValue(value) }
    override fun put(key: K, value: V): V? = verrou.tenir { m.put(key, value) }
    override fun putAll(from: Map<out K, V>) = verrou.tenir { m.putAll(from) }
    override fun remove(key: K): V? = verrou.tenir { m.remove(key) }
    override fun clear() = verrou.tenir { m.clear() }
    fun putIfAbsent(key: K, value: V): V? = verrou.tenir { m[key] ?: run { m[key] = value; null } }

    override val keys: MutableSet<K> get() = verrou.tenir { LinkedHashSet(m.keys) }
    override val values: MutableCollection<V> get() = verrou.tenir { ArrayList(m.values) }
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> get() = verrou.tenir { HashMap(m).entries }
}
