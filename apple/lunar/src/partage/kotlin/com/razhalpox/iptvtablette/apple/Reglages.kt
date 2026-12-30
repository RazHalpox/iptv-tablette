package com.razhalpox.iptvtablette.apple

import android.content.SharedPreferences
import java.io.File
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Réglages, favoris, reprises… : un petit fichier par sujet, gardé en mémoire et réécrit peu après chaque changement.
 * Chaque valeur y est notée avec son type, comme dans une sauvegarde de l'appli.
 */
class Reglages private constructor(private val fichier: File) : SharedPreferences {
    private val verrou = Verrou()
    @Volatile private var valeurs: Map<String, Any> = lire()
    @Volatile private var enAttente = false

    override val all: Map<String, Any?> get() = valeurs
    override fun getString(key: String, defValue: String?): String? = valeurs[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = valeurs[key] as? Set<String> ?: defValues
    override fun getInt(key: String, defValue: Int): Int = valeurs[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = valeurs[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = valeurs[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = valeurs[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = key in valeurs
    override fun edit(): SharedPreferences.Editor = Changement()

    private inner class Changement : SharedPreferences.Editor {
        private val nouveau = LinkedHashMap<String, Any?>() // null : à enlever
        private var vider = false

        private fun mettre(k: String, v: Any?) = apply { nouveau[k] = v }
        override fun putString(key: String, value: String?) = mettre(key, value)
        override fun putStringSet(key: String, values: Set<String>?) = mettre(key, values?.toSet())
        override fun putInt(key: String, value: Int) = mettre(key, value)
        override fun putLong(key: String, value: Long) = mettre(key, value)
        override fun putFloat(key: String, value: Float) = mettre(key, value)
        override fun putBoolean(key: String, value: Boolean) = mettre(key, value)
        override fun remove(key: String) = mettre(key, null)
        override fun clear(): SharedPreferences.Editor { vider = true; return this }

        private fun appliquer() = verrou.tenir {
            val m = if (vider) HashMap() else HashMap(valeurs)
            for ((k, v) in nouveau) if (v == null) m.remove(k) else m[k] = v
            valeurs = m
        }

        override fun commit(): Boolean {
            appliquer()
            return ecrire()
        }

        override fun apply() {
            appliquer()
            if (enAttente) return
            enAttente = true
            fond.launch {
                delay(250) // plusieurs changements à la suite : une seule écriture
                ecrire()
            }
        }
    }

    private fun ecrire(): Boolean = verrou.tenir {
        enAttente = false
        val o = JSONObject()
        for ((k, v) in valeurs) {
            val a = JSONArray()
            when (v) {
                is String -> a.put("s").put(v)
                is Boolean -> a.put("b").put(v)
                is Int -> a.put("i").put(v)
                is Long -> a.put("l").put(v)
                is Float -> a.put("f").put(v.toDouble())
                is Set<*> -> a.put("e").put(JSONArray(v))
            }
            o.put(k, a)
        }
        val tmp = File(fichier.path + ".part")
        try {
            fichier.parentFile?.mkdirs()
            tmp.writeText(o.toString())
            if (!tmp.renameTo(fichier)) {
                fichier.delete()
                tmp.renameTo(fichier)
            }
            true
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }

    private fun lire(): Map<String, Any> {
        val m = HashMap<String, Any>()
        try {
            if (!fichier.exists()) return m
            val o = JSONObject(fichier.readText())
            for (k in o.keys()) {
                val a = o.optJSONArray(k) ?: continue
                when (a.optString(0)) {
                    "s" -> m[k] = a.optString(1)
                    "b" -> m[k] = a.optBoolean(1)
                    "i" -> m[k] = a.optInt(1)
                    "l" -> m[k] = a.optLong(1)
                    "f" -> m[k] = a.optDouble(1).toFloat()
                    "e" -> m[k] = a.optJSONArray(1)?.let { l -> (0 until l.length()).mapTo(LinkedHashSet()) { l.optString(it) } }.orEmpty()
                }
            }
        } catch (_: Exception) {
            // fichier abîmé : réglages de départ
        }
        return m
    }

    companion object {
        private val fond = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val ouverts = HashMap<String, Reglages>()
        private val garde = Verrou()

        fun ouvrir(nom: String): Reglages = garde.tenir { ouverts.getOrPut(nom) { Reglages(File(File(Plateforme.donnees, "reglages"), "$nom.json")) } }

        /** Écrit tout de suite ce qui attendait (l'appli se ferme ou passe en arrière-plan). */
        fun toutEcrire() = garde.tenir { ouverts.values.toList() }.forEach { if (it.enAttente) it.ecrire() }
    }
}
