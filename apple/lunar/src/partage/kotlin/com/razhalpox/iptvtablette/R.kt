package com.razhalpox.iptvtablette

/** Images et polices, sous les noms qu'elles ont dans l'appli Android. */
object R {
    object drawable {
        const val logo_lunar = 1
        const val tmdb_logo = 2
        const val quality_badge = 3
    }

    object font {
        const val inter_regular = 11
        const val inter_medium = 12
        const val inter_semibold = 13
        const val inter_bold = 14
        const val inter_extrabold = 15
    }

    fun fichier(id: Int): String = when (id) {
        drawable.logo_lunar -> "logo_lunar.png"
        drawable.tmdb_logo -> "tmdb_logo.xml"
        drawable.quality_badge -> "quality_badge.webp"
        font.inter_regular -> "inter_regular.ttf"
        font.inter_medium -> "inter_medium.ttf"
        font.inter_semibold -> "inter_semibold.ttf"
        font.inter_bold -> "inter_bold.ttf"
        font.inter_extrabold -> "inter_extrabold.ttf"
        else -> error("ressource inconnue : $id")
    }
}
