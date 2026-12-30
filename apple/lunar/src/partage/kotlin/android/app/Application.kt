package android.app

import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import com.razhalpox.iptvtablette.apple.Plateforme

class Application : Context()

open class Activity : ContextWrapper(null) {
    val window = Window()
    fun finishAndRemoveTask() = Plateforme.quitter()
}

class UiModeManager(val currentModeType: Int)
