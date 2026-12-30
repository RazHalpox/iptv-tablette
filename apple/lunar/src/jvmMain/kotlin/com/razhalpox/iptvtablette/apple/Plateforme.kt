package com.razhalpox.iptvtablette.apple

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import coil3.network.NetworkFetcher
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.razhalpox.iptvtablette.data.DEFAULT_USER_AGENT
import com.razhalpox.iptvtablette.data.Net
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.Dispatcher
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Window
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.NetworkInterface
import java.net.URI
import java.util.concurrent.locks.ReentrantLock
import javax.swing.SwingUtilities
import kotlin.concurrent.withLock

/** Un seul lecteur vidéo sur ordinateur : VLC. */
const val DEUX_MOTEURS = false
const val ENREGISTREMENTS = true

/** Une seule tâche à la fois dans [tenir]. */
class Verrou {
    private val v = ReentrantLock()
    fun <T> tenir(f: () -> T): T = v.withLock(f)
}

private val systemeNom = System.getProperty("os.name").orEmpty()
val SUR_MAC = systemeNom.startsWith("Mac")
val SUR_WINDOWS = systemeNom.startsWith("Windows")

/** Ce qui dépend de l'ordinateur. */
object Plateforme {
    private val maison = File(System.getProperty("user.home"))

    /** LUNAR_DOSSIER : dossier à part, pour les essais. */
    val donnees: File = (
        System.getenv("LUNAR_DOSSIER")?.let { File(it) } ?: when {
            SUR_MAC -> File(maison, "Library/Application Support/Lunar TV")
            SUR_WINDOWS -> File(System.getenv("LOCALAPPDATA") ?: maison.path, "Lunar TV")
            else -> File(maison, ".local/share/lunar-tv")
        }
        ).apply { mkdirs() }
    val cache: File = File(donnees, "cache-images").apply { mkdirs() }

    val modele: String get() = if (SUR_MAC) "Mac" else "Ordinateur"
    val systeme: String get() = (if (SUR_MAC) "macOS" else systemeNom) + " " + System.getProperty("os.version")

    /** Fichier d'installation publié pour cet ordinateur. */
    val fichierInstallation: String get() = if (SUR_WINDOWS) ".msi" else ".dmg"

    fun ressource(nom: String): ByteArray = Plateforme::class.java.getResourceAsStream("/$nom")?.use { it.readBytes() } ?: error("ressource absente : $nom")

    // ---------- Fenêtre ----------

    /** Fenêtre de l'appli, une fois ouverte. */
    var fenetre: Window? = null
    var etat: WindowState? = null
    var fermer: () -> Unit = {}

    /** Avant l'ouverture de la fenêtre : une taille de tablette, la mise en page de l'ordinateur. */
    fun ecran(): Configuration = fenetre?.takeIf { it.width > 0 }?.let { Configuration(maxOf(it.width, 700), maxOf(it.height, 700)) } ?: Configuration(1280, 800)

