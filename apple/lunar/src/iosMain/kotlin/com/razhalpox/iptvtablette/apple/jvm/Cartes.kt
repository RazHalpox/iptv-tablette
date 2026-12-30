package com.razhalpox.iptvtablette.apple.jvm

/** Carte dont les clés restent dans l'ordre. */
class SortedMap<K : Comparable<K>, V> : AbstractMutableMap<K, V>() {
    private class Entree<K, V>(override val key: K, override var value: V) : MutableMap.MutableEntry<K, V> {
        override fun setValue(newValue: V): V = value.also { value = newValue }
        override fun equals(other: Any?) = other is Map.Entry<*, *> && other.key == key && other.value == value
        override fun hashCode() = key.hashCode() xor value.hashCode()
        override fun toString() = "$key=$value"
    }

    private val liste = ArrayList<Entree<K, V>>()
    private fun place(k: K) = liste.binarySearchBy(k) { it.key }

    override fun get(key: K): V? = place(key).let { if (it >= 0) liste[it].value else null }
    override fun containsKey(key: K): Boolean = place(key) >= 0

    override fun put(key: K, value: V): V? {
        val i = place(key)
        if (i >= 0) return liste[i].setValue(value)
        liste.add(-i - 1, Entree(key, value))
        return null
    }

    override fun remove(key: K): V? = place(key).let { if (it >= 0) liste.removeAt(it).value else null }
    override fun clear() = liste.clear()

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> = object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
        override val size: Int get() = liste.size
        override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = put(element.key, element.value) == null
        @Suppress("UNCHECKED_CAST")
        override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> = liste.iterator() as MutableIterator<MutableMap.MutableEntry<K, V>>
    }

    fun firstKey(): K = liste.first().key
    fun lastKey(): K = liste.last().key
}

fun <K : Comparable<K>, V> sortedMapOf(vararg paires: Pair<K, V>): SortedMap<K, V> = SortedMap<K, V>().apply { putAll(paires) }
fun <K : Comparable<K>, V> Map<K, V>.toSortedMap(): SortedMap<K, V> = SortedMap<K, V>().also { it.putAll(this) }

fun <K, V> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? = this[key] ?: run { put(key, value); null }
