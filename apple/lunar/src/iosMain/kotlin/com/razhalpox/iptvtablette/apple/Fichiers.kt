@file:OptIn(ExperimentalForeignApi::class)

package com.razhalpox.iptvtablette.apple

import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCondition
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.darwin.NSObject

/** Fenêtres « Fichiers » d'iOS : enregistrer une sauvegarde, ou en choisir une. */
object Fichiers {
    private var delegue: Delegue? = null // gardé tant que la fenêtre est ouverte

    private class Delegue(private val suite: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
            delegue = null
            suite(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
        }

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
            delegue = null
            suite(null)
        }
    }

    private fun montrer(p: UIDocumentPickerViewController, suite: (NSURL?) -> Unit) {
        val d = Delegue(suite)
        delegue = d
        p.delegate = d
        val v = dessus()
        if (v == null) suite(null) else v.presentViewController(p, true, null)
    }

    /** Écran affiché par-dessus les autres. */
    private fun dessus(): UIViewController? {
        var v = UIApplication.sharedApplication.windows.mapNotNull { it as? UIWindow }.let { l -> l.firstOrNull { it.isKeyWindow() } ?: l.firstOrNull() }?.rootViewController
        while (true) v = v?.presentedViewController ?: return v
    }

    /** iOS demande où ranger un fichier déjà écrit : la sauvegarde est préparée à part, puis la fenêtre s'ouvre (voir [ecrire]). */
    fun enregistrerSous(nom: String, suite: (Uri?) -> Unit) = suite(Uri.fromFile(File(NSTemporaryDirectory(), nom)))

    fun choisir(suite: (Uri?) -> Unit) = montrer(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON, UTTypeItem), asCopy = true)) { u ->
        suite(u?.path?.let { Uri.fromFile(File(it)) })
    }

    /** Fermer le fichier demande où le ranger, et attend la réponse. À appeler en dehors du fil de l'écran. */
    fun ecrire(uri: Uri): OutputStream? {
        val f = File(uri.chemin ?: return null)
        val sortie = FileOutputStream(f)
        return object : OutputStream() {
            override fun write(b: Int) = sortie.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) = sortie.write(b, off, len)
            override fun close() {
                sortie.close()
                val attente = NSCondition()
                var range: Boolean? = null
                Plateforme.aLEcran {
                    montrer(UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(f.path)), asCopy = true)) { u ->
                        f.delete()
                        attente.lock()
                        range = u != null
                        attente.broadcast()
                        attente.unlock()
                    }
                }
                attente.lock()
                while (range == null) attente.wait()
                attente.unlock()
                if (range == false) throw CancellationException("annulé")
            }
        }
    }

    fun lire(uri: Uri): InputStream? = uri.chemin?.let { File(it).inputStream() }
}
