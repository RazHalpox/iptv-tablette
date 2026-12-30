@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package com.razhalpox.iptvtablette.apple

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.player.LecteursNatifs
import java.io.File
import java.net.NetworkInterface
import java.net.URLEncoder
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.AVKit.AVPictureInPictureController
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.numberWithBool
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIScreen
import platform.UIKit.UIUserInterfaceIdiomPhone
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Le lecteur d'Apple, et VLC pour ce qu'il ne sait pas lire. */
const val DEUX_MOTEURS = true
const val ENREGISTREMENTS = false

/** Ce qui dépend de l'iPhone ou de l'iPad. */
object Plateforme {
    private fun dossier(genre: NSSearchPathDirectory): String = NSSearchPathForDirectoriesInDomains(genre, NSUserDomainMask, true).first() as String

    val donnees: File = File(dossier(NSApplicationSupportDirectory), "Lunar TV").apply {
        mkdirs()
        // Playlists et guides retéléchargés à volonté : inutile de les envoyer dans la sauvegarde iCloud
        val lourd = File(this, "cache").apply { mkdirs() }
        NSURL.fileURLWithPath(lourd.path).setResourceValue(NSNumber.numberWithBool(true), NSURLIsExcludedFromBackupKey, null)
    }
    val cache: File = File(dossier(NSCachesDirectory), "Lunar TV").apply { mkdirs() }

    private val telephone = UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPhone
    val modele: String get() = if (telephone) "iPhone" else "iPad"
    val systeme: String get() = UIDevice.currentDevice.systemName + " " + UIDevice.currentDevice.systemVersion
    val fichierInstallation: String get() = ".ipa"

    fun ressource(nom: String): ByteArray =
        File(NSBundle.mainBundle.pathForResource(nom.substringBeforeLast('.'), nom.substringAfterLast('.')) ?: error("ressource absente : $nom")).readBytes()

    /** Fait [f] sur le fil de l'écran, le seul à avoir le droit d'y toucher. */
    fun aLEcran(f: () -> Unit) = dispatch_async(dispatch_get_main_queue()) { f() }

    // ---------- Écran ----------

    fun ecran(): Configuration = UIScreen.mainScreen.bounds.useContents { Configuration(size.width.toInt(), size.height.toInt()) }

    val pleinEcranPossible: Boolean get() = false
    fun pleinEcran() = Unit

    /** Fin de la minuterie de veille. iOS ne laisse pas une appli se fermer : la lecture s'arrête, et l'écran peut s'éteindre. */
    fun quitter() = aLEcran { Appli.modele?.let { vm -> while (vm.stack.size > 1) vm.back() } }
    fun relancer() = aLEcran { Appli.generation++ }

    val petiteFenetre: Boolean get() = AVPictureInPictureController.isPictureInPictureSupported()
    fun entrerPetiteFenetre(): Boolean = LecteursNatifs.ouverts.lastOrNull()?.ouvrirPetiteFenetre() == true

    private var luminositeAvant = -1.0
    fun luminosite(): Float = UIScreen.mainScreen.brightness.toFloat()

    /** [v] négatif : celle d'avant la lecture. */
    fun reglerLuminosite(v: Float) {
        if (v < 0) {
            if (luminositeAvant >= 0) UIScreen.mainScreen.brightness = luminositeAvant
            luminositeAvant = -1.0
        } else {
            if (luminositeAvant < 0) luminositeAvant = UIScreen.mainScreen.brightness
            UIScreen.mainScreen.brightness = v.toDouble()
        }
    }

    fun filEnArrierePlan() = Unit

    /** Fils pour lire des fichiers et attendre le réseau. */
    val enFond: CoroutineDispatcher get() = Dispatchers.IO

    // ---------- Autres applis ----------

    fun ouvrirLien(url: String) {
        val u = NSURL.URLWithString(url) ?: return
        aLEcran { UIApplication.sharedApplication.openURL(u, emptyMap<Any?, Any>(), null) }
    }

    /** Ouvre la vidéo dans VLC ou Infuse. Renvoie un message si aucun des deux n'est installé. */
    fun ouvrirAilleurs(url: String, @Suppress("UNUSED_PARAMETER") titre: String): String? {
        val code = URLEncoder.encode(url, "UTF-8")
        for (lien in listOf("vlc-x-callback://x-callback-url/stream?url=$code", "infuse://x-callback-url/play?url=$code")) {
            val u = NSURL.URLWithString(lien) ?: continue
            if (UIApplication.sharedApplication.canOpenURL(u)) {
                UIApplication.sharedApplication.openURL(u, emptyMap<Any?, Any>(), null)
                return null
            }
        }
        return "Aucun autre lecteur vidéo trouvé : installe VLC ou Infuse depuis l'App Store."
    }

    /** Une appli ne peut pas s'installer elle-même : on ouvre la page où la télécharger. */
    fun installer(@Suppress("UNUSED_PARAMETER") fichier: File): Boolean {
        ouvrirLien("https://github.com/RazHalpox/iptv-tablette/releases/latest")
        return true
    }

    // ---------- Réseau et rappels ----------

    fun enLigne(): Boolean = NetworkInterface.getNetworkInterfaces()
        .any { n -> n.isUp && !n.isLoopback && n.inetAddresses.none { it.hostAddress.orEmpty().startsWith("169.254.") } }

    fun dossiersEnregistrements(): List<Pair<File, String>> = listOf(File(donnees, "Enregistrements") to modele)

    private val notifications get() = UNUserNotificationCenter.currentNotificationCenter()
    fun demanderNotifications() = notifications.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> }

    /** Rappel d'un programme : l'iPhone le montre à l'heure dite, même si l'appli est fermée. */
    fun annoncer(action: String, id: String, heure: Long) {
        if (action != Recordings.REMIND) return
        val r = Recordings.reminders.value.firstOrNull { it.id == id } ?: return
        val dans = (heure - java.lang.System.currentTimeMillis()) / 1000.0
        if (dans < 1) return
        val texte = UNMutableNotificationContent().apply {
            setTitle(r.title)
            setBody("Ça commence sur ${r.channelName}.")
            setSound(UNNotificationSound.defaultSound)
        }
        val quand = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(dans, repeats = false)
        notifications.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, texte, quand), null)
    }

    fun nePlusAnnoncer(@Suppress("UNUSED_PARAMETER") action: String, id: String) = notifications.removePendingNotificationRequestsWithIdentifiers(listOf(id))

    fun surveillerErreurs(noter: (String) -> Unit) {
        setUnhandledExceptionHook { e ->
            noter(e.stackTraceToString())
            terminateWithUnhandledException(e)
        }
    }
}

/** Ce que l'écran de lecture demande à la fenêtre (voir Racine.swift) : cacher les barres, passer en paysage. */
object Fenetre {
    private var ouverts = 0
    val immersif: Boolean get() = ouverts > 0

    /** Appelé à chaque changement. */
    var surChangement: () -> Unit = {}

    internal fun entrer() { ouverts++; changer() }
    internal fun sortir() { ouverts--; changer() }

    private fun changer() {
        UIApplication.sharedApplication.idleTimerDisabled = immersif // l'écran ne s'éteint pas pendant une vidéo
        surChangement()
    }
}

/** Lecteur et multi-écrans : barres cachées, écran allumé, et téléphone en paysage. */
@Composable
fun EcranVideo() = DisposableEffect(Unit) {
    Fenetre.entrer()
    onDispose { Fenetre.sortir() }
}
