package com.razhalpox.iptvtablette.data

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Garde-fous contre les plantages :
 *  - une erreur de l'appli est écrite dans un fichier, et affichée au lancement suivant ;
 *  - VLC laisse une trace pendant qu'il démarre une chaîne : si l'appli se ferme brutalement
 *    (plantage de VLC lui-même, qu'on ne peut pas intercepter), on sait quelle chaîne l'a provoqué.
 */
object CrashGuard {
    private const val FILE = "dernier_plantage.txt"
    private const val PREFS = "garde_fous"
    private const val KEY_VLC = "vlc_en_cours"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val text = buildString {
                    appendLine(SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(Date()))
                    appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · ${Build.SUPPORTED_ABIS.firstOrNull()}")
                    appendLine(error.stackTraceToString().lineSequence().take(40).joinToString("\n"))
                }
                File(app.filesDir, FILE).writeText(text)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** VLC commence à lire cette chaîne. */
    fun vlcStart(context: Context, key: String, name: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_VLC, "$key\t$name").commit()
    }

    /** VLC lit sans problème, ou s'est arrêté normalement. */
    fun vlcStop(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_VLC).commit()
    }

    class Report(val errorText: String?, val vlcChannelKey: String?, val vlcChannelName: String?)

    /** Ce qui s'est mal passé lors de la dernière utilisation (puis on efface). Null si rien. */
    fun takeReport(context: Context): Report? {
        val f = File(context.filesDir, FILE)
        val err = try { if (f.exists()) f.readText().also { f.delete() } else null } catch (_: Exception) { null }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val vlc = sp.getString(KEY_VLC, null)
        if (vlc != null) sp.edit().remove(KEY_VLC).commit()
        if (err == null && vlc == null) return null
        return Report(err, vlc?.substringBefore('\t'), vlc?.substringAfter('\t', ""))
    }
}
