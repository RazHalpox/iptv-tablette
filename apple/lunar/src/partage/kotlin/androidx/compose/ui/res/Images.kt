package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.razhalpox.iptvtablette.R
import com.razhalpox.iptvtablette.apple.Plateforme

/** Images de l'appli Android, reprises telles quelles. */
@Composable
fun painterResource(id: Int): Painter =
    if (id == R.drawable.tmdb_logo) rememberVectorPainter(remember { logoTmdb() })
    else remember(id) {
        // Une seule taille d'image pour tous les écrans, la plus fine : elle est réduite en douceur
        BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(Plateforme.ressource(R.fichier(id))).toComposeImageBitmap(), filterQuality = FilterQuality.Medium)
    }

/** Logo officiel de TMDB : le tracé et les couleurs du fichier d'Android. */
private fun logoTmdb(): ImageVector {
    val xml = Plateforme.ressource(R.fichier(R.drawable.tmdb_logo)).decodeToString()
    val trace = Regex("""android:pathData="([^"]+)"""").find(xml)?.groupValues?.get(1).orEmpty()
    return ImageVector.Builder("TMDB", 190.24.dp, 81.52.dp, 190.24f, 81.52f)
        .addPath(
            addPathNodes(trace),
            fill = Brush.linearGradient(
                0f to Color(0xFF90CEA1), 0.56f to Color(0xFF3CBEC9), 1f to Color(0xFF00B3E5),
                start = Offset(0f, 40.76f), end = Offset(190.24f, 40.76f),
            ),
        )
        .build()
}