    val pleinEcranPossible: Boolean get() = etat != null
    fun pleinEcran() {
        val e = etat ?: return
        e.placement = if (e.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
    }

    /** Vrai si l'on vient de quitter le plein écran. */
    fun quitterPleinEcran(): Boolean {
        val e = etat ?: return false
        if (e.placement != WindowPlacement.Fullscreen) return false
        e.placement = WindowPlacement.Floating
        return true
    }

    fun quitter() = SwingUtilities.invokeLater { fermer() }
    fun relancer() = SwingUtilities.invokeLater { Appli.generation++ }

    val petiteFenetre: Boolean get() = false
    fun entrerPetiteFenetre(): Boolean = false

    // ---------- Écran ----------

    fun luminosite(): Float = 0.5f
    fun reglerLuminosite(@Suppress("UNUSED_PARAMETER") v: Float) = Unit
    fun filEnArrierePlan() { Thread.currentThread().priority = Thread.MIN_PRIORITY }

    /** Fils pour lire des fichiers et attendre le réseau. */
    val enFond: CoroutineDispatcher get() = Dispatchers.IO

    /** Empêche le Mac de s'endormir, et son écran de s'éteindre si [ecran] est vrai, jusqu'à l'arrêt du programme renvoyé. */
    fun garderAllume(ecran: Boolean): Process? = if (!SUR_MAC) null else try {
        ProcessBuilder(listOfNotNull("/usr/bin/caffeinate", "-d".takeIf { ecran }, "-i", "-w", ProcessHandle.current().pid().toString())).start()
    } catch (_: Exception) {
        null
    }

    // ---------- Autres applis ----------

    fun ouvrirLien(url: String) {
        try {
            Desktop.getDesktop().browse(URI(url))
        } catch (_: Exception) {
            try { ProcessBuilder(if (SUR_MAC) "open" else "xdg-open", url).start() } catch (_: Exception) { }
        }
    }

    /** Ouvre la vidéo dans VLC ou IINA. Renvoie un message si aucun des deux n'est installé. */
    fun ouvrirAilleurs(url: String, @Suppress("UNUSED_PARAMETER") titre: String): String? {
        if (SUR_MAC) {
            for (appli in listOf("VLC", "IINA")) {
                val ici = listOf(File("/Applications/$appli.app"), File(maison, "Applications/$appli.app")).firstOrNull { it.exists() } ?: continue
                return try {
                    ProcessBuilder("/usr/bin/open", "-a", ici.path, url).start()
                    null
                } catch (_: Exception) {
                    "Impossible d'ouvrir $appli."
                }
            }
        }
        return "Aucun autre lecteur vidéo trouvé : installe VLC ou IINA."
    }

    fun installer(fichier: File): Boolean = try {
        Desktop.getDesktop().open(fichier)
        true
    } catch (_: Exception) {
        false
    }

    // ---------- Réseau, enregistrements, rappels ----------

    fun enLigne(): Boolean = try {
        NetworkInterface.getNetworkInterfaces().asSequence().any { it.isUp && !it.isLoopback && !it.isPointToPoint && it.inetAddresses.hasMoreElements() }
    } catch (_: Exception) {
        true
    }

    /** Où ranger les enregistrements : dossier des vidéos, puis les disques branchés. */
    fun dossiersEnregistrements(): List<Pair<File, String>> {
        val films = File(maison, if (SUR_MAC) "Movies" else "Videos")
        val disques = if (!SUR_MAC) emptyList() else File("/Volumes").listFiles().orEmpty()
            .filter { it.isDirectory && it.canWrite() && it.canonicalPath != "/" }
            .map { File(it, "Lunar TV") to it.name }
        return listOf(File(films, "Lunar TV") to (if (SUR_MAC) "Dossier Films" else "Dossier Vidéos")) + disques
    }

    fun demanderNotifications() = Unit
    fun annoncer(@Suppress("UNUSED_PARAMETER") action: String, @Suppress("UNUSED_PARAMETER") id: String, @Suppress("UNUSED_PARAMETER") heure: Long) = Unit
    fun nePlusAnnoncer(@Suppress("UNUSED_PARAMETER") action: String, @Suppress("UNUSED_PARAMETER") id: String) = Unit

    fun surveillerErreurs(noter: (String) -> Unit) {
        val avant = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { fil, erreur ->
            noter(erreur.stackTraceToString())
            avant?.uncaughtException(fil, erreur) ?: erreur.printStackTrace()
        }
    }
}

/** Fenêtres « Ouvrir » et « Enregistrer » du système. */
object Fichiers {
    private fun demander(titre: String, mode: Int, nom: String?, suite: (Uri?) -> Unit) = SwingUtilities.invokeLater {
        val d = FileDialog(Plateforme.fenetre as? Frame, titre, mode)
        if (nom != null) d.file = nom
        d.isVisible = true
        val f = d.file
        suite(if (f == null) null else Uri.fromFile(File(d.directory, f)))
    }

    fun enregistrerSous(nom: String, suite: (Uri?) -> Unit) = demander("Enregistrer la sauvegarde", FileDialog.SAVE, nom, suite)
    fun choisir(suite: (Uri?) -> Unit) = demander("Choisir une sauvegarde", FileDialog.LOAD, null, suite)
    fun ecrire(uri: Uri): OutputStream? = uri.chemin?.let { File(it).outputStream() }
    fun lire(uri: Uri): InputStream? = uri.chemin?.let { File(it).inputStream() }
}

/** Lecteur et multi-écrans : l'écran ne s'éteint pas. */
@Composable
fun EcranVideo() {
    DisposableEffect(Unit) {
        val veille = Plateforme.garderAllume(ecran = true)
        onDispose { veille?.destroy() }
    }
}

/** Téléchargement des images : jusqu'à 16 à la fois par serveur. */
fun chargeurReseau(): NetworkFetcher.Factory {
    val file = Dispatcher().apply { maxRequests = 48; maxRequestsPerHost = 16 }
    val client = Net.client.newBuilder().dispatcher(file).addInterceptor { c ->
        val r = c.request()
        c.proceed(if (r.header("User-Agent") == null) r.newBuilder().header("User-Agent", DEFAULT_USER_AGENT).build() else r)
    }.build()
    return OkHttpNetworkFetcherFactory(callFactory = { client })
}
