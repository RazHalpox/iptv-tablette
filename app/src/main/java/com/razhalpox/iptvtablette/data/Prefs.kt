package com.razhalpox.iptvtablette.data

import android.content.Context

/** Tout ce qui est mémorisé sur la tablette (playlist, favoris, reprises de lecture, réglages). */
class Prefs(context: Context) {
    /** Boîtier TV (Formuler…) plutôt que tablette. */
    private val isTv = com.razhalpox.iptvtablette.ui.isTvDevice(context)
    private val sp = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    private val resume = context.getSharedPreferences("reprises", Context.MODE_PRIVATE)
    /** À part : cette liste peut être longue, et « reprises » est réécrit toutes les 10 secondes pendant un film. */
    private val seenFile = context.getSharedPreferences("vus", Context.MODE_PRIVATE)
    private val historyFile = context.getSharedPreferences("historique", Context.MODE_PRIVATE)

    /** Toutes les playlists enregistrées. */
    var playlists: List<PlaylistConfig>
        get() {
            val raw = sp.getString("playlists", null)
            if (raw == null) {
                // ancienne version : une seule playlist
                return listOfNotNull(PlaylistConfig.fromJson(sp.getString("config", null)))
            }
            return try {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> PlaylistConfig.fromObject(o) } }
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(value) {
            val arr = org.json.JSONArray()
            value.forEach { arr.put(org.json.JSONObject(it.toJson())) }
            sp.edit().putString("playlists", arr.toString()).apply()
        }

    var activePlaylist: Int
        get() = sp.getInt("playlist_active", 0)
        set(value) = sp.edit().putInt("playlist_active", value).apply()

    // ----- Général -----
    var startOnLastChannel: Boolean
        get() = sp.getBoolean("demarrer_derniere", false)
        set(value) = sp.edit().putBoolean("demarrer_derniere", value).apply()

    /** Fréquence de mise à jour de la playlist, en heures. */
    var playlistUpdateHours: Int
        get() = sp.getInt("maj_playlist_h", 12)
        set(value) = sp.edit().putInt("maj_playlist_h", value).apply()

    /** Boîtier TV : il faut deux appuis sur Retour pour quitter l'appli. */
    var confirmExit: Boolean
        get() = sp.getBoolean("confirmer_sortie", isTv)
        set(value) = sp.edit().putBoolean("confirmer_sortie", value).apply()

    /** Lunar TV s'ouvre quand l'appareil s'allume. */
    var startOnBoot: Boolean
        get() = sp.getBoolean("demarrer_allumage", false)
        set(value) = sp.edit().putBoolean("demarrer_allumage", value).apply()

    /** Lunar TV s'ouvre quand le boîtier sort de veille. */
    var startOnWake: Boolean
        get() = sp.getBoolean("demarrer_reveil", false)
        set(value) = sp.edit().putBoolean("demarrer_reveil", value).apply()

    /** Touche Accueil pendant la lecture : la vidéo continue dans une petite fenêtre. */
    var pipOnHome: Boolean
        get() = sp.getBoolean("image_dans_image", false)
        set(value) = sp.edit().putBoolean("image_dans_image", value).apply()

    // ----- EPG -----
    var epgUpdateHours: Int
        get() = sp.getInt("maj_epg_h", 12)
        set(value) = sp.edit().putInt("maj_epg_h", value).apply()

    /** Nombre de jours passés gardés dans le guide (pour le replay). */
    var epgPastDays: Int
        get() = sp.getInt("epg_jours", 3)
        set(value) = sp.edit().putInt("epg_jours", value).apply()

    // ----- Apparence -----
    var textScale: Int
        get() = sp.getInt("taille_texte", 1)
        set(value) = sp.edit().putInt("taille_texte", value).apply()

    var accentIndex: Int
        get() = sp.getInt("couleur_theme", 0)
        set(value) = sp.edit().putInt("couleur_theme", value).apply()

