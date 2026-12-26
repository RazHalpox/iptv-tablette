package com.razhalpox.iptvtablette

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.data.Reminder
import com.razhalpox.iptvtablette.player.pipSupported
import com.razhalpox.iptvtablette.ui.AppRoot
import com.razhalpox.iptvtablette.ui.AppTheme
import com.razhalpox.iptvtablette.ui.AppViewModel
import com.razhalpox.iptvtablette.ui.Screen
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by lazy { ViewModelProvider(this)[AppViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.razhalpox.iptvtablette.data.Chrono.mark("activité créée")
        com.razhalpox.iptvtablette.data.CrashGuard.install(this)
        // Téléphone : navigation à la verticale (le lecteur passe en paysage tout seul)
        if (com.razhalpox.iptvtablette.ui.isPhoneDevice(this)) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
        // L'appli est toujours sombre : heure, Wi-Fi et batterie en blanc, même si la tablette est en mode clair
        // (sinon ils s'affichaient en noir sur noir)
        val dark = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        com.razhalpox.iptvtablette.data.Images.install(this)
        Recordings.init(this)
        Recordings.sync()
        if (savedInstanceState == null) readReminder(intent)
        // Nouvelles versions : surveillées tant que l'appli est à l'écran
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.watchUpdates() } }
        Autostart.updateWakeWatch(this)
        com.razhalpox.iptvtablette.data.Chrono.mark("activité prête")
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }

    /** Ouverte depuis la notification d'un rappel : sa fenêtre s'affiche. */
    private fun readReminder(intent: Intent?) {
        val text = intent?.getStringExtra(Notifications.REMINDER) ?: return
        intent.removeExtra(Notifications.REMINDER)
        try {
            Recordings.due.value = Reminder.fromJson(JSONObject(text))
        } catch (_: org.json.JSONException) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readReminder(intent)
    }

    override fun onStart() {
        super.onStart()
        Recordings.appVisible = true
    }

    override fun onStop() {
        Recordings.appVisible = false
        super.onStop()
    }

    // ---------- Image dans l'image ----------

    /** La vidéo continue dans une petite fenêtre par-dessus les autres applis. Faux si Android ne le permet pas. */
    fun enterPip(): Boolean {
        if (!pipSupported(this)) return false
        model.inPip = true // les commandes disparaissent avant que la fenêtre rétrécisse
        val ok = try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        } catch (_: IllegalStateException) {
            false
        }
        if (!ok) model.inPip = false
        return ok
    }

    /** Touche Accueil. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (model.pipOnHome && !model.leaving && model.current is Screen.Player) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        model.inPip = isInPictureInPictureMode
    }

    /** Ferme l'appli comme le fait la touche Retour d'Android : elle reste prête à revenir sur les versions récentes. */
    fun leave() {
        if (Build.VERSION.SDK_INT >= 31) moveTaskToBack(true) else finish()
    }
}
