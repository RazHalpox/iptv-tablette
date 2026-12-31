package com.razhalpox.iptvtablette.player

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.sun.jna.Pointer
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Image de la vidéo : VLC y écrit ses images dans la mémoire, et elles sont dessinées avec le reste de l'écran (les
 * commandes, le guide… passent donc par-dessus sans difficulté).
 */
internal class ImageVlc : View() {
    /** Mémoire d'une vidéo : quatre images, pour que VLC n'écrive jamais dans celle qui est à l'écran. */
    private class Memoire(val largeur: Int, val hauteur: Int) {
        val ligne = (largeur * 4 + 31) / 32 * 32
        val lignes = (hauteur + 31) / 32 * 32
        val info = ImageInfo(largeur, hauteur, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        val donnees = List(4) { Data.makeUninitialized(ligne * lignes + 64) }
        /** Début de chaque image, à une adresse multiple de 64 comme VLC le demande. */
        val decalages = donnees.map { ((64 - it.writableData() % 64) % 64).toInt() }
        val adresses = donnees.mapIndexed { i, d -> Pointer(d.writableData() + decalages[i]) }
    }

    @Volatile private var memoire: Memoire? = null
    @Volatile private var derniere = -1   // dernière image complète
    private var ecriture = 0
    private var version by mutableIntStateOf(0)
    private val prevenu = AtomicBoolean(false)

    // Image dessinée en ce moment
    private var dessinee: Image? = null
    private var versionDessinee = -1

    /** Formes des pixels (« 64/45 » pour une chaîne SD en 16:9), 1 s'ils sont carrés. */
    var pixels by mutableFloatStateOf(1f)
    /** 0 : adapter, 1 : étirer, 2 : zoom. */
    var format by mutableIntStateOf(0)
    @Volatile var largeur = 0
        private set
    @Volatile var hauteur = 0
        private set
    @Volatile var recues = 0L
        private set

    /** Vraie taille de la vidéo (largeur, hauteur) si le fichier la donne. */
    @Volatile var tailleAnnoncee: () -> Pair<Int, Int>? = { null }

    /**
     * Les vidéos sont codées par blocs : VLC annonce 738 lignes pour une image qui en a 720, et l'étirerait pour les remplir.
     * On lui redemande la vraie taille : celle du fichier, sinon le format de télévision le plus proche.
     */
    private fun vraieTaille(l: Int, h: Int): Pair<Int, Int> {
        tailleAnnoncee()?.let { (a, b) -> if (a in l - 63..l && b in h - 63..h) return a to b }
        fun blocs(x: Int, b: Int) = (x + b - 1) / b * b
        return l to (LIGNES.firstOrNull { x -> h - x in 0..34 && (h - blocs(x, 32) in 0..2 || h - blocs(x, 16) in 0..2) } ?: h)
    }

    // Gardés ici : VLC les appelle tant que le lecteur existe, ils ne doivent pas être effacés de la mémoire
    val debut = LibVlc.DebutImage { _, format, largeur, haut, lignes, colonnes ->
        val (l, h) = vraieTaille(largeur.value, haut.value)
        largeur.value = l
        haut.value = h
        val m = Memoire(l, h)
        format.write(0, "RV32".toByteArray(), 0, 4)
        lignes.setInt(0, m.ligne)
        colonnes.setInt(0, m.lignes)
        derniere = -1
        ecriture = 0
        memoire = m
        this@ImageVlc.largeur = l
        hauteur = h
        m.donnees.size
    }
    val prendre = LibVlc.Prendre { _, plans ->
        val m = memoire
        ecriture = (ecriture + 1) % 4
        if (m != null) plans.setPointer(0, m.adresses[ecriture])
        null
    }
    val montrer = LibVlc.Montrer { _, _ ->
        derniere = ecriture
        recues++
        if (prevenu.compareAndSet(false, true)) SwingUtilities.invokeLater {
            prevenu.set(false)
            version++
        }
    }

    /** Écran noir en attendant la première image. */
    fun effacer() {
        derniere = -1
        largeur = 0
        hauteur = 0
        SwingUtilities.invokeLater { version++ }
    }

    private fun image(): Image? {
        val v = version // relu à chaque nouvelle image : c'est ce qui redessine
        if (v == versionDessinee) return dessinee
        versionDessinee = v
        val m = memoire
        val i = derniere
        dessinee?.close()
        dessinee = if (m == null || i < 0) null else Image.makeRaster(m.info, m.donnees[i].makeSubset(m.decalages[i], m.ligne * m.hauteur), m.ligne)
        return dessinee
    }

    @Composable
    override fun Affichage(modifier: Modifier) {
        Canvas(modifier.background(Color.Black).clipToBounds()) {
            val img = image() ?: return@Canvas
            val l = img.width * pixels
            val h = img.height.toFloat()
            val echelle = if (format == 2) maxOf(size.width / l, size.height / h) else minOf(size.width / l, size.height / h)
            val dl = if (format == 1) size.width else l * echelle
            val dh = if (format == 1) size.height else h * echelle
            val x = (size.width - dl) / 2
            val y = (size.height - dh) / 2
            drawIntoCanvas {
                it.nativeCanvas.drawImageRect(
                    img, Rect.makeWH(img.width.toFloat(), h), Rect.makeXYWH(x, y, dl, dh), FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE), PINCEAU, true,
                )
            }
        }
    }

    private companion object {
        val PINCEAU = Paint()
        /** Hauteurs d'image habituelles, les plus courantes d'abord. */
        val LIGNES = intArrayOf(1080, 720, 2160, 576, 540, 480, 360, 1440, 800, 404, 352, 288, 270, 240)
    }
}