    /** Catégories en tête de TV en direct : 1 = Toutes les chaînes, 2 = Favoris, 4 = Récentes (toutes par défaut). */
    var liveHeads: Int
        get() = sp.getInt("tetes_direct", 7)
        set(value) = sp.edit().putInt("tetes_direct", value).apply()

    var showChannelNumbers: Boolean
        get() = sp.getBoolean("numeros", false)
        set(value) = sp.edit().putBoolean("numeros", value).apply()

    /** Langue audio préférée : 0 comme le fichier, 1 français, 2 anglais (VO). */
    var audioLang: Int
        get() = sp.getInt("langue_audio", 1)
        set(value) = sp.edit().putInt("langue_audio", value).apply()
    /** Sous-titres : 0 comme le fichier, 1 désactivés, 2 en français, 3 en français si l'audio n'est pas en français. */
    var subtitleMode: Int
        get() = sp.getInt("sous_titres_auto", 3)
        set(value) = sp.edit().putInt("sous_titres_auto", value).apply()
    /** Opacité du guide TV et de la liste des chaînes, en % (100 = opaque). */
    var guideOpacity: Int
        get() = sp.getInt("opacite_guide", 100)
        set(value) = sp.edit().putInt("opacite_guide", value).apply()
    /** Génériques (TheIntroDB) : 0 = bouton « Passer », 1 = automatique, 2 = désactivé. */
    var skipIntroMode: Int
        get() = sp.getInt("passer_generique", 0)
        set(value) = sp.edit().putInt("passer_generique", value).apply()
    /** AFR : fréquence de la sortie HDMI calée sur la vidéo (boîtiers TV). */
    var afr: Boolean
        get() = sp.getBoolean("afr", false)
        set(value) = sp.edit().putBoolean("afr", value).apply()
    /** Épisode suivant automatique. */
    var autoNextEpisode: Boolean
        get() = sp.getBoolean("episode_suivant", true)
        set(value) = sp.edit().putBoolean("episode_suivant", value).apply()

    /** Tri des films et des séries (numéro du mode, voir SortMode). */
    var movieSort: Int
        get() = sp.getInt("tri_films", 0)
        set(value) = sp.edit().putInt("tri_films", value).apply()
    var seriesSort: Int
        get() = sp.getInt("tri_series", 0)
        set(value) = sp.edit().putInt("tri_series", value).apply()

    /** TV en direct affichée en vignettes (logos) au lieu d'une liste. */
    var liveGrid: Boolean
        get() = sp.getBoolean("chaines_en_vignettes", false)
        set(value) = sp.edit().putBoolean("chaines_en_vignettes", value).apply()

    var showNextProgramme: Boolean
        get() = sp.getBoolean("programme_suivant", true)
        set(value) = sp.edit().putBoolean("programme_suivant", value).apply()

    // ----- Lecteur -----
    /** Les commandes du lecteur se masquent après ce délai, en secondes. */
    var panelSeconds: Int
        get() = sp.getInt("masquage_s", 5)
        set(value) = sp.edit().putInt("masquage_s", value).apply()

    /** Heure affichée en permanence pendant la lecture. */
    var playerClock: Boolean
        get() = sp.getBoolean("horloge_lecteur", false)
        set(value) = sp.edit().putBoolean("horloge_lecteur", value).apply()

    /** Décalage du son, en millisecondes (positif : le son arrive plus tard). */
    var audioDelayMs: Int
        get() = sp.getInt("decalage_son", 0)
        set(value) = sp.edit().putInt("decalage_son", value).apply()

    /** Choisir la piste avec le plus de canaux (5.1, 7.1) quand il y en a plusieurs dans la bonne langue. */
    var preferSurround: Boolean
        get() = sp.getBoolean("son_multicanal", false)
        set(value) = sp.edit().putBoolean("son_multicanal", value).apply()

    /**
     * Son Dolby et DTS : 0 automatique (ExoPlayer l'envoie tel quel si l'ampli l'accepte, VLC le décode),
     * 1 envoyé tel quel avec les deux lecteurs, 2 toujours décodé par l'appareil.
     */
    var soundOutput: Int
        get() = sp.getInt("sortie_son", 0)
        set(value) = sp.edit().putInt("sortie_son", value).apply()

