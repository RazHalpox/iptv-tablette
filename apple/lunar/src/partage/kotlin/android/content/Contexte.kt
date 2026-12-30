package android.content

import android.content.pm.PackageManager
import android.content.res.Resources
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import com.razhalpox.iptvtablette.apple.Fichiers
import com.razhalpox.iptvtablette.apple.Plateforme
import com.razhalpox.iptvtablette.apple.Reglages
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/*
 * Ce dossier « android » n'est pas Android : ce sont les quelques fonctions d'Android dont se sert Lunar TV, réécrites
 * pour Mac, iPhone et iPad sous le même nom. Le code de l'appli Android se compile ainsi sans être recopié ni modifié.
 */
open class Context {
    open val applicationContext: Context get() = this
    val packageName = "com.razhalpox.lunartv"
    val packageManager = PackageManager()
    val resources = Resources()
    val contentResolver = ContentResolver()

    /** Réglages, favoris et playlists. */
    val filesDir: File get() = Plateforme.donnees
    val cacheDir: File get() = Plateforme.cache
    fun getExternalFilesDir(@Suppress("UNUSED_PARAMETER") type: String?): File? = null

    fun getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int): SharedPreferences = Reglages.ouvrir(name)

    fun getSystemService(name: String): Any? = when (name) {
        AUDIO_SERVICE -> AudioManager()
        CONNECTIVITY_SERVICE -> ConnectivityManager()
        else -> null
    }

    companion object {
        const val MODE_PRIVATE = 0
        const val AUDIO_SERVICE = "audio"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val UI_MODE_SERVICE = "uimode"
    }
}

open class ContextWrapper(val baseContext: Context?) : Context()

/** Fichiers choisis par l'utilisateur (sauvegarde des réglages). */
class ContentResolver {
    fun openOutputStream(uri: Uri, @Suppress("UNUSED_PARAMETER") mode: String): OutputStream? = Fichiers.ecrire(uri)
    fun openInputStream(uri: Uri): InputStream? = Fichiers.lire(uri)
}

interface SharedPreferences {
    val all: Map<String, Any?>
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}
