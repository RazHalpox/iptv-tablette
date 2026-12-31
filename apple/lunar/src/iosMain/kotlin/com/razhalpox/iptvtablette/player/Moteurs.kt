package com.razhalpox.iptvtablette.player

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Reglages
import com.razhalpox.iptvtablette.apple.Volume
import com.razhalpox.iptvtablette.data.SubtitleStyle
import java.lang.System
import platform.UIKit.UIView

/*
 * Les deux lecteurs vidéo sont écrits en Swift, dans apple/ios : celui d'Apple (AVPlayer) et VLC (VLCKit). Ce fichier
 * leur dit quoi faire, et raconte à l'appli ce qu'ils font.
 */

/** Une piste son ou un sous-titre. */
class PisteNative(val nom: String, val id: Int, val active: Boolean, val canaux: Int)

/** Réglages d'un lecteur, donnés quand il est créé. */
class ReglagesNatifs(
    val agent: String,
    /** Avance gardée en mémoire : 0 petite, 1 moyenne, 2 grande. */
    val tampon: Int,
    val puceVideo: Boolean,
    /** 0 : aucun, 1 : standard, 2 : fluide (50 images par seconde). */
    val desentrelacement: Int,
    val decalageSon: Int,
    val style: StyleNatif,
    /** La vidéo continue dans une petite fenêtre quand on quitte l'appli. */
    val petiteFenetreAuto: Boolean,
)

/** Aspect des sous-titres (mêmes numéros que dans les réglages de l'appli). */
class StyleNatif(val taille: Int, val couleur: Int, val fond: Int, val contour: Int, val gras: Boolean)

/** Ce que raconte un lecteur. Toujours sur le fil de l'écran. */
interface EcouteNative {
    fun tampon(enCours: Boolean)
    fun pret()
    fun joue(oui: Boolean)
    fun fini()
    /** [reseau] : serveur injoignable ou connexion coupée ; [rien] : le serveur a répondu, mais n'a pas cette vidéo. */
    fun erreur(message: String, reseau: Boolean, rien: Boolean)
    /** Taille de l'image, en pixels. */
    fun taille(largeur: Int, hauteur: Int)
    fun pistes()
    fun petiteFenetre(ouverte: Boolean)
}

/** Un lecteur écrit en Swift. */
interface LecteurNatif {
    val vue: UIView
    fun charger(adresse: String, debut: Long)
    fun jouer()
    fun suspendre()
    fun arreter()
    fun relancer()
    fun aller(ms: Long)
    fun position(): Long
    fun duree(): Long
    fun enLecture(): Boolean
    fun largeurImage(): Int
    fun hauteurImage(): Int
    /** Le flux a du son, mais aucune image que ce lecteur sache montrer. */
    fun sansImage(): Boolean
    fun sons(): List<PisteNative>
    fun textes(): List<PisteNative>
    fun choisirSon(id: Int)
    /** -1 : sans sous-titres. */
    fun choisirTexte(id: Int)
    fun decalerSon(ms: Int)
    fun volume(v: Float)
    /** [format] 0 : adapter, 1 : étirer, 2 : zoom. [releve] : place à laisser sous les sous-titres (part de la hauteur). */
    fun presenter(format: Int, style: StyleNatif, releve: Float)
    fun infos(): String
    fun imagesAffichees(): Long
    fun imagesPerdues(): Long
    fun codec(): String
    fun cadence(): Float
    fun petiteFenetrePossible(): Boolean
    fun ouvrirPetiteFenetre(): Boolean
    fun fermer()
}

interface FabriqueNative {
    fun apple(reglages: ReglagesNatifs, ecoute: EcouteNative): LecteurNatif
    fun vlc(reglages: ReglagesNatifs, ecoute: EcouteNative): LecteurNatif
}

/** Donnée par l'appli au lancement. */
object LecteursNatifs {
    lateinit var fabrique: FabriqueNative

    /** Lecteurs ouverts, le plus récent à la fin. */
    internal val ouverts = ArrayList<MoteurNatif>()
}

private fun SubtitleStyle.natif() = StyleNatif(size, color, background, edge, bold)