    /** Ouvrir dans une autre appli : 0 jamais, 1 films et séries, 2 tout. */
    var otherPlayer: Int
        get() = sp.getInt("autre_lecteur", 0)
        set(value) = sp.edit().putInt("autre_lecteur", value).apply()

    /** ExoPlayer : son décodé par l'appli (FFmpeg) plutôt que par l'appareil. */
    var softAudio: Boolean
        get() = sp.getBoolean("son_logiciel", false)
        set(value) = sp.edit().putBoolean("son_logiciel", value).apply()

    /** ExoPlayer : image décodée par le processeur plutôt que par la puce vidéo. */
    var softVideo: Boolean
        get() = sp.getBoolean("image_logicielle", false)
        set(value) = sp.edit().putBoolean("image_logicielle", value).apply()

    /** 0 petit, 1 moyen, 2 grand */
    var bufferSize: Int
        get() = sp.getInt("tampon", 1)
        set(value) = sp.edit().putInt("tampon", value).apply()

    /** Désentrelacement VLC : 0 désactivé, 1 standard (yadif, 25 i/s), 2 fluide (yadif2x, 50 i/s) */
    var deinterlaceMode: Int
        get() = sp.getInt("desentrelacement", if (isTv) 0 else 2)
        set(value) = sp.edit().putInt("desentrelacement", value).apply()

    /** Netteté VLC : 0 désactivée, 1 légère, 2 forte */
    var sharpenLevel: Int
        get() = sp.getInt("nettete", 0)
        set(value) = sp.edit().putInt("nettete", value).apply()

    var vlcHardware: Boolean
        get() = sp.getBoolean("vlc_materiel", true)
        set(value) = sp.edit().putBoolean("vlc_materiel", value).apply()

    // ----- Enregistrements et rappels -----
    /** Dossier des enregistrements (vide : mémoire de l'appareil). */
    var recordingDir: String
        get() = sp.getString("dossier_enregistrements", "") ?: ""
        set(value) = sp.edit().putString("dossier_enregistrements", value).apply()

    /** Minutes enregistrées avant et après un programme du guide. */
    var recordBefore: Int
        get() = sp.getInt("enregistrer_avant", 2)
        set(value) = sp.edit().putInt("enregistrer_avant", value).apply()
    var recordAfter: Int
        get() = sp.getInt("enregistrer_apres", 5)
        set(value) = sp.edit().putInt("enregistrer_apres", value).apply()

    /** Un rappel s'affiche tant de minutes avant le programme. */
    var reminderMinutes: Int
        get() = sp.getInt("rappel_minutes", 1)
        set(value) = sp.edit().putInt("rappel_minutes", value).apply()

    // ----- Commandes tactiles -----
    /** Glisser vertical sur l'image : 0 = volume (droite) et luminosité (gauche), 1 = changer de chaîne */
    var swipeMode: Int
        get() = sp.getInt("mode_glisser", 0)
        set(value) = sp.edit().putInt("mode_glisser", value).apply()

    /** Luminosité choisie dans le lecteur (-1 = celle du système). */
    var playerBrightness: Float
        get() = sp.getFloat("luminosite_lecteur", -1f)
        set(value) = sp.edit().putFloat("luminosite_lecteur", value).apply()

    var swipeInverted: Boolean
        get() = sp.getBoolean("glisser_inverse", false)
        set(value) = sp.edit().putBoolean("glisser_inverse", value).apply()

    /** Codes des touches « Guide » et « Favoris » apprises sur la télécommande (0 = touche standard). */
    var guideKey: Int
        get() = sp.getInt("touche_guide", 0)
        set(value) = sp.edit().putInt("touche_guide", value).apply()
    var favKey: Int
        get() = sp.getInt("touche_favoris", 0)
        set(value) = sp.edit().putInt("touche_favoris", value).apply()

