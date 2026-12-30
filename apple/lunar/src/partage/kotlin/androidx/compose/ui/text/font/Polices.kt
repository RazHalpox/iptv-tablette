package androidx.compose.ui.text.font

import com.razhalpox.iptvtablette.R
import com.razhalpox.iptvtablette.apple.Plateforme

/** Police de l'appli Android, reprise telle quelle. */
fun Font(resId: Int, weight: FontWeight): Font {
    val nom = R.fichier(resId)
    return androidx.compose.ui.text.platform.Font(identity = nom, data = Plateforme.ressource(nom), weight = weight, style = FontStyle.Normal)
}
