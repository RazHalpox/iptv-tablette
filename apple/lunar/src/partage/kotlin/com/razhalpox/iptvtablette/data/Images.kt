package com.razhalpox.iptvtablette.data

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.map.Mapper
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.crossfade
import coil3.size.Dimension
import com.razhalpox.iptvtablette.apple.Plateforme
import com.razhalpox.iptvtablette.apple.chargeurReseau
import java.io.File
import okio.Path.Companion.toPath

/** Chargeur d'images : grand cache, et images TMDB demandées à la taille réellement affichée. */
object Images {
    fun installer() = SingletonImageLoader.setSafe { creer(it) }

    /** Télécharge une image à l'avance. */
    fun precharger(url: String) {
        val c = PlatformContext.INSTANCE
        SingletonImageLoader.get(c).enqueue(ImageRequest.Builder(c).data(url).build())
    }

    private fun creer(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(TailleTmdb(), String::class)
            add(chargeurReseau())
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache { DiskCache.Builder().directory(File(Plateforme.cache, "images").path.toPath()).maxSizeBytes(600L * 1024 * 1024).build() }
        .crossfade(150)
        .build()
}

/** image.tmdb.org/t/p/original/xxx.jpg → image.tmdb.org/t/p/w342/xxx.jpg pour une vignette. */
private class TailleTmdb : Mapper<String, String> {
    private val re = Regex("""^(https?://image\.tmdb\.org/t/p/)([^/]+)(/.+)$""")
    private val largeur = Regex("""^w(\d+)""")
    private val tailles = intArrayOf(185, 342, 500, 780, 1280)

    override fun map(data: String, options: Options): String? {
        val m = re.find(data) ?: return null
        val px = (options.size.width as? Dimension.Pixels)?.px ?: return null
        val actuelle = if (m.groupValues[2] == "original") Int.MAX_VALUE else largeur.find(m.groupValues[2])?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val voulue = tailles.firstOrNull { it >= px } ?: 1280
        return if (voulue >= actuelle) null else m.groupValues[1] + "w" + voulue + m.groupValues[3]
    }
}
