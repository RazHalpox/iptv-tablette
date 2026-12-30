package com.razhalpox.iptvtablette.apple

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.razhalpox.iptvtablette.data.PlayRequest
import com.razhalpox.iptvtablette.data.PlaylistConfig
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.CAT_ALL
import com.razhalpox.iptvtablette.ui.Screen
import com.razhalpox.iptvtablette.ui.Tab
import kotlinx.coroutines.delay

/**
 * Parcours automatique, pour vérifier l'appli sur des ordinateurs et des iPhone simulés : il ouvre les écrans l'un après
 * l'autre et annonce chaque photo à prendre. Il ne démarre que si on le demande au lancement (LUNAR_ESSAI).
 */
object Essai {
    /** Rubrique des réglages à ouvrir (-1 : aucune). */
    var rubrique by mutableIntStateOf(-1)
        private set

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

    private suspend fun etape(p: List<String>) {
        val vm: AppViewModel = Appli.modele ?: return println("@@erreur appli pas prête")
        val n = p.getOrNull(1)?.toIntOrNull() ?: 0
        when (p[0]) {
            "attendre" -> delay((p[1].toDouble() * 1000).toLong())
            "photo" -> {
                delay(1500)
                println("@@photo ${p[1]}")
                delay(3500)
            }
            "playlist" -> vm.connect(PlaylistConfig(type = "xtream", name = "Essai", server = p[1], user = p[2], pass = p[3]))
            "catalogue" -> {
                val ok = jusqua(90) { vm.catalog != null || vm.error != null }
                val c = vm.catalog
                println("@@catalogue $ok : ${c?.channels?.size} chaînes, ${c?.movies?.size} films, ${c?.series?.size} séries, erreur : ${vm.error}")
                vm.sortWizard = 0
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
            "chaine" -> vm.playChannel(vm.channelsFor(CAT_ALL), n)
            "chaine_id" -> vm.channelsFor(CAT_ALL).let { l -> vm.playChannel(l, l.indexOfFirst { it.streamId == p[1] }) }
            "video" -> vm.navigate(Screen.Player(PlayRequest.Vod("Vidéo d'essai", "", p[1], "")))
            "multi" -> vm.navigate(Screen.Multi(vm.channelsFor(CAT_ALL)[n]))
            "film" -> vm.navigate(Screen.MovieDetail(vm.moviesFor(CAT_ALL)[n]))
            "lire_film" -> vm.playMovie(vm.moviesFor(CAT_ALL)[n])
            "serie" -> vm.navigate(Screen.SeriesDetail(vm.seriesFor(CAT_ALL)[n]))
            "theme" -> vm.setAccentPref(n)
            "sauter" -> Appli.moteur?.seekTo(n * 1000L)
            "texte" -> Appli.moteur?.let { m -> m.textTracks().getOrNull(n)?.let { m.select(it) } }
            "lecture" -> {
                val ok = jusqua(30) { Appli.moteur.let { it != null && it.isPlaying && it.positionMs > 500 } }
                val avant = Appli.moteur?.positionMs ?: -1
                delay(3000)
                val m = Appli.moteur
                println("@@lecture $ok : ${m?.label}, de $avant à ${m?.positionMs} ms sur ${m?.durationMs}, hauteur ${m?.videoHeight}")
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
