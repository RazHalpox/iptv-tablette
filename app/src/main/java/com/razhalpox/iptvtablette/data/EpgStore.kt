package com.razhalpox.iptvtablette.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Copie compacte du guide TV déjà décodé, limitée aux chaînes affichées. Le fichier XMLTV du fournisseur
 * fait souvent plusieurs centaines de Mo (toutes les chaînes du monde) : le relire à chaque démarrage
 * occupait le processeur longtemps, surtout sur le boîtier TV. Cette copie se relit en un instant.
 */
object EpgStore {
    private const val MAGIC = 0x4E58_4501 // « NXE » + version 1
    private const val MAX_AGE = 12 * 3600_000L

    /** Le guide enregistré, s'il vient du même fichier XMLTV, pour les mêmes chaînes, et a moins de 12 h. */
    fun readIfFresh(file: File, xmlTime: Long, signature: Int): Map<String, List<Programme>>? =
        read(file) { time, sig, made -> time == xmlTime && sig == signature && System.currentTimeMillis() - made <= MAX_AGE }

    /** Le guide enregistré, même ancien : il sert en attendant le nouveau. */
    fun read(file: File): Map<String, List<Programme>>? = read(file) { _, _, _ -> true }

    private inline fun read(file: File, accept: (xmlTime: Long, signature: Int, made: Long) -> Boolean): Map<String, List<Programme>>? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            Chrono.step("guide lu") { DataInputStream(BufferedInputStream(FileInputStream(file), 256 * 1024)).use { i ->
                if (i.readInt() != MAGIC) return null
                if (!accept(i.readLong(), i.readInt(), i.readLong())) return null
                val n = i.readInt()
                val map = HashMap<String, List<Programme>>(n * 2)
                repeat(n) {
                    val key = i.readUTF()
                    val c = i.readInt()
                    val list = ArrayList<Programme>(c)
                    repeat(c) { list.add(Programme(i.readLong(), i.readLong(), i.readUTF(), i.readUTF())) }
                    map[key] = list
                }
                map
            } }
        } catch (e: Exception) {
            null
        }
    }

    fun write(file: File, xmlTime: Long, signature: Int, epg: Map<String, List<Programme>>) {
        val tmp = File(file.path + ".part")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 256 * 1024)).use { o ->
                o.writeInt(MAGIC)
                o.writeLong(xmlTime)
                o.writeInt(signature)
                o.writeLong(System.currentTimeMillis())
                o.writeInt(epg.size)
                for ((k, list) in epg) {
                    o.writeUTF(k)
                    o.writeInt(list.size)
                    for (p in list) {
                        o.writeLong(p.start); o.writeLong(p.stop)
                        o.writeUTF(p.title.take(400)); o.writeUTF(p.desc.take(4000))
                    }
                }
            }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            tmp.delete()
        }
    }
}
