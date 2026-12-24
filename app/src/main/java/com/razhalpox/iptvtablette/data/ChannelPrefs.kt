package com.razhalpox.iptvtablette.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Tri des chaînes d'une catégorie. C'est le rang qui est enregistré : ajouter à la fin, ne pas réordonner. */
enum class ChannelSort(val label: String) {
    PROVIDER("Ordre du fournisseur"), AZ("De A à Z"), WATCHED("Les plus regardées"), MANUAL("Mon ordre")
}

/** Ce qu'on a changé sur les chaînes d'une playlist : noms, chaînes masquées ou verrouillées, guide, ordre. */
data class ChannelPrefs(
    val names: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val locked: Set<String> = emptySet(),
    /** Chaîne → chaîne dont elle prend le guide TV. */
    val guideFrom: Map<String, String> = emptyMap(),
    /** Décalage du guide d'une seule chaîne, en minutes (s'ajoute à [guideShift]). */
    val shifts: Map<String, Int> = emptyMap(),
    /** Décalage de tout le guide de la playlist, en minutes. */
    val guideShift: Int = 0,
    /** Catégorie → tri choisi (rang dans [ChannelSort]). */
    val sorts: Map<String, Int> = emptyMap(),
    /** Catégorie → ordre fait à la main (clés des chaînes). */
    val orders: Map<String, List<String>> = emptyMap(),
) {
    fun toJson(): String = JSONObject()
        .put("noms", JSONObject(names as Map<*, *>))
        .put("masquees", JSONArray(hidden))
        .put("verrouillees", JSONArray(locked))
        .put("guide", JSONObject(guideFrom as Map<*, *>))
        .put("decalages", JSONObject(shifts as Map<*, *>))
        .put("decalage", guideShift)
        .put("tris", JSONObject(sorts as Map<*, *>))
        .put("ordres", JSONObject().also { o -> orders.forEach { (k, v) -> o.put(k, JSONArray(v)) } })
        .toString()

    companion object {
        fun fromJson(s: String?): ChannelPrefs = try {
            if (s.isNullOrBlank()) ChannelPrefs() else {
                val o = JSONObject(s)
                ChannelPrefs(
                    names = o.optJSONObject("noms").entries { it.toString() },
                    hidden = o.optJSONArray("masquees").strings().toSet(),
                    locked = o.optJSONArray("verrouillees").strings().toSet(),
                    guideFrom = o.optJSONObject("guide").entries { it.toString() },
                    shifts = o.optJSONObject("decalages").entries { (it as? Number)?.toInt() },
                    guideShift = o.optInt("decalage"),
                    sorts = o.optJSONObject("tris").entries { (it as? Number)?.toInt() },
                    orders = o.optJSONObject("ordres").entries { (it as? JSONArray)?.strings() },
                )
            }
        } catch (_: Exception) {
            ChannelPrefs()
        }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }

        private fun <T : Any> JSONObject?.entries(value: (Any) -> T?): Map<String, T> {
            if (this == null) return emptyMap()
            val out = LinkedHashMap<String, T>()
            keys().forEach { k -> opt(k)?.let(value)?.let { out[k] = it } }
            return out
        }
    }
}

/** Noms des chaînes : ce que les fournisseurs ajoutent autour (« FR| TF1 FHD »). */
object ChannelNames {
    private const val COUNTRIES =
        "FRA|FR|BEL|BE|SUI|CH|CAN|CA|QC|LUX|LU|MC|AFR|AF|UK|GB|IE|USA|US|DEU|GER|DE|AUT|AT|ITA|IT|ESP|ES|POR|PT|NLD|NL|POL|PL|" +
            "TUR|TR|ARA|AR|MAR|MA|DZ|TN|SN|CI|CM|RO|BG|GR|SWE|SE|NOR|NO|DEN|DK|FIN|FI|ALB|AL|EXYU|EX|RUS|RU|IND|IN|BR|LAT|MX|IL|" +
            "HU|CZ|SK|SRB|RS|HR|SI|BA|MK|EN|EU|INT|VIP|UHD|4K"
    private const val MARKS = "\\]\\)\\}|┃│║▎▌•·✦★☆►▶:»–-"

    /** Un code pays suivi d'un vrai séparateur : « TF1 - Séries » ou « M6 » ne sont pas touchés. */
    private val prefix = Regex("^[\\s\\[({|┃│║▎▌•·✦★☆►▶*#«»-]*(?:$COUNTRIES)\\s*(?:[$MARKS]\\s*)+(?=\\S)")

    private val code = Regex(COUNTRIES)

    /** « FR| TF1 FHD », « |FR| TF1 FHD », « [FR] TF1 FHD », « FR - TF1 FHD » → « TF1 FHD ». */
    fun clean(name: String): String = name.replace(prefix, "").trim().ifEmpty { name }

    private val accents = Regex("\\p{Mn}+")
    private val tags = Regex(
        "\\b(?:uhd|fhd|hd|sd|4k|8k|hevc|h ?265|h ?264|x265|raw|vip|hdr|dolby|50 ?fps|60 ?fps|1080p?|720p?|2160p?|backup|secours|low|hq|lq|ott)\\b"
    )
    private val other = Regex("[^a-z0-9+]+")

    /** Pays indiqué devant le nom (« fr »), vide s'il n'y en a pas. */
    private fun country(upper: String): String = when (val c = prefix.find(upper)?.let { code.find(it.value)?.value }) {
        null, "VIP", "UHD", "4K", "EN", "EU", "INT", "EX", "EXYU" -> ""
        "FRA" -> "fr"
        "BEL" -> "be"
        "SUI" -> "ch"
        "CAN", "QC" -> "ca"
        "GB" -> "uk"
        "USA" -> "us"
        "DEU", "GER" -> "de"
        "ITA" -> "it"
        "ESP" -> "es"
        "POR" -> "pt"
        else -> c.lowercase()
    }

    private fun base(upper: String): String =
        Normalizer.normalize(clean(upper), Normalizer.Form.NFKD).replace(accents, "").lowercase().replace(tags, " ").replace(other, "")

    /**
     * Pays et nom réduit à l'essentiel : « FR| TF1 FHD » donne « fr:tf1 » et « TF1 » donne « :tf1 ». Sert à retrouver
     * le guide d'une chaîne quand le fournisseur ne dit pas lequel lui correspond. « TF1 +1 » reste différent de « TF1 ».
     */
    fun guideKey(name: String): String? {
        val upper = name.uppercase()
        val b = base(upper)
        return if (b.length < 2) null else "${country(upper)}:$b"
    }

    /** Clés à essayer pour une chaîne, dans l'ordre. Deux pays différents ne se mélangent jamais. */
    fun guideKeys(name: String): List<String> {
        val k = guideKey(name) ?: return emptyList()
        val b = k.substringAfter(':')
        return if (k.startsWith(':')) listOf(k, "fr:$b") else listOf(k, ":$b")
    }
}
