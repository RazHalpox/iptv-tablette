@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)

package java.lang

import com.razhalpox.iptvtablette.apple.Verrou
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.identityHashCode
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCondition
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSThread
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.timeIntervalSince1970

/*
 * Ce dossier « java » n'est pas Java : ce sont les quelques fonctions de Java dont se sert Lunar TV, réécrites pour
 * l'iPhone et l'iPad sous le même nom. Le code de l'appli Android se compile ainsi sans être recopié ni modifié.
 */
object System {
    fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
    fun nanoTime(): Long = (NSProcessInfo.processInfo.systemUptime * 1e9).toLong()
    fun identityHashCode(o: Any?): Int = o.identityHashCode()
}

class Runtime private constructor() {
    /** Mémoire qu'une appli peut prendre sans être fermée par le système : à peu près le tiers de celle de l'appareil. */
    fun maxMemory(): Long = (NSProcessInfo.processInfo.physicalMemory / 3u).toLong()

    companion object {
        private val ici = Runtime()
        fun getRuntime() = ici
    }
}

fun interface Runnable {
    fun run()
}

/** Fil d'exécution, pour un travail en dehors de l'écran. */
class Thread(private val travail: Runnable, private val nom: String = "") {
    private val attente = NSCondition()
    @Volatile private var fini = false

    fun start() {
        val fil = NSThread {
            try {
                travail.run()
            } finally {
                attente.lock()
                fini = true
                attente.broadcast()
                attente.unlock()
            }
        }
        fil.name = nom
        fil.stackSize = 1024uL * 1024uL
        fil.start()
    }

    fun join(millis: Long = 60_000) {
        attente.lock()
        val limite = NSDate.dateWithTimeIntervalSinceNow(millis / 1000.0)
        while (!fini) if (!attente.waitUntilDate(limite)) break
        attente.unlock()
    }

    companion object {
        fun sleep(millis: Long) = NSThread.sleepForTimeInterval(millis / 1000.0)
    }
}

object Character {
    /** Espace au sens d'Unicode (espace insécable compris). */
    fun isSpaceChar(c: Char): Boolean = when (c.category) {
        CharCategory.SPACE_SEPARATOR, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR -> true
        else -> false
    }
}

/** Nombre partagé entre plusieurs fils. */
internal class Compteur(private var v: Long = 0) {
    private val verrou = Verrou()
    fun ajouter(n: Long): Long = verrou.tenir { v += n; v }
}
