package com.razhalpox.iptvtablette.player

import android.content.Context
import android.view.View
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Volume
import com.razhalpox.iptvtablette.data.SubtitleStyle
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.math.roundToInt

/** Sur ordinateur, il n'y a qu'un moteur : VLC lit tout. */
@Suppress("FunctionName")
fun ExoEngine(context: Context, userAgent: String, options: PlayerOptions): Engine =
    VlcEngine(context, userAgent, SubtitleStyle(), options.buffer, true, 0, options.passthrough, options.audioDelayMs)

/** VLC. Ses commandes passent par un fil à part : un serveur qui ne répond pas ne fige pas l'écran. */
class VlcEngine(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val userAgent: String,
    style: SubtitleStyle,
    bufferSize: Int,
    private val hardware: Boolean,
    private val deinterlace: Int,
    @Suppress("UNUSED_PARAMETER") passthrough: Boolean,
    private var audioDelayMs: Int,
) : Engine {
    override val label = "VLC"
    override val callbacks = EngineCallbacks()
    private val cachingMs = when (bufferSize) { 0 -> 1000; 2 -> 5000; else -> 2000 }
    private val lib = Vlc.lib
    private val image = ImageVlc()
    private var vlcInstance: Pointer? = null
    private var mp: Pointer? = null
    @Volatile private var media: Pointer? = null
    private val fil = Executors.newSingleThreadExecutor { r -> Thread(r, "vlc").apply { isDaemon = true } }
    @Volatile private var released = false
    override var paused = false
        private set
    @Volatile private var readyFired = false
    @Volatile private var enLecture = false
    private var volume = 1f

    // Position : la dernière annoncée par VLC, et depuis quand
    @Volatile private var temps = 0L
    @Volatile private var tempsA = 0L
    @Volatile private var duree = 0L

    // Pistes, relues quand VLC en annonce une nouvelle
    @Volatile private var sons = emptyList<TrackItem>()
    @Volatile private var textes = emptyList<TrackItem>()
    @Volatile private var texteActif = -1
    @Volatile private var sonActif = -1

    // Vidéo en cours. [puce] : décodée par la puce vidéo, qui garde ses images pour elle : VLC ne peut pas y écrire de sous-titres
    @Volatile private var adresse = ""
    @Volatile private var puce = false
    @Volatile private var ouverture = 0
    @Volatile private var infos = Infos()

    private class Infos(
        val video: String = "", val codec: String = "", val pixels: Float = 1f, val canaux: Map<Int, Int> = emptyMap(), val taille: Pair<Int, Int>? = null,
    )

    private val evenements = LibVlc.Evenement { ev, _ -> recu(ev.getInt(0), ev) }
    private val suivreVolume: () -> Unit = { appliquerVolume() }

    init {
        val options = buildList {
            add("--freetype-rel-fontsize=" + listOf(18, 16, 13, 11, 8).getOrElse(style.size) { 16 })
            add("--freetype-color=" + when (style.color) { 1 -> 0xFFE14D; 2 -> 0x6FE7FF; else -> 0xFFFFFF })
            add("--freetype-background-opacity=" + when (style.background) { 1 -> 140; 2 -> 255; else -> 0 })
            add("--freetype-background-color=0")
            add("--freetype-outline-thickness=" + if (style.edge == 0) 4 else 0)
            add("--freetype-shadow-opacity=" + if (style.edge == 1) 160 else 0)
            if (style.bold) add("--freetype-bold")
        }
        Volume.suivre(suivreVolume)
        image.tailleAnnoncee = { lib?.let { l -> media?.let { m -> lireInfos(l, m).taille } } }
        Appli.moteur = this
        faire {
            val l = lib ?: return@faire
            val v = Vlc.instance(options) ?: return@faire
            val p = l.libvlc_media_player_new(v) ?: return@faire
            vlcInstance = v
            l.libvlc_video_set_callbacks(p, image.prendre, null, image.montrer, null)
            l.libvlc_video_set_format_callbacks(p, image.debut, null)
            l.libvlc_video_set_deinterlace(p, when (deinterlace) { 1 -> "yadif"; 2 -> "yadif2x"; else -> null })
            val em = l.libvlc_media_player_event_manager(p)
            for (t in SUIVIS) l.libvlc_event_attach(em, t, evenements, null)
            mp = p
        }
    }

    /** Travail pour VLC, dans l'ordre. */
    private fun faire(f: () -> Unit) {
        try {
            fil.execute(f)
        } catch (_: RejectedExecutionException) {
            // lecteur déjà fermé
        }
    }

    private inline fun vlc(crossinline f: (LibVlc, Pointer) -> Unit) = faire { val l = lib; val p = mp; if (l != null && p != null) f(l, p) }

    /** Dit quelque chose à l'écran. */
    private fun dire(f: () -> Unit) = SwingUtilities.invokeLater { if (!released) f() }

    /** Événement de VLC, sur l'un de ses fils : il est interdit d'y rappeler VLC. */
    private fun recu(type: Int, ev: Pointer) {
        if (released) return
        when (type) {
            LibVlc.TAMPON -> { val plein = ev.getFloat(16) >= 100f; dire { callbacks.onBuffering(!plein) } }
            LibVlc.LECTURE -> { enLecture = true; tempsA = System.nanoTime(); dire { callbacks.onPlayingChanged(true) }; appliquerVolume(); relirePistes() }
            LibVlc.PAUSE, LibVlc.ARRET -> { temps = position(); enLecture = false; dire { callbacks.onPlayingChanged(false) } }
            LibVlc.IMAGE -> if (ev.getInt(16) > 0) { relirePistes(); pret() }
            LibVlc.TEMPS -> {
                val t = ev.getLong(16)
                // Juste après un saut, VLC annonce parfois encore l'ancienne position
                val but = goal
                if (but < 0 || System.nanoTime() - goalAt > 3_000_000_000L || kotlin.math.abs(t - but) < 4_000) {
                    if (but >= 0 && kotlin.math.abs(t - but) < 4_000) goal = -1
                    temps = t
                    tempsA = System.nanoTime()
                }
                if (t > 0) pret()
            }
            LibVlc.DUREE -> duree = ev.getLong(16)
            LibVlc.FIN -> { enLecture = false; dire { callbacks.onEnded() } }
            LibVlc.ERREUR -> { enLecture = false; dire { callbacks.networkError = false; callbacks.onError("VLC n'a pas pu lire ce flux.") } }
            LibVlc.PISTE, LibVlc.PISTE_CHOISIE -> relirePistes()
        }
    }

    private fun pret() {
        if (readyFired) return
        readyFired = true
        // VLC n'accepte le décalage qu'une fois le son lancé, et l'oublie à chaque nouvelle vidéo
        val d = audioDelayMs
        if (d != 0) vlc { l, p -> l.libvlc_audio_set_delay(p, d * 1000L) }
        dire {
            callbacks.onBuffering(false)
            callbacks.onReady()
            callbacks.onQuality(quality)
        }
        // L'écran applique d'abord la langue préférée du son, puis celle des sous-titres, chaque fois à l'annonce des pistes
        val celle = ouverture
        plusTard(800) { if (celle == ouverture) relirePistes() }
        // Film en 4K sans sous-titres : la puce vidéo prend le relais du processeur
        plusTard(2_500) { if (celle == ouverture && hardware && !puce && deinterlace == 0 && image.hauteur > 1500 && texteActif < 0) rouvrir(puce = true) }
    }

    private fun plusTard(ms: Int, f: () -> Unit) = Timer(ms) { if (!released) f() }.apply { isRepeats = false; start() }

    override fun createView(context: Context): View = image
    override fun releaseView(view: View) = Unit

    override fun configureView(view: View, resizeIdx: Int, style: SubtitleStyle, lift: Float) {
        image.format = resizeIdx.coerceIn(0, 2)
    }

    override fun load(url: String, startMs: Long) {
        // Les films ont souvent des sous-titres, et le désentrelacement veut des images en mémoire : le processeur s'en charge
        puce = hardware && deinterlace == 0 && !FILM.containsMatchIn(url)
        ouvrir(url, startMs, emptyList())
    }

    /** Reprend au même endroit et avec les mêmes pistes, en changeant de décodage. */
    private fun rouvrir(puce: Boolean, texte: Int = texteActif) {
        if (released || adresse.isEmpty()) return
        this.puce = puce
        val pistes = listOfNotNull(sonActif.takeIf { it >= 0 }?.let { ":audio-track-id=$it" }, texte.takeIf { it >= 0 }?.let { ":sub-track-id=$it" })
        dire { callbacks.onBuffering(true) }
        ouvrir(adresse, if (duree > 0) position() else 0L, pistes)
    }

    private fun ouvrir(url: String, startMs: Long, pistes: List<String>) {
        if (released) return
        if (lib == null) {
            dire { callbacks.onError(Vlc.souci.ifEmpty { "VLC est introuvable." }) }
            return
        }
        adresse = url
        ouverture++
        paused = false
        readyFired = false
        goal = -1
        temps = startMs
        duree = 0
        sons = emptyList()
        textes = emptyList()
        infos = Infos()
        image.effacer()
        faire {
            val l = lib
            val p = mp
            val instance = vlcInstance
            if (p == null || instance == null) {
                dire { callbacks.onError(Vlc.souci.ifEmpty { "VLC n'a pas démarré." }) }
                return@faire
            }
            val m = l.libvlc_media_new_location(instance, url) ?: return@faire
            val options = buildList {
                add(":network-caching=$cachingMs")
                add(":http-reconnect")
                add(":http-user-agent=$userAgent")
                if (!puce) { add(":avcodec-hw=none"); add(":no-videotoolbox") }
                if (startMs > 0) add(":start-time=${startMs / 1000.0}")
                addAll(pistes)
            }
            options.forEach { l.libvlc_media_add_option(m, it) }
            l.libvlc_media_player_set_media(p, m)
            media?.let { l.libvlc_media_release(it) }
            media = m // gardé jusqu'à la vidéo suivante : sa vraie taille y est demandée au moment de l'afficher
            l.libvlc_media_player_play(p)
        }
    }

    override fun play() { paused = false; if (!released) vlc { l, p -> l.libvlc_media_player_play(p) } }
    override fun pause() { paused = true; if (!released) vlc { l, p -> l.libvlc_media_player_set_pause(p, 1) } }
    override fun stopStream() { if (!released) vlc { l, p -> l.libvlc_media_player_stop(p) } }

    override fun restart() {
        if (released) return
        readyFired = false
        paused = false
        vlc { l, p -> l.libvlc_media_player_stop(p); l.libvlc_media_player_play(p) }
    }

    // Dernier saut : position demandée (-1 : aucun) et heure
    @Volatile private var goal = -1L
    @Volatile private var goalAt = 0L

    override fun seekTo(ms: Long) {
        if (released) return
        goal = ms
        goalAt = System.nanoTime()
        temps = ms
        tempsA = goalAt
        vlc { l, p -> l.libvlc_media_player_set_time(p, ms) }
    }

    private fun position(): Long {
        val t = temps
        if (!enLecture || !readyFired) return t.coerceAtLeast(0)
        // Entre deux annonces de VLC (quatre par seconde), l'heure continue d'avancer
        return (t + ((System.nanoTime() - tempsA) / 1_000_000).coerceIn(0, 500)).coerceAtLeast(0)
    }

    override val positionMs: Long get() = if (released) 0 else position()
    override val durationMs: Long get() = if (released) 0 else duree.coerceAtLeast(0)
    override val isPlaying: Boolean get() = !released && enLecture
    override val quality: String get() = qualityLabel(image.largeur, image.hauteur)

    // ---------- Pistes ----------

    private fun relirePistes() = vlc { l, p ->
        infos = media?.let { lireInfos(l, it) } ?: Infos()
        image.pixels = infos.pixels
        fun liste(tete: Pointer?, actif: Int, texte: Boolean): List<TrackItem> {
            val out = ArrayList<TrackItem>()
            var n = tete
            while (n != null) {
                val id = n.getInt(0)
                val nom = n.getPointer(8)?.getString(0, "UTF-8") ?: (if (texte) "Sous-titres $id" else "Piste $id")
                if (id >= 0) out.add(TrackItem(nom, id == actif, texte, id, infos.canaux[id] ?: 0))
                n = n.getPointer(16)
            }
            if (tete != null) l.libvlc_track_description_list_release(tete)
            return out
        }
        sonActif = l.libvlc_audio_get_track(p)
        sons = liste(l.libvlc_audio_get_track_description(p), sonActif, false)
        texteActif = l.libvlc_video_get_spu(p)
        textes = liste(l.libvlc_video_get_spu_description(p), texteActif, true)
        dire { callbacks.onTracksChanged() }
    }

    private fun lireInfos(l: LibVlc, m: Pointer): Infos {
        val ref = PointerByReference()
        val n = l.libvlc_media_tracks_get(m, ref)
        var r = Infos()
        if (n > 0) {
            val canaux = HashMap<Int, Int>()
            var video = ""
            var codec = ""
            var pixels = 1f
            var taille: Pair<Int, Int>? = null
            for (t in ref.value.getPointerArray(0, n)) {
                val details = t.getPointer(24) ?: continue
                when (t.getInt(12)) {
                    0 -> canaux[t.getInt(8)] = details.getInt(0)
                    1 -> {
                        val nom = String(t.getByteArray(0, 4)).trim { it <= ' ' }
                        val h = details.getInt(0)
                        val la = details.getInt(4)
                        val sn = details.getInt(8)
                        val sd = details.getInt(12)
                        val fn = details.getInt(16)
                        val fd = details.getInt(20)
                        codec = nom
                        if (la > 0 && h > 0) taille = la to h
                        if (sn > 0 && sd > 0) pixels = sn.toFloat() / sd
                        video = (if (la > 0) "$la×$h · " else "") + nom + if (fn > 0 && fd > 0) " · ${(fn.toFloat() / fd).roundToInt()} i/s" else ""
                    }
                }
            }
            r = Infos(video, codec, pixels.takeIf { it in 0.3f..3f } ?: 1f, canaux, taille)
            l.libvlc_media_tracks_release(ref.value, n)
        }
        return r
    }

    override fun audioTracks(): List<TrackItem> = if (released) emptyList() else sons
    override fun textTracks(): List<TrackItem> = if (released) emptyList() else textes

    override fun select(t: TrackItem) {
        if (released) return
        val id = t.ref as Int
        if (t.isText) texteActif = id
        if (t.isText && puce) return rouvrir(puce = false, texte = id)
        vlc { l, p -> if (t.isText) l.libvlc_video_set_spu(p, id) else l.libvlc_audio_set_track(p, id) }
        relirePistes()
    }

    override fun disableText() {
        if (released) return
        texteActif = -1
        vlc { l, p -> l.libvlc_video_set_spu(p, -1) }
        relirePistes()
    }

    override fun isTextDisabled() = !released && texteActif < 0

    override fun setAudioDelay(ms: Int) {
        audioDelayMs = ms
        if (!released && readyFired) vlc { l, p -> l.libvlc_audio_set_delay(p, ms * 1000L) }
    }

    override fun setVolume(v: Float) {
        volume = v
        appliquerVolume()
    }

    private fun appliquerVolume() {
        val v = (volume * Volume.niveau * 100).roundToInt()
        if (!released) vlc { l, p -> l.libvlc_audio_set_volume(p, v) }
    }

    // ---------- Infos techniques ----------

    /** Affichage et pertes, lus à part toutes les demi-secondes au plus. */
    private class Mesures(val debit: Int, val affichees: Long, val perdues: Long, val abimes: Int, val coupures: Int)
    @Volatile private var mesures: Mesures? = null

    private fun mesurer() = vlc { l, _ ->
        val m = media ?: return@vlc
        // Une chaîne en direct ne donne la taille et le format de l'image qu'après quelques secondes
        if (infos.taille == null) lireInfos(l, m).let { if (it.taille != null) { infos = it; image.pixels = it.pixels } }
        val s = Memory(64)
        if (l.libvlc_media_get_stats(m, s) != 0) {
            // Structure libvlc_media_stats_t : débit (4), paquets abîmés (16), coupures (20), images affichées (32) et perdues (36)
            mesures = Mesures((s.getFloat(4) * 8000f).toInt(), s.getInt(32).toLong(), s.getInt(36).toLong(), s.getInt(16), s.getInt(20))
        }
    }

    override fun techInfo(): String {
        mesurer()
        return buildString {
            append("Lecteur : VLC" + if (puce) " · puce vidéo" else "")
            appendLine(when (deinterlace) { 1 -> " (désentrelacement standard)"; 2 -> " (désentrelacement fluide 50 i/s)"; else -> "" })
            if (infos.video.isNotEmpty()) appendLine("Vidéo : ${infos.video}")
            mesures?.let { m ->
                appendLine("Débit reçu : ${if (m.debit > 0) "${m.debit} kb/s" else "…"}")
                append("Images affichées : ${m.affichees} · perdues : ${m.perdues}")
                if (m.abimes > 0 || m.coupures > 0) append("\nPaquets abîmés : ${m.abimes} · coupures : ${m.coupures}")
            }
        }.trimEnd()
    }

    override fun frameStats(): Pair<Long, Long> {
        mesurer()
        return mesures?.let { it.affichees to it.perdues } ?: (0L to 0L)
    }

    override fun videoCodec(): String = infos.codec
    override fun videoFrameRate(): Float = 0f

    override fun release() {
        if (released) return
        released = true
        Volume.oublier(suivreVolume)
        faire {
            val l = lib
            val p = mp
            mp = null
            if (l != null && p != null) {
                val em = l.libvlc_media_player_event_manager(p)
                for (t in SUIVIS) l.libvlc_event_detach(em, t, evenements, null)
                l.libvlc_media_player_stop(p)
                l.libvlc_media_player_release(p)
                media?.let { l.libvlc_media_release(it) }
                media = null
            }
        }
        fil.shutdown()
    }

    private companion object {
        val FILM = Regex("""\.(mkv|mp4|avi|m4v|mov|wmv|flv|mpe?g|webm|divx)(\?|$)""", RegexOption.IGNORE_CASE)
        val SUIVIS = intArrayOf(
            LibVlc.TAMPON, LibVlc.LECTURE, LibVlc.PAUSE, LibVlc.ARRET, LibVlc.FIN, LibVlc.ERREUR, LibVlc.TEMPS, LibVlc.DUREE, LibVlc.IMAGE,
            LibVlc.PISTE, LibVlc.PISTE_CHOISIE,
        )
    }
}