    /** Autres touches apprises (action → code de la touche). */
    var otherKeys: Map<String, Int>
        get() = try {
            val o = org.json.JSONObject(sp.getString("autres_touches", "{}") ?: "{}")
            o.keys().asSequence().associateWith { o.optInt(it) }.filterValues { it != 0 }
        } catch (_: Exception) { emptyMap() }
        set(value) = sp.edit().putString("autres_touches", org.json.JSONObject(value as Map<*, *>).toString()).apply()

    var seekStepSeconds: Int
        get() = sp.getInt("saut_s", 10)
        set(value) = sp.edit().putInt("saut_s", value).apply()

    // ----- Contrôle parental -----
    var parentalPin: String
        get() = sp.getString("code_parental", "") ?: ""
        set(value) = sp.edit().putString("code_parental", value).apply()

    fun lockedCategories(scope: String, type: String): Set<String> =
        sp.getStringSet(scoped("verrou_$type", scope), emptySet())?.toSet() ?: emptySet()

    fun setLockedCategories(scope: String, type: String, ids: Set<String>) =
        sp.edit().putStringSet(writeKey("verrou_$type", scope), ids).apply()

    /**
     * Les catégories (ordre, masquées, verrouillées) sont propres à chaque playlist : les numéros de
     * catégorie de deux fournisseurs se ressemblent (1, 2, 3…). Les réglages d'avant (une seule
     * playlist à l'époque) restent à la playlist qui les utilisait.
     */
    private fun scoped(base: String, scope: String): String {
        if (scope.isEmpty()) return base
        val k = writeKey(base, scope)
        if (sp.contains(k)) return k
        var owner = sp.getString("categories_proprietaire", "") ?: ""
        if (owner.isEmpty()) {
            owner = scope
            sp.edit().putString("categories_proprietaire", scope).apply()
        }
        return if (owner == scope && sp.contains(base)) base else k
    }

    private fun writeKey(base: String, scope: String) = if (scope.isEmpty()) base else "${base}__$scope"

    /** Recopie le tri, les noms, les groupes et les verrous d'une playlist sous un nouvel identifiant (adresse ou compte modifié). */
    fun copyPlaylistSettings(from: String, to: String) {
        val all = sp.all
        val e = sp.edit()
        for (type in listOf("live", "movie", "series")) {
            for (base in listOf("ordre_$type", "noms_$type", "groupes_$type", "masquees_$type", "verrou_$type") + if (type == "live") listOf("chaines", "temps") else emptyList()) {
                val target = writeKey(base, to)
                if (target in all) continue // cette playlist a déjà ses propres réglages
                when (val v = all[scoped(base, from)]) {
                    is String -> e.putString(target, v)
                    is Set<*> -> e.putStringSet(target, v.filterIsInstance<String>().toSet())
                }
            }
        }
        e.apply()
    }

    /** Ce qu'on a changé sur les chaînes de cette playlist (voir [ChannelPrefs]). */
    fun channelPrefs(scope: String): ChannelPrefs = ChannelPrefs.fromJson(sp.getString(writeKey("chaines", scope), null))

    fun setChannelPrefs(scope: String, p: ChannelPrefs) =
        sp.edit().putString(writeKey("chaines", scope), p.toJson()).apply()

