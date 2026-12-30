package coil.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

/** Image d'internet (affiche, logo de chaîne, photo d'acteur). */
@Composable
fun AsyncImage(model: Any?, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) =
    coil3.compose.AsyncImage(model = model, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