/** Le lecteur d'Apple. Il ne lit pas le MPEG-TS des chaînes : il leur est demandé en HLS, que les serveurs savent aussi donner. */
class ExoEngine(@Suppress("UNUSED_PARAMETER") context: Context, userAgent: String, options: PlayerOptions) : MoteurNatif("Lecteur Apple", {
    val seul = options.audioFocus // faux en multi-écrans
    LecteursNatifs.fabrique.apple(ReglagesNatifs(userAgent, options.buffer, true, 0, 0, SubtitleStyle().natif(), seul && Appli.modele?.pipOnHome == true), it)
}) {
    override fun load(url: String, startMs: Long) = super.load(enHls(url), startMs)

    companion object {
        private val DIRECT = Regex("""^(https?://.+/live/[^?]+)\.ts(\?.*)?$""")
        /** Forme courte des playlists M3U : serveur/utilisateur/motdepasse/numéro. */
        private val COURT = Regex("""^(https?://[^/]+)/([^/]+)/([^/]+)/(\d+)$""")

        fun enHls(url: String): String =
            if (COURT.matches(url)) COURT.replace(url) { val (s, u, m, n) = it.destructured; "$s/live/$u/$m/$n.m3u8" }
            else DIRECT.replace(url) { it.groupValues[1] + ".m3u8" + it.groupValues[2] }

        /** Le lecteur d'Apple sait-il lire ce fichier ? Sinon (mkv, avi, ts…), VLC s'en charge directement. */
        fun saitLire(url: String): Boolean =
            url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase() in setOf("mp4", "m4v", "mov", "m3u8")
    }
}

/**
 * Le lecteur d'Apple arrive-t-il à lire les chaînes de ce fournisseur ? Certains ne les donnent pas en HLS : après trois chaînes
 * de suite que seul VLC a su lire, il passe en premier pendant une semaine, et le changement de chaîne redevient immédiat.
 */
object ChainesApple {
    private const val SEMAINE = 7 * 24 * 3600_000L
    private val sp by lazy { Reglages.ouvrir("lecteur_apple") }
    private fun serveur(url: String) = url.substringAfter("://").substringBefore('/')

    fun possible(url: String): Boolean = sp.getInt("echecs " + serveur(url), 0) < 3 || System.currentTimeMillis() - sp.getLong("date " + serveur(url), 0) > SEMAINE

    fun noter(url: String, reussi: Boolean) {
        val s = serveur(url)
        val n = sp.getInt("echecs $s", 0)
        if (reussi) { if (n > 0) sp.edit().remove("echecs $s").apply() } else sp.edit().putInt("echecs $s", n + 1).putLong("date $s", System.currentTimeMillis()).apply()
    }
}

class VlcEngine(
    @Suppress("UNUSED_PARAMETER") context: Context, userAgent: String, style: SubtitleStyle, bufferSize: Int, hardware: Boolean, deinterlace: Int,
    @Suppress("UNUSED_PARAMETER") passthrough: Boolean, audioDelayMs: Int,
) : MoteurNatif("VLC", { LecteursNatifs.fabrique.vlc(ReglagesNatifs(userAgent, bufferSize, hardware, deinterlace, audioDelayMs, style.natif(), false), it) })

abstract class MoteurNatif internal constructor(final override val label: String, creer: (EcouteNative) -> LecteurNatif) : Engine {
    final override val callbacks = EngineCallbacks()
    private var ferme = false
    final override var paused = false
        private set
    private var volume = 1f
    private val suivreVolume: () -> Unit = { if (!ferme) lecteur.volume(volume * Volume.niveau) }

    private val lecteur: LecteurNatif = creer(object : EcouteNative {
        override fun tampon(enCours: Boolean) { if (!ferme) callbacks.onBuffering(enCours) }
        override fun pret() { if (!ferme) { callbacks.onBuffering(false); callbacks.onReady() } }
        override fun joue(oui: Boolean) { if (!ferme) callbacks.onPlayingChanged(oui) }
        override fun fini() { if (!ferme) callbacks.onEnded() }
        override fun erreur(message: String, reseau: Boolean, rien: Boolean) {
            if (ferme) return
            callbacks.networkError = reseau
            callbacks.nothingThere = rien
            callbacks.onError(message)
        }
        override fun taille(largeur: Int, hauteur: Int) { if (!ferme) callbacks.onQuality(qualityLabel(largeur, hauteur)) }
        override fun pistes() { if (!ferme) callbacks.onTracksChanged() }
        override fun petiteFenetre(ouverte: Boolean) { if (!ferme) Appli.modele?.inPip = ouverte }
    })