    /** Minutes passées sur chaque chaîne (tri « Les plus regardées »). */
    fun watchTimes(scope: String): Map<String, Int> = try {
        val o = org.json.JSONObject(sp.getString(writeKey("temps", scope), "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optInt(it) }
    } catch (_: Exception) { emptyMap() }

    fun setWatchTimes(scope: String, times: Map<String, Int>) =
        sp.edit().putString(writeKey("temps", scope), org.json.JSONObject(times as Map<*, *>).toString()).apply()

    /** Enlever « FR| » et compagnie au début des noms de chaînes. */
    var cleanNames: Boolean
        get() = sp.getBoolean("noms_propres", false)
        set(value) = sp.edit().putBoolean("noms_propres", value).apply()

    /** Dernières recherches, la plus récente en premier. */
    var searches: List<String>
        get() = (sp.getString("recherches", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(value) = sp.edit().putString("recherches", value.joinToString("\n")).apply()

    var favorites: Set<String>
        get() = sp.getStringSet("favoris", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("favoris", value).apply()

    /** Films, séries et épisodes vus (mêmes identifiants que les favoris et les reprises). */
    var seen: Set<String>
        get() = seenFile.getStringSet("vus", emptySet())?.toSet() ?: emptySet()
        set(value) = seenFile.edit().putStringSet("vus", value).apply()

    /** Dernières chaînes regardées, la plus récente en premier. */
    var recents: List<String>
        get() = sp.getString("recents", "")!!.split('\n').filter { it.isNotBlank() }
        set(value) = sp.edit().putString("recents", value.take(30).joinToString("\n")).apply()

    /** "ts" ou "m3u8" pour les chaînes Xtream. */
    var liveFormat: String
        get() = sp.getString("format", "ts") ?: "ts"
        set(value) = sp.edit().putString("format", value).apply()

    /** 0 = adapter, 1 = remplir, 2 = zoom */
    var resizeMode: Int
        get() = sp.getInt("resize", 0)
        set(value) = sp.edit().putInt("resize", value).apply()

    var lastLiveCategory: String
        get() = sp.getString("derniere_categorie", "") ?: ""
        set(value) = sp.edit().putString("derniere_categorie", value).apply()

    /** Ordre personnalisé des catégories ("live", "movie", "series"). */
    fun categoryOrder(scope: String, type: String): List<String> =
        (sp.getString(scoped("ordre_$type", scope), "") ?: "").split('\n').filter { it.isNotEmpty() }

    fun setCategoryOrder(scope: String, type: String, ids: List<String>) =
        sp.edit().putString(writeKey("ordre_$type", scope), ids.joinToString("\n")).apply()

    /** Noms personnalisés des catégories (id → nom), propres à la playlist. */
    fun categoryNames(scope: String, type: String): Map<String, String> = try {
        val o = org.json.JSONObject(sp.getString(scoped("noms_$type", scope), "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotBlank() }
    } catch (_: Exception) { emptyMap() }

    fun setCategoryNames(scope: String, type: String, names: Map<String, String>) =
        sp.edit().putString(writeKey("noms_$type", scope), org.json.JSONObject(names as Map<*, *>).toString()).apply()

    /** Groupes personnalisés (JSON : id, nom, clés des chaînes), propres à la playlist. */
    fun customGroupsJson(scope: String, type: String): String = sp.getString(scoped("groupes_$type", scope), "[]") ?: "[]"

    fun setCustomGroupsJson(scope: String, type: String, json: String) =
        sp.edit().putString(writeKey("groupes_$type", scope), json).apply()

    fun hiddenCategories(scope: String, type: String): Set<String> =
        sp.getStringSet(scoped("masquees_$type", scope), emptySet())?.toSet() ?: emptySet()

    fun setHiddenCategories(scope: String, type: String, ids: Set<String>) =
        sp.edit().putStringSet(writeKey("masquees_$type", scope), ids).apply()

    /** Chaînes qui ne marchent qu'avec l'autre format (TS / HLS). */
    var altFormatChannels: Set<String>
        get() = sp.getStringSet("format_alt", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("format_alt", value).apply()

    var subtitleStyle: SubtitleStyle
        get() = SubtitleStyle(
            size = sp.getInt("st_taille", 1),
            background = sp.getInt("st_fond", 0),
            color = sp.getInt("st_couleur", 0),
            edge = sp.getInt("st_contour", 0),
            bold = sp.getBoolean("st_gras", true),
            raised = sp.getBoolean("st_haut", false),
        )
        set(v) = sp.edit()
            .putInt("st_taille", v.size).putInt("st_fond", v.background).putInt("st_couleur", v.color)
            .putInt("st_contour", v.edge).putBoolean("st_gras", v.bold).putBoolean("st_haut", v.raised)
            .apply()

    /** Lecteur des chaînes : "auto", "exo" ou "vlc". */
    var liveEngine: String
        get() = sp.getString("moteur_direct", "auto") ?: "auto"
        set(value) = sp.edit().putString("moteur_direct", value).apply()

    /** Lecteur des films et séries : "exo" ou "vlc". */
    var vodEngine: String
        get() = sp.getString("moteur_vod", "exo") ?: "exo"
        set(value) = sp.edit().putString("moteur_vod", value).apply()

    /** Chaînes sur lesquelles VLC a fait planter l'appli : plus de bascule automatique vers VLC. */
    var vlcBlocked: Set<String>
        get() = sp.getStringSet("chaines_vlc_bloquees", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("chaines_vlc_bloquees", value).apply()

    /** Moteur choisi à la main pour une chaîne (« clé|vlc » ou « clé|exo ») : prioritaire sur tout le reste. */
    var channelEngines: Set<String>
        get() = sp.getStringSet("moteur_par_chaine", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("moteur_par_chaine", value).apply()

    /** Chaînes qui ont besoin de VLC (mode automatique). */
    var vlcChannels: Set<String>
        get() = sp.getStringSet("chaines_vlc", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("chaines_vlc", value).apply()

    var continueList: List<ContinueItem>
        get() = try {
            val arr = org.json.JSONArray(sp.getString("continuer", "[]"))
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> ContinueItem.fromJson(o) } }
        } catch (e: Exception) {
            emptyList()
        }
        set(value) {
            val arr = org.json.JSONArray()
            value.forEach { arr.put(it.toJson()) }
            sp.edit().putString("continuer", arr.toString()).apply()
        }

    /** Clé TMDB (tendances mondiales de l'accueil). */
    var tmdbKey: String
        get() = sp.getString("cle_tmdb", "") ?: ""
        set(value) = sp.edit().putString("cle_tmdb", value).apply()

    fun getResume(key: String): Long = resume.getLong(key, 0L)

    /** Dernier épisode regardé d'une série : son identifiant et s'il a été vu jusqu'au bout. */
    fun lastEpisode(seriesKey: String): Pair<String, Boolean>? {
        val v = resume.getString("dernier_ep:$seriesKey", null) ?: return null
        val id = v.substringBeforeLast('|')
        return if (id.isEmpty()) null else id to v.endsWith("|1")
    }

    fun setLastEpisode(seriesKey: String, episodeId: String, finished: Boolean) {
        resume.edit().putString("dernier_ep:$seriesKey", "$episodeId|${if (finished) 1 else 0}").apply()
    }

    /** Films et séries regardés, du plus récent au plus ancien. Null : jamais rempli (versions d'avant l'historique). */
    var history: List<Watched>?
        get() = historyFile.getString("historique", null)?.split('\n')?.mapNotNull { Watched.fromLine(it) }
        set(value) = historyFile.edit().putString("historique", value.orEmpty().joinToString("\n") { it.toLine() }).apply()

    /** Films commencés et séries dont un épisode a été lancé, sans date ni ordre. */
    fun startedBefore(): List<String> = resume.all.keys.mapNotNull { k ->
        if (k.startsWith("movie:")) k else k.removePrefix("dernier_ep:").takeIf { it != k }
    }

    /** La série repart de zéro. */
    fun forgetLastEpisode(seriesKey: String) = resume.edit().remove("dernier_ep:$seriesKey").apply()

    fun restoreResumes(positions: Map<String, Long>) {
        val e = resume.edit()
        positions.forEach { (k, v) -> e.putLong(k, v) }
        e.apply()
    }

    /** Oublie où on s'était arrêté dans ces vidéos. */
    fun forgetResumes(keys: Collection<String>) {
        val there = keys.filter { resume.contains(it) }
        if (there.isEmpty()) return
        val e = resume.edit()
        there.forEach { e.remove(it) }
        e.apply()
    }

    fun setResume(key: String, positionMs: Long, durationMs: Long) {
        val e = resume.edit()
        // Terminé (moins de 2 min restantes) ou à peine commencé : on oublie la position
        if (durationMs > 0 && (isFinished(positionMs, durationMs) || positionMs < 30_000)) e.remove(key)
        else e.putLong(key, positionMs)
        e.apply()
    }
}
