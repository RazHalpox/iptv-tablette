package com.razhalpox.iptvtablette.apple

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.razhalpox.iptvtablette.data.Net
import com.razhalpox.iptvtablette.data.PlayRequest
import com.razhalpox.iptvtablette.data.PlaylistConfig
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.CAT_ALL
import com.razhalpox.iptvtablette.ui.Screen
import com.razhalpox.iptvtablette.ui.Tab
import java.io.File
import java.lang.System
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Parcours automatique, pour vérifier l'appli sur des ordinateurs et des iPhone simulés : il ouvre les écrans l'un après
 * l'autre et annonce chaque photo à prendre. Il ne démarre que si on le demande au lancement (LUNAR_ESSAI).
 */
object Essai {
    /** Rubrique des réglages à ouvrir (-1 : aucune). */
    var rubrique by mutableIntStateOf(-1)
        private set

    /** Augmente quand le lecteur doit montrer ses commandes. */
    var commandes by mutableIntStateOf(0)
        private set

    /** Où arrivent les photos, et le lecteur d'avant la dernière lecture demandée. */
    private var dossier: String? = null
    private var ancien: Any? = null

    suspend fun jouer(texte: String) {
        for (ligne in texte.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            println("@@etape $ligne")
            try {
                etape(ligne.split(' '))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                println("@@erreur $ligne : $e")
            }
        }
        println("@@fin")
    }

    private suspend fun jusqua(secondes: Int, pret: () -> Boolean): Boolean {
        repeat(secondes * 5) { if (pret()) return true else delay(200) }
        return pret()
    }

    private inline fun lancer(f: () -> Unit) {
        ancien = Appli.moteur
        f()
    }

    private suspend fun etape(p: List<String>) {
        val vm: AppViewModel = Appli.modele ?: return println("@@erreur appli pas prête")
        val n = p.getOrNull(1)?.toIntOrNull() ?: 0
        when (p[0]) {
            "attendre" -> delay((p[1].toDouble() * 1000).toLong())
            "dossier" -> dossier = p[1]
            "photo" -> {
                delay(1500)
                println("@@photo ${p[1]}")
                // Attend qu'elle soit prise : sur une machine lente, elle montrait déjà l'écran suivant
                val f = dossier?.let { File(it, p[1] + ".png") }
                if (f == null) delay(3500) else jusqua(40) { f.exists() }
            }
            "playlist" -> vm.connect(PlaylistConfig(type = "xtream", name = "Essai", server = p[1], user = p[2], pass = p[3]))
            "catalogue" -> {
                val ok = jusqua(90) { vm.catalog != null || vm.error != null }
                val c = vm.catalog
                println("@@catalogue $ok : ${c?.channels?.size} chaînes, ${c?.movies?.size} films, ${c?.series?.size} séries, erreur : ${vm.error}")
                vm.sortWizard = 0
            }
            // Les serveurs des affiches, des tendances et des mises à jour (le faux fournisseur, lui, est sur place)
            "internet" -> for (a in listOf("https://image.tmdb.org/", "https://api.themoviedb.org/3/configuration", "https://api.github.com/rate_limit")) {
                val debut = System.currentTimeMillis()
                val r = withContext(Plateforme.enFond) {
                    try { "réponse " + Net.client.newCall(Request.Builder().url(a).build()).execute().use { it.code } } catch (e: Exception) { e.toString() }
                }
                println("@@internet $a : $r en ${System.currentTimeMillis() - debut} ms")
            }
            "guide" -> println("@@guide ${jusqua(60) { vm.epg.isNotEmpty() }} : ${vm.epg.size} chaînes")
            "ouvrir_guide" -> vm.openGuide()
            "onglet" -> {
                vm.sortWizard = 0
                while (vm.stack.size > 1) vm.back()
                vm.tab = Tab.valueOf(p[1])
                vm.railCollapsed = false
            }
            "rubrique" -> rubrique = n
            "replier" -> vm.railCollapsed = true
            "retour" -> Retour.executer()
            "chaine" -> lancer { vm.playChannel(vm.channelsFor(CAT_ALL), n) }
            "chaine_id" -> lancer { vm.channelsFor(CAT_ALL).let { l -> vm.playChannel(l, l.indexOfFirst { it.streamId == p[1] }) } }
            "video" -> lancer { vm.navigate(Screen.Player(PlayRequest.Vod("Vidéo d'essai", "", p[1], ""))) }
            "multi" -> lancer { vm.navigate(Screen.Multi(vm.channelsFor(CAT_ALL)[n])) }
            "film" -> vm.navigate(Screen.MovieDetail(vm.moviesFor(CAT_ALL)[n]))
            "lire_film" -> lancer { vm.playMovie(vm.moviesFor(CAT_ALL)[n]) }
            "film_id" -> lancer { vm.moviesFor(CAT_ALL).firstOrNull { it.streamId == p[1] }?.let { vm.playMovie(it) } ?: println("@@erreur film absent") }
            "commandes" -> commandes++
            // Un programme déjà passé de cette chaîne
            "replay" -> {
                val ch = vm.channelsFor(CAT_ALL)[n]
                val p = vm.archiveFor(ch).lastOrNull { vm.canCatchup(ch, it) && it.stop < System.currentTimeMillis() }
                println("@@replay de ${ch.name} : ${p?.title}")
                if (p != null) lancer { vm.playCatchup(ch, p) }
            }
            // Enregistre une chaîne pendant 20 secondes, puis relit le fichier
            "enregistrer" -> {
                val debut = System.currentTimeMillis()
                val id = vm.record(vm.channelsFor(CAT_ALL)[n], "Essai", debut, debut + 20_000)?.id.orEmpty()
                jusqua(40) { Recordings.get(id)?.active == false }
                val r = Recordings.get(id)
                println("@@enregistrement ${r?.state} : ${r?.size} octets, ${r?.path} ${r?.note}")
                if (r != null && r.size > 0) lancer { vm.playRecording(r) }
            }
            "serie" -> vm.navigate(Screen.SeriesDetail(vm.seriesFor(CAT_ALL)[n]))
            "theme" -> vm.setAccentPref(n)
            "sauter" -> Appli.moteur?.seekTo(n * 1000L)
            "texte" -> Appli.moteur?.let { m -> m.textTracks().getOrNull(n)?.let { m.select(it) } }
            "lecture" -> {
                val pret = jusqua(30) { Appli.moteur.let { it != null && it !== ancien && it.isPlaying && it.positionMs > 500 } }
                val avant = Appli.moteur?.positionMs ?: -1
                delay(3000)
                val m = Appli.moteur
                val ok = pret && m != null && m.positionMs - avant in 1500..6000
                println("@@lecture ${if (ok) "bonne" else "MAUVAISE"} : ${m?.label}, de $avant à ${m?.positionMs} ms sur ${m?.durationMs}, qualité ${m?.quality}")
                m?.techInfo()
                delay(500)
                println("@@etat avance=${m?.positionMs} pause=${m?.paused} image_illisible=${m?.pictureUnreadable} sans_texte=${m?.isTextDisabled()}")
                println("@@infos " + m?.techInfo()?.replace("\n", " | "))
                println("@@pistes " + (m?.audioTracks().orEmpty() + m?.textTracks().orEmpty()).joinToString(" / ") { it.label + if (it.selected) " *" else "" })
            }
            else -> println("@@erreur étape inconnue : ${p[0]}")
        }
    }
}
