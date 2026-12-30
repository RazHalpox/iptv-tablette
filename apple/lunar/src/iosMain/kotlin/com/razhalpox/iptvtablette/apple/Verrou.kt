package com.razhalpox.iptvtablette.apple

import platform.Foundation.NSRecursiveLock

/** Une seule tâche à la fois dans [tenir]. */
class Verrou {
    private val v = NSRecursiveLock()

    fun <T> tenir(f: () -> T): T {
        v.lock()
        try {
            return f()
        } finally {
            v.unlock()
        }
    }
}
