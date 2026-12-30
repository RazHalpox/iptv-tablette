package java.lang.ref

import kotlin.concurrent.Volatile
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification

/** Copie gardée en mémoire tant que l'appareil a de la place : elle est oubliée dès qu'il en manque. */
class SoftReference<T : Any>(valeur: T) {
    @Volatile private var v: T? = valeur

    init {
        tous.add(this)
    }

    fun get(): T? = v
    fun clear() { v = null }

    private companion object {
        val tous = Suivies()
    }
}

private class Suivies {
    private val verrou = com.razhalpox.iptvtablette.apple.Verrou()
    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    private var liste = ArrayList<kotlin.native.ref.WeakReference<SoftReference<*>>>()

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidReceiveMemoryWarningNotification, null, NSOperationQueue.mainQueue) { vider() }
    }

    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    fun add(r: SoftReference<*>) = verrou.tenir {
        liste.removeAll { it.get() == null }
        liste.add(kotlin.native.ref.WeakReference(r))
        Unit
    }

    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    private fun vider() = verrou.tenir {
        liste.forEach { it.get()?.clear() }
        liste.clear()
    }
}
