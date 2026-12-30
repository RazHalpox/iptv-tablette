package com.razhalpox.iptvtablette

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.razhalpox.iptvtablette.apple.Appli
import com.razhalpox.iptvtablette.apple.Essai
import com.razhalpox.iptvtablette.apple.Plateforme
import com.razhalpox.iptvtablette.apple.Reglages
import com.razhalpox.iptvtablette.apple.Retour
import com.razhalpox.iptvtablette.apple.SUR_MAC
import java.awt.AWTEvent
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import javax.swing.JOptionPane
import javax.swing.Timer

/** Lunar TV sur ordinateur. */
fun main() {
    if (SUR_MAC) {
        System.setProperty("apple.awt.application.name", "Lunar TV")
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua")
    }
    Appli.preparer()
    ClicDroit.installer()
    application {
        val depart = remember { Place.retrouver() }
        val etat = rememberWindowState(
            placement = if (depart.agrandie) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(depart.largeur.dp, depart.hauteur.dp),
            position = if (depart.x == null || depart.y == null) WindowPosition(Alignment.Center) else WindowPosition(depart.x.dp, depart.y.dp),
        )
        fun fermer() {
            // Fermer l'appli arrête l'enregistrement : on demande avant
            if (RecordingService.enCours && JOptionPane.showConfirmDialog(
                    Plateforme.fenetre, "Un enregistrement est en cours. Il s'arrêtera si tu quittes Lunar TV.\nQuitter quand même ?",
                    "Lunar TV", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE,
                ) != JOptionPane.YES_OPTION
            ) return
            Place.retenir(etat)
            Reglages.toutEcrire()
            exitApplication()
        }
        Window(
            onCloseRequest = ::fermer, state = etat, title = "Lunar TV",
            icon = if (SUR_MAC) null else painterResource(R.drawable.logo_lunar),
            onKeyEvent = ::toucheFenetre,
        ) {
            remember {
                Plateforme.fenetre = window
                Plateforme.etat = etat
                Plateforme.fermer = ::fermer
                window.minimumSize = Dimension(960, 600)
                window.background = java.awt.Color(0x08, 0x0A, 0x0F) // couleur du fond : pas d'éclair blanc à l'ouverture
                if (SUR_MAC) {
                    // Barre de titre fondue dans l'appli
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                }
            }
            LaunchedEffect(Unit) { System.getenv("LUNAR_ESSAI")?.let { Essai.jouer(it) } }
            val appuis = LocalViewConfiguration.current
            CompositionLocalProvider(LocalViewConfiguration provides remember(appuis) { AppuisSouris(appuis) }) { Appli.Ecran() }
        }
    }
}

/** Place de la fenêtre : la même qu'à la dernière fermeture, si elle tient encore à l'écran. */
private class Place(val x: Int?, val y: Int?, val largeur: Int, val hauteur: Int, val agrandie: Boolean) {
    companion object {
        private val sp by lazy { Reglages.ouvrir("fenetre") }

        fun retrouver(): Place {
            // Sans la barre des menus ni le Dock
            val libre = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            val l = sp.getInt("l", 1280).coerceIn(960, maxOf(960, libre.width))
            val h = sp.getInt("h", 800).coerceIn(600, maxOf(600, libre.height))
            val x = sp.getInt("x", -1)
            val y = sp.getInt("y", -1)
            val visible = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(x + l / 2, y + 20) }
            return if (sp.contains("x") && visible) Place(x, y, l, h, sp.getBoolean("agrandie", false)) else Place(null, null, l, h, false)
        }

        fun retenir(e: WindowState) {
            if (e.placement == WindowPlacement.Fullscreen) return
            val p = e.position
            val s = sp.edit().putBoolean("agrandie", e.placement == WindowPlacement.Maximized)
            if (e.placement == WindowPlacement.Floating && p is WindowPosition.Absolute) {
                s.putInt("x", p.x.value.toInt()).putInt("y", p.y.value.toInt()).putInt("l", e.size.width.value.toInt()).putInt("h", e.size.height.value.toInt())
            }
            s.apply()
        }
    }
}

/** Échap : quitte le plein écran, sinon revient en arrière. */
private fun toucheFenetre(e: KeyEvent): Boolean =
    e.key == Key.Escape && e.type == KeyEventType.KeyDown && (Plateforme.quitterPleinEcran() || Retour.executer())

/** Un clic droit compte comme un appui long, sans attendre. */
private class AppuisSouris(private val base: ViewConfiguration) : ViewConfiguration by base {
    override val longPressTimeoutMillis: Long get() = if (ClicDroit.enCours) 10L else base.longPressTimeoutMillis
}

/** Clic droit : l'appli Android ouvre ses menus par un appui long, on en simule un. */
private object ClicDroit {
    var enCours = false
        private set

    fun installer() = Toolkit.getDefaultToolkit().addAWTEventListener({ e ->
        val m = e as? MouseEvent
        if (m != null && m.button == MouseEvent.BUTTON3 && m.id == MouseEvent.MOUSE_RELEASED && !enCours) {
            enCours = true
            val c = m.component
            fun clic(id: Int, touches: Int) = c.dispatchEvent(MouseEvent(c, id, System.currentTimeMillis(), touches, m.x, m.y, 1, false, MouseEvent.BUTTON1))
            Timer(1) { clic(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK) }.apply { isRepeats = false; start() }
            Timer(90) { clic(MouseEvent.MOUSE_RELEASED, 0); enCours = false }.apply { isRepeats = false; start() }
        }
    }, AWTEvent.MOUSE_EVENT_MASK)
}
