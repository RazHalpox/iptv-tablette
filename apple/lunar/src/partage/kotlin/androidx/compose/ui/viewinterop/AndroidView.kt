package androidx.compose.ui.viewinterop

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** Place l'image d'un moteur de lecture dans l'écran. */
@Composable
fun <T : View> AndroidView(factory: (Context) -> T, modifier: Modifier = Modifier, onRelease: (T) -> Unit = {}, update: (T) -> Unit = {}) {
    val contexte = LocalContext.current
    val vue = remember { factory(contexte) }
    val fini by rememberUpdatedState(onRelease)
    DisposableEffect(vue) { onDispose { fini(vue) } }
    update(vue)
    vue.Affichage(modifier)
}
