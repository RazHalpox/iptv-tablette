package com.razhalpox.iptvtablette.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sauvegarde de tout ce que l'appli retient : playlists, favoris, « vus », historique, groupes, tri, reprises et réglages.
 * Elle contient les identifiants des playlists : elle ne va que là où l'utilisateur l'envoie.
 */
object Backup {
    private const val APP = "Lunar TV"
    private val FILES = listOf("reglages", "reprises", "vus", "historique")

    /** Réglages liés au matériel : ils ne passent pas d'une tablette à un boîtier TV. */
    private val HARDWARE = setOf(
        "touche_guide", "touche_favoris", "autres_touches", "luminosite_lecteur", "desentrelacement", "vlc_materiel", "afr", "tampon",
        "moteur_direct", "moteur_vod", "moteur_par_chaine", "chaines_vlc", "chaines_vlc_bloquees", "opacite_guide", "taille_texte",
        "confirmer_sortie", "image_dans_image", "demarrer_allumage", "demarrer_reveil", "son_logiciel", "image_logicielle", "sortie_son", "decalage_son", "dossier_enregistrements", "autre_lecteur",
    )

    /** Une sauvegarde lue et vérifiée. */
    class Content(internal val root: JSONObject) {
        val date: Long get() = root.optLong("date")
        val playlists: List<PlaylistConfig> = try {
            val a = JSONArray(root.getJSONObject("reglages").getJSONArray("playlists").getString(1))
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { PlaylistConfig.fromObject(it) } }
        } catch (_: Exception) { emptyList() }
        val favorites: Int get() = root.optJSONObject("reglages")?.optJSONArray("favoris")?.optJSONArray(1)?.length() ?: 0
    }

    private fun kind(context: Context) = if (com.razhalpox.iptvtablette.ui.isTvDevice(context)) "tv" else "tactile"

    fun create(context: Context): String {
        val root = JSONObject().put("application", APP).put("format", 1).put("appareil", kind(context)).put("date", System.currentTimeMillis())
        for (f in FILES) {
            val o = JSONObject()
            // Chaque valeur est écrite avec son type : un entier relu comme un texte ferait planter les réglages
            for ((k, v) in context.getSharedPreferences(f, Context.MODE_PRIVATE).all) {
                when (v) {
                    is String -> o.put(k, JSONArray().put("s").put(v))
                    is Boolean -> o.put(k, JSONArray().put("b").put(v))
                    is Int -> o.put(k, JSONArray().put("i").put(v))
                    is Long -> o.put(k, JSONArray().put("l").put(v))
                    is Float -> o.put(k, JSONArray().put("f").put(v.toDouble()))
                    is Set<*> -> o.put(k, JSONArray().put("e").put(JSONArray(v)))
                }
            }
            root.put(f, o)
        }
        return root.toString()
    }

    /** Null si ce n'est pas une sauvegarde de Lunar TV. */
    fun read(text: String): Content? = try {
        JSONObject(text).takeIf { it.optString("application") == APP && it.optJSONObject("reglages") != null }?.let { Content(it) }
    } catch (_: Exception) {
        null
    }

    /** Remplace tout ce que l'appli retient sur cet appareil. L'appli doit être relancée ensuite. */
    fun restore(context: Context, content: Content) {
        val sameKind = content.root.optString("appareil") == kind(context)
        for (f in FILES) {
            val from = content.root.optJSONObject(f) ?: continue
            val sp = context.getSharedPreferences(f, Context.MODE_PRIVATE)
            val kept = if (sameKind) emptyMap() else sp.all.filterKeys { it in HARDWARE }
            val e = sp.edit().clear()
            from.keys().forEach { k -> if (sameKind || k !in HARDWARE) from.optJSONArray(k)?.let { put(e, k, it) } }
            for ((k, v) in kept) when (v) {
                is String -> e.putString(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Float -> e.putFloat(k, v)
                is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
            }
            e.commit()
        }
    }

    private fun put(e: SharedPreferences.Editor, key: String, v: JSONArray) {
        when (v.optString(0)) {
            "s" -> e.putString(key, v.optString(1))
            "b" -> e.putBoolean(key, v.optBoolean(1))
            "i" -> e.putInt(key, v.optInt(1))
            "l" -> e.putLong(key, v.optLong(1))
            "f" -> e.putFloat(key, v.optDouble(1).toFloat())
            "e" -> v.optJSONArray(1)?.let { a -> e.putStringSet(key, (0 until a.length()).map { a.optString(it) }.toSet()) }
        }
    }
}
