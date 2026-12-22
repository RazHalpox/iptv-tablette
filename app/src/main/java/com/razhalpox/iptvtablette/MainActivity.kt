package com.razhalpox.iptvtablette

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.razhalpox.iptvtablette.ui.AppRoot
import com.razhalpox.iptvtablette.ui.AppTheme
import com.razhalpox.iptvtablette.ui.AppViewModel
import kotlinx.coroutines.launch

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
        // Nouvelles versions : surveillées tant que l'appli est à l'écran
        val model = ViewModelProvider(this)[AppViewModel::class.java]
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.watchUpdates() } }
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }
}