    private val image = Image(lecteur.vue)

    init {
        Volume.suivre(suivreVolume)
        LecteursNatifs.ouverts.add(this)
        Appli.moteur = this
    }

    /** L'image est une vue d'Apple, placée derrière l'écran de l'appli : les commandes et le guide passent par-dessus. */
    private class Image(private val vue: UIView) : View() {
        @Composable
        override fun Affichage(modifier: Modifier) =
            UIKitView(factory = { vue }, modifier = modifier, properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false))
    }

    override fun createView(context: Context): View = image
    override fun releaseView(view: View) = Unit
    override fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float) { if (!ferme) lecteur.presenter(resizeIdx.coerceIn(0, 2), style.natif(), lift) }

    override fun load(url: String, startMs: Long) {
        if (ferme) return
        paused = false
        callbacks.onBuffering(true)
        lecteur.charger(url, startMs)
    }

    override fun play() { paused = false; if (!ferme) lecteur.jouer() }
    override fun pause() { paused = true; if (!ferme) lecteur.suspendre() }
    override fun stopStream() { if (!ferme) lecteur.arreter() }
    override fun restart() { paused = false; if (!ferme) lecteur.relancer() }
    override fun seekTo(ms: Long) { if (!ferme) lecteur.aller(ms) }

    override val positionMs: Long get() = if (ferme) 0 else lecteur.position().coerceAtLeast(0)
    override val durationMs: Long get() = if (ferme) 0 else lecteur.duree().coerceAtLeast(0)
    override val isPlaying: Boolean get() = !ferme && lecteur.enLecture()
    override val quality: String get() = if (ferme) "" else qualityLabel(lecteur.largeurImage(), lecteur.hauteurImage())
    override val pictureUnreadable: Boolean get() = !ferme && lecteur.sansImage()

    override fun audioTracks(): List<TrackItem> = if (ferme) emptyList() else lecteur.sons().map { TrackItem(it.nom, it.active, false, it.id, it.canaux) }
    override fun textTracks(): List<TrackItem> = if (ferme) emptyList() else lecteur.textes().map { TrackItem(it.nom, it.active, true, it.id) }

    override fun select(t: TrackItem) {
        if (ferme) return
        if (t.isText) lecteur.choisirTexte(t.ref as Int) else lecteur.choisirSon(t.ref as Int)
        callbacks.onTracksChanged()
    }

    override fun disableText() {
        if (ferme) return
        lecteur.choisirTexte(-1)
        callbacks.onTracksChanged()
    }

    override fun isTextDisabled(): Boolean = !ferme && lecteur.textes().none { it.active }
    override fun setAudioDelay(ms: Int) { if (!ferme) lecteur.decalerSon(ms) }

    override fun setVolume(v: Float) {
        volume = v
        suivreVolume()
    }

    override fun techInfo(): String = if (ferme) "" else "Lecteur : $label\n" + lecteur.infos()
    override fun frameStats(): Pair<Long, Long> = if (ferme) 0L to 0L else lecteur.imagesAffichees() to lecteur.imagesPerdues()
    override fun videoCodec(): String = if (ferme) "" else lecteur.codec()
    override fun videoFrameRate(): Float = if (ferme) 0f else lecteur.cadence()

    /** La vidéo peut-elle continuer dans une petite fenêtre, par-dessus les autres applis ? */
    val petiteFenetrePossible: Boolean get() = !ferme && lecteur.petiteFenetrePossible()
    fun ouvrirPetiteFenetre(): Boolean = !ferme && lecteur.ouvrirPetiteFenetre()

    override fun release() {
        if (ferme) return
        ferme = true
        Volume.oublier(suivreVolume)
        LecteursNatifs.ouverts.remove(this)
        lecteur.fermer()
    }
}
