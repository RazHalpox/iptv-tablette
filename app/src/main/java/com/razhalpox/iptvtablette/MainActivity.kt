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
        enableEdgeToEdge()
        com.razhalpox.iptvtablette.data.Images.install(this)
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }
}
