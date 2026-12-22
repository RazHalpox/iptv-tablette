package com.razhalpox.iptvtablette

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.razhalpox.iptvtablette.ui.AppRoot
import com.razhalpox.iptvtablette.ui.AppTheme
import com.razhalpox.iptvtablette.ui.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }

    /** À chaque ouverture ou retour dans l'appli : on regarde s'il existe une nouvelle version. */
    override fun onStart() {
        super.onStart()
        try {
            androidx.lifecycle.ViewModelProvider(this)[AppViewModel::class.java].checkForUpdate(manual = false)
        } catch (_: Exception) { }
    }
}
