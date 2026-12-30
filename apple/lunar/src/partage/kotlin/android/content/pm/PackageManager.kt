package android.content.pm

import com.razhalpox.iptvtablette.BuildConfig
import com.razhalpox.iptvtablette.apple.Plateforme

class PackageInfo(val versionName: String?)

class PackageManager {
    fun getPackageInfo(@Suppress("UNUSED_PARAMETER") name: String, @Suppress("UNUSED_PARAMETER") flags: Int) = PackageInfo(BuildConfig.VERSION_NAME)

    fun hasSystemFeature(name: String): Boolean = when (name) {
        FEATURE_TOUCHSCREEN -> true // mise en page « tablette » ou « téléphone », jamais celle des boîtiers TV
        FEATURE_PICTURE_IN_PICTURE -> Plateforme.petiteFenetre
        else -> false
    }

    companion object {
        const val FEATURE_LEANBACK = "leanback"
        const val FEATURE_TOUCHSCREEN = "touchscreen"
        const val FEATURE_PICTURE_IN_PICTURE = "picture_in_picture"
    }
}
