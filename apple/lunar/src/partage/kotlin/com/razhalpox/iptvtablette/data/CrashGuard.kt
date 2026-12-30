package com.razhalpox.iptvtablette.data

import android.content.Context
import com.razhalpox.iptvtablette.apple.DEUX_MOTEURS
import com.razhalpox.iptvtablette.apple.Plateforme
import java.io.File

/**
 * Garde-fous contre les plantages : une erreur de l'appli est écrite dans un fichier et affichée au lancement suivant, et
 * on sait quelle chaîne VLC était en train de lire s'il a fait fermer l'appli.
 */
object CrashGuard {
    private const val FILE = "dernier_plantage.txt"
    private const val PREFS = "garde_fous"
    private const val KEY_VLC = "vlc_en_cours"

    fun install(context: Context) = Plateforme.surveillerErreurs { texte ->
        try {
            File(context.filesDir, FILE).writeText("${Plateforme.modele} · ${Plateforme.systeme}\n" + texte.lineSequence().take(40).joinToString("\n"))
        } catch (_: Exception) {
        }
    }

    fun vlcStart(context: Context, key: String, name: String) {
        if (DEUX_MOTEURS) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_VLC, "$key\t$name").commit()
    }

    fun vlcStop(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (sp.contains(KEY_VLC)) sp.edit().remove(KEY_VLC).commit()
    }

    class Report(val errorText: String?, val vlcChannelKey: String?, val vlcChannelName: String?)

    /** Ce qui s'est mal passé lors de la dernière utilisation (puis on efface). Null si rien. */
    fun takeReport(context: Context): Report? {
        val f = File(context.filesDir, FILE)
        val err = try { if (f.exists()) f.readText().also { f.delete() } else null } catch (_: Exception) { null }
        val vlc = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VLC, null)
        vlcStop(context)
        if (err == null && vlc == null) return null
        return Report(err?.ifBlank { null }, vlc?.substringBefore('\t'), vlc?.substringAfter('\t', ""))
    }
}
