package com.razhalpox.iptvtablette.data

import java.text.Normalizer

/** Disciplines de la rubrique Sport, dans l'ordre des filtres. */
enum class Sport(val label: String) {
    FOOT("Foot"),
    F1("F1"),
    ENDURANCE("WEC / Endurance"),
    MOTO("Moto"),
    AUTO("Sports méca"),
    RUGBY("Rugby"),
    TENNIS("Tennis"),
    BASKET("Basket"),
    AUTRE("Autres"),
}

/** Un événement sportif repéré dans le guide TV, avec toutes les chaînes qui le diffusent. */
data class SportEvent(val sport: Sport, val programme: Programme, val channels: List<Channel>, val live: Boolean)

/**
 * Repère le sport d'un programme à partir de son titre, de sa description et du nom de la chaîne
 * (le guide TV des fournisseurs n'indique presque jamais le genre).
 */
object Sports {
    private val accents = Regex("\\p{Mn}+")
    private val punct = Regex("[^a-z0-9+]+")

    private fun norm(s: String): String =
        " " + Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(accents, "").replace(punct, " ") + " "

    private fun has(t: String, words: List<String>) = words.any { t.contains(" $it ") }

    // Ordre important : le plus précis d'abord (« 24 heures du Mans » avant « grand prix », MotoGP avant F1…)
    private val DRIFT = listOf("drift", "d1gp", "formula drift", "drift masters")
    private val ENDURANCE = listOf("wec", "endurance", "24 heures du mans", "24h du mans", "24 heures de spa", "imsa", "elms", "1000 miles", "petit le mans", "asian le mans")
    private val MOTO = listOf("motogp", "moto gp", "moto2", "moto3", "motoe", "superbike", "wsbk", "supersport", "motocross", "mxgp", "supercross", "enduro")
    private val F1 = listOf("formule 1", "formula 1", "f1")
    private val AUTO = listOf(
        "rallye", "rally", "wrc", "nascar", "indycar", "indy 500", "dtm", "formule e", "formula e", "gt world challenge", "gt3",
        "supercars", "porsche supercup", "porsche carrera cup", "karting", "f2", "f3", "formule 2", "formule 3", "wtcr", "tcr",
        "rallycross", "world rx", "dakar", "extreme e", "trophee andros", "sports mecaniques", "auto moto",
    )
    private val FOOT = listOf(
        "football", "foot", "ligue 1", "ligue 2", "ligue des champions", "champions league", "ligue europa", "europa league",
        "conference league", "premier league", "liga", "laliga", "serie a", "bundesliga", "coupe de france", "coupe du monde",
        "mondial", "euro", "uefa", "fifa", "coupe de la ligue", "eredivisie", "liga portugal", "saudi pro league", "mls",
        "supercoupe", "trophee des champions", "national 1", "d1 arkema", "multiplex",
    )
    private val RUGBY = listOf("rugby", "top 14", "pro d2", "six nations", "6 nations", "champions cup", "challenge cup", "super rugby", "xv de france")
    private val TENNIS = listOf("tennis", "roland garros", "wimbledon", "atp", "wta", "open d australie", "us open", "coupe davis", "masters 1000", "rolex paris masters", "billie jean king cup")
    private val BASKET = listOf("basket", "basketball", "nba", "euroleague", "eurocup", "betclic elite", "wnba", "pro b")
    private val AUTRE = listOf(
        "handball", "cyclisme", "tour de france", "giro", "vuelta", "paris roubaix", "boxe", "ufc", "mma", "pfl", "golf", "ski",
        "biathlon", "natation", "athletisme", "nfl", "super bowl", "hockey", "nhl", "volley", "volleyball", "judo", "snooker",
        "flechettes", "darts", "equitation", "voile", "patinage", "jeux olympiques", "catch", "wwe", "padel", "baseball", "mlb", "sport",
    )

    /** Chaînes dédiées au sport : un programme sans mot-clé y est classé « Autres ». */
    private val SPORT_CHANNEL = listOf(
        "sport", "sports", "bein", "eurosport", "rmc sport", "equipe", "dazn", "infosport", "foot+", "golf+", "automoto",
        "motorsport", "canal+ foot", "canal+ sport 360", "ligue 1+",
    )

    /** Programmes qui ne sont pas des épreuves (infos, télé-achat…), même sur une chaîne de sport. */
    private val NOT_EVENT = listOf("journal", "jt", "meteo", "tele achat", "teleshopping", "programmes de la nuit", "fin des programmes", "pas d information")

    fun classify(title: String, desc: String, channelName: String): Sport? {
        val t = norm(title)
        if (has(t, NOT_EVENT)) return null
        val all = t + norm(desc.take(300))
        val ch = norm(channelName)
        return when {
            has(t, DRIFT) || has(all, DRIFT) -> Sport.AUTO
            has(t, ENDURANCE) -> Sport.ENDURANCE
            has(t, MOTO) -> Sport.MOTO
            has(t, F1) || (t.contains(" grand prix ") && has(all, F1)) -> Sport.F1
            has(t, AUTO) -> Sport.AUTO
            has(t, RUGBY) -> Sport.RUGBY
            has(t, TENNIS) -> Sport.TENNIS
            has(t, BASKET) -> Sport.BASKET
            has(t, FOOT) -> Sport.FOOT
            // Le titre ne dit rien (« Lens / Marseille ») : on regarde la description
            has(all, ENDURANCE) -> Sport.ENDURANCE
            has(all, MOTO) -> Sport.MOTO
            has(all, F1) -> Sport.F1
            has(all, AUTO) -> Sport.AUTO
            has(all, RUGBY) -> Sport.RUGBY
            has(all, TENNIS) -> Sport.TENNIS
            has(all, BASKET) -> Sport.BASKET
            has(all, FOOT) -> Sport.FOOT
            has(t, AUTRE) -> Sport.AUTRE
            has(ch, SPORT_CHANNEL) -> Sport.AUTRE
            else -> null
        }
    }

    /**
     * Événements en cours et à venir (jusqu'à [horizonMs]), regroupés quand plusieurs chaînes diffusent
     * le même programme à la même heure (FHD / UHD…), triés par heure de début.
     */
    fun events(
        guides: Sequence<Pair<String, List<Programme>>>, channelOf: (String) -> Channel?, shiftOf: (String) -> Long, now: Long, horizonMs: Long,
    ): List<SportEvent> {
        val found = LinkedHashMap<String, Triple<Sport, Programme, MutableList<Channel>>>()
        for ((key, list) in guides) {
            val ch = channelOf(key) ?: continue
            val shift = shiftOf(key)
            for (raw in list) {
                if (raw.stop + shift <= now || raw.start + shift > now + horizonMs) continue
                val p = if (shift == 0L) raw else raw.copy(start = raw.start + shift, stop = raw.stop + shift)
                if (p.stop - p.start < 20 * 60_000L) continue // flashs et brèves : pas des épreuves
                val sport = classify(p.title, p.desc, ch.rawName) ?: continue
                val id = norm(p.title).trim() + "@" + p.start
                val e = found[id]
                if (e == null) found[id] = Triple(sport, p, mutableListOf(ch)) else if (ch !in e.third) e.third.add(ch)
            }
        }
        return found.values
            .map { (s, p, chs) -> SportEvent(s, p, chs, p.start <= now) }
            .sortedWith(compareBy({ !it.live }, { it.programme.start }))
    }
}
