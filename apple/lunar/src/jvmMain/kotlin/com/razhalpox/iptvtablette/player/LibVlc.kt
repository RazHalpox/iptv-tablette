package com.razhalpox.iptvtablette.player

import com.razhalpox.iptvtablette.apple.Plateforme
import com.razhalpox.iptvtablette.apple.SUR_MAC
import com.razhalpox.iptvtablette.apple.SUR_WINDOWS
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File

/** Fonctions de VLC (libVLC 3) dont se sert le lecteur. */
@Suppress("FunctionName")
internal interface LibVlc : Library {
    fun libvlc_new(argc: Int, argv: Array<String>): Pointer?
    fun libvlc_get_version(): String?
    fun libvlc_errmsg(): String?

    fun libvlc_media_new_location(vlc: Pointer, adresse: String): Pointer?
    fun libvlc_media_add_option(media: Pointer, option: String)
    fun libvlc_media_release(media: Pointer)
    fun libvlc_media_get_stats(media: Pointer, stats: Pointer): Int
    fun libvlc_media_tracks_get(media: Pointer, pistes: PointerByReference): Int
    fun libvlc_media_tracks_release(pistes: Pointer, nombre: Int)

    fun libvlc_media_player_new(vlc: Pointer): Pointer?
    fun libvlc_media_player_release(mp: Pointer)
    fun libvlc_media_player_set_media(mp: Pointer, media: Pointer)
    fun libvlc_media_player_get_media(mp: Pointer): Pointer?
    fun libvlc_media_player_event_manager(mp: Pointer): Pointer
    fun libvlc_event_attach(em: Pointer, type: Int, f: Evenement, donnee: Pointer?): Int
    fun libvlc_event_detach(em: Pointer, type: Int, f: Evenement, donnee: Pointer?)
    fun libvlc_media_player_play(mp: Pointer): Int
    fun libvlc_media_player_set_pause(mp: Pointer, pause: Int)
    fun libvlc_media_player_stop(mp: Pointer)
    fun libvlc_media_player_set_time(mp: Pointer, ms: Long)

    fun libvlc_video_set_callbacks(mp: Pointer, prendre: Prendre, rendre: Rendre?, montrer: Montrer, donnee: Pointer?)
    fun libvlc_video_set_format_callbacks(mp: Pointer, debut: DebutImage, fin: FinImage?)
    fun libvlc_video_set_deinterlace(mp: Pointer, mode: String?)
    fun libvlc_video_get_spu(mp: Pointer): Int
    fun libvlc_video_set_spu(mp: Pointer, id: Int): Int
    fun libvlc_video_get_spu_description(mp: Pointer): Pointer?
    fun libvlc_audio_get_track(mp: Pointer): Int
    fun libvlc_audio_set_track(mp: Pointer, id: Int): Int
    fun libvlc_audio_get_track_description(mp: Pointer): Pointer?
    fun libvlc_track_description_list_release(liste: Pointer)
    fun libvlc_audio_set_delay(mp: Pointer, microsecondes: Long): Int
    fun libvlc_audio_set_volume(mp: Pointer, volume: Int): Int

    fun interface Evenement : Callback { fun invoke(evenement: Pointer, donnee: Pointer?) }
    fun interface Prendre : Callback { fun invoke(donnee: Pointer?, plans: Pointer): Pointer? }
    fun interface Rendre : Callback { fun invoke(donnee: Pointer?, image: Pointer?, plans: Pointer?) }
    fun interface Montrer : Callback { fun invoke(donnee: Pointer?, image: Pointer?) }
    fun interface DebutImage : Callback {
        fun invoke(donnee: PointerByReference?, format: Pointer, largeur: IntByReference, hauteur: IntByReference, lignes: Pointer, colonnes: Pointer): Int
    }
    fun interface FinImage : Callback { fun invoke(donnee: Pointer?) }

    companion object {
        // Numéros des événements (libvlc_events.h)
        const val TAMPON = 0x103
        const val LECTURE = 0x104
        const val PAUSE = 0x105
        const val ARRET = 0x106
        const val FIN = 0x109
        const val ERREUR = 0x10A
        const val TEMPS = 0x10B
        const val DUREE = 0x111
        const val IMAGE = 0x112
        const val PISTE = 0x114
        const val PISTE_CHOISIE = 0x116
    }
}

/** VLC livré avec l'appli (ou celui de l'ordinateur, pour les essais). */
internal object Vlc {
    /** Pourquoi VLC ne démarre pas, en clair (vide s'il marche). */
    var souci = ""
        private set

    private interface C : Library {
        fun setenv(nom: String, valeur: String, remplacer: Int): Int
    }

    private fun dossier(): File? {
        val livre = System.getProperty("compose.application.resources.dir")?.let { File(it, "vlc") }
        val place = System.getenv("LUNAR_VLC")?.let { File(it) }
        return listOfNotNull(place, livre, if (SUR_MAC) File("/Applications/VLC.app/Contents/MacOS") else null).firstOrNull { it.isDirectory }
    }

    val lib: LibVlc? by lazy {
        try {
            val d = dossier()
            if (d != null) {
                val bibliotheques = File(d, "lib").takeIf { it.isDirectory } ?: d
                NativeLibrary.addSearchPath("vlc", bibliotheques.path)
                NativeLibrary.addSearchPath("vlccore", bibliotheques.path)
                if (!SUR_WINDOWS) {
                    Native.load("c", C::class.java).setenv("VLC_PLUGIN_PATH", File(d, "plugins").path, 1)
                    NativeLibrary.getInstance("vlccore") // libvlc en a besoin, et ne la trouve pas toujours seule
                }
            }
            Native.load(if (SUR_WINDOWS) "libvlc" else "vlc", LibVlc::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        } catch (e: Throwable) {
            souci = "VLC n'a pas pu être chargé : ${e.message?.lineSequence()?.firstOrNull()}"
            println(souci)
            null
        }
    }

    private val instances = HashMap<List<String>, Pointer?>()

    /** VLC réglé avec ces options. Il reste ouvert : la chaîne suivante démarre plus vite. */
    @Synchronized
    fun instance(options: List<String>): Pointer? = instances.getOrPut(options) {
        val l = lib ?: return null
        // LUNAR_VLC_JOURNAL : tout ce que dit VLC, pour chercher une panne
        val journal = if (System.getenv("LUNAR_VLC_JOURNAL") != null) "--verbose=2" else "--quiet"
        val base = listOf("--intf=dummy", "--no-video-title-show", journal, "--no-metadata-network-access") + if (SUR_MAC || SUR_WINDOWS) emptyList() else listOf("--no-xlib")
        // Une seule option refusée empêche VLC de démarrer : on retente sans celles des sous-titres
        for (o in listOf(base + options, base, emptyList())) l.libvlc_new(o.size, o.toTypedArray())?.let { return@getOrPut it }
        souci = "VLC n'a pas démarré : ${l.libvlc_errmsg() ?: "raison inconnue"}"
        println(souci)
        null
    }
}
