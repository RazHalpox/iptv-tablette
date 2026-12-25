package com.razhalpox.iptvtablette.data

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.map.Mapper
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.Dimension
import okhttp3.Dispatcher

/**
 * Chargeur d'images de Nexora.
 * - jusqu'à 16 téléchargements en parallèle par serveur (au lieu de 5) ;
 * - les vignettes restent en cache même si le serveur demande de ne pas les garder ;
 * - grand cache disque (600 Mo) et cache mémoire généreux ;
 * - les images TMDB sont demandées à la taille réellement affichée (pas en taille d'origine).
 */
object Images {
    private var installed = false

    /** Installe le chargeur une seule fois (même si l'écran est recréé). */
    @Synchronized
    fun install(context: Context) {
        if (installed) return
        coil.Coil.setImageLoader(loader(context.applicationContext))
        installed = true
    }

    private fun loader(context: Context): ImageLoader {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        val client = Net.client.newBuilder()
            .dispatcher(dispatcher)
            .addInterceptor { chain ->
                val r = chain.request()
                chain.proceed(if (r.header("User-Agent") == null) r.newBuilder().header("User-Agent", DEFAULT_USER_AGENT).build() else r)
            }
            .build()
        return ImageLoader.Builder(context)
            .okHttpClient(client)
            .memoryCache { MemoryCache.Builder(context).maxSizePercent(0.30).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("images"))
                    // Au plus 600 Mo, et 5 % de la mémoire : sur un boîtier de 8 Go, les affiches ne doivent pas prendre la place des mises à jour
                    .maxSizeBytes(minOf(600L * 1024 * 1024, (context.cacheDir.totalSpace / 20).coerceAtLeast(50L * 1024 * 1024)))
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(150)
            .components { add(TmdbSizeMapper()) }
            .build()
    }
}

/** image.tmdb.org/t/p/original/xxx.jpg → image.tmdb.org/t/p/w342/xxx.jpg pour une vignette. */
private class TmdbSizeMapper : Mapper<String, String> {
    private val re = Regex("""^(https?://image\.tmdb\.org/t/p/)([^/]+)(/.+)$""")
    private val sizes = intArrayOf(185, 342, 500, 780, 1280)

    override fun map(data: String, options: Options): String? {
        val m = re.find(data) ?: return null
        val px = (options.size.width as? Dimension.Pixels)?.px ?: return null
        val current = if (m.groupValues[2] == "original") Int.MAX_VALUE
        else Regex("""^w(\d+)""").find(m.groupValues[2])?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val wanted = sizes.firstOrNull { it >= px } ?: 1280
        if (wanted >= current) return null
        return m.groupValues[1] + "w" + wanted + m.groupValues[3]
    }
}
