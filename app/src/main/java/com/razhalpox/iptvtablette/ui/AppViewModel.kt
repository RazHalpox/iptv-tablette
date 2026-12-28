package com.razhalpox.iptvtablette.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.razhalpox.iptvtablette.data.AccountInfo
import com.razhalpox.iptvtablette.data.Catalog
import com.razhalpox.iptvtablette.data.Category
import com.razhalpox.iptvtablette.data.Channel
import com.razhalpox.iptvtablette.data.ChannelNames
import com.razhalpox.iptvtablette.data.ChannelPrefs
import com.razhalpox.iptvtablette.data.ChannelSort
import com.razhalpox.iptvtablette.data.Chrono
import com.razhalpox.iptvtablette.data.Episode
import com.razhalpox.iptvtablette.data.ContinueItem
import com.razhalpox.iptvtablette.data.HomeBasis
import com.razhalpox.iptvtablette.data.HomeLists
import com.razhalpox.iptvtablette.data.HomeStore
import com.razhalpox.iptvtablette.data.Movie
import com.razhalpox.iptvtablette.data.MovieInfo
import com.razhalpox.iptvtablette.data.PlayRequest
import com.razhalpox.iptvtablette.data.PlaylistConfig
import com.razhalpox.iptvtablette.data.Prefs
import com.razhalpox.iptvtablette.data.Programme
import com.razhalpox.iptvtablette.data.RecEntry
import com.razhalpox.iptvtablette.data.RecRow
import com.razhalpox.iptvtablette.data.Recording
import com.razhalpox.iptvtablette.data.Recordings
import com.razhalpox.iptvtablette.data.Replay
import com.razhalpox.iptvtablette.data.Repository
import com.razhalpox.iptvtablette.data.SavedHome
import com.razhalpox.iptvtablette.data.Series
import com.razhalpox.iptvtablette.data.isFinished
import com.razhalpox.iptvtablette.data.SubtitleStyle
import com.razhalpox.iptvtablette.data.Tmdb
import com.razhalpox.iptvtablette.data.TrendItem
import com.razhalpox.iptvtablette.data.Watched
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Sauts proposés pour ◀ ▶ dans les films, séries et replays (secondes). */
val SEEK_STEPS = listOf(5, 10, 15, 20, 25, 30, 40, 50) + (1..10).map { it * 60 }
fun seekStepLabel(seconds: Int): String = if (seconds >= 60) "${seconds / 60}\u00A0min" else "$seconds\u00A0s"
/** En toutes lettres, pour la lecture d'écran. */
fun seekStepWords(seconds: Int): String =
    if (seconds >= 120) "${seconds / 60} minutes" else if (seconds >= 60) "1 minute" else "$seconds secondes"

/** Masquage automatique des commandes du lecteur (secondes). */
val PANEL_SECONDS = listOf(3, 5, 10, 15)

/** Actions du lecteur qu'on peut mettre sur une touche de la télécommande (le nom est enregistré). */
enum class RemoteAction(val label: String) {
    LAST_CHANNEL("Chaîne précédente"),
    CHANNEL_LIST("Liste des chaînes ou des épisodes"),
    MORE("Plus de fonctions"),
    TRACKS("Audio et sous-titres"),
    FORMAT("Format de l'image"),
    SLEEP("Minuterie de veille"),
    RECORD("Enregistrer la chaîne"),
    MULTI("Multi-écrans"),
}

/** Retour dans l'appli : pas de nouvelle vérification si la dernière a moins de 10 minutes. */
private const val UPDATE_RECHECK_MS = 10 * 60_000L
/** Appli laissée ouverte : une vérification par heure. */
private const val UPDATE_WATCH_MS = 60 * 60_000L
/** Appli laissée ouverte : une version refusée est proposée à nouveau après une demi-journée. */
private const val UPDATE_REMIND_MS = 12 * 60 * 60_000L
/** Attente avant chaque nouvel essai quand la vérification échoue (le dernier délai se répète). */
private val UPDATE_RETRY_MS = longArrayOf(5_000L, 15_000L, 30_000L, 60_000L, 5 * 60_000L)

/** Temps laissé à l'accueil qui vient de s'afficher, avant les mises à jour en arrière-plan. */
private const val HOME_FIRST_MS = 4_000L
/** Au-delà, les listes de TMDB (tendances, populaires…) sont redemandées. */
private const val TMDB_MAX_AGE_MS = 6 * 60 * 60_000L

/** Où en est la mise à jour de l'appli. */
sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data class Available(val info: com.razhalpox.iptvtablette.data.UpdateInfo) : UpdateState()
    data class Downloading(val info: com.razhalpox.iptvtablette.data.UpdateInfo, val progress: Float) : UpdateState()
    data class Ready(val info: com.razhalpox.iptvtablette.data.UpdateInfo, val file: java.io.File) : UpdateState()
    /** [info] : version dont le téléchargement a échoué, pour le relancer (null si c'est la vérification qui a échoué). */
    data class Failed(val message: String, val info: com.razhalpox.iptvtablette.data.UpdateInfo? = null) : UpdateState()
}

sealed class Screen {
    /** editIndex = -1 : nouvelle playlist, sinon modification de la playlist n° editIndex. */
    data class Setup(val editIndex: Int = -1) : Screen()
    data object Main : Screen()
    data class Player(val request: PlayRequest) : Screen()
    data class MovieDetail(val movie: Movie) : Screen()
    data class SeriesDetail(val series: Series) : Screen()
    data class Replay(val channel: Channel) : Screen()
    data class Actor(val person: com.razhalpox.iptvtablette.data.CastMember) : Screen()
    data class Similar(val movie: Movie? = null, val series: Series? = null) : Screen()
    /** Plusieurs chaînes à la fois. */
    data class Multi(val channel: Channel) : Screen()
}

/** Rubriques, dans l'ordre du menu. */
enum class Tab(val label: String) {
    HOME("Accueil"), SEARCH("Recherche"), LIVE("TV en direct"), SPORT("Sport"), MOVIES("Films"), SERIES("Séries"),
    FAVORITES("Favoris"), SETTINGS("Réglages")
}

const val CAT_ALL = "__all"
const val CAT_FAV = "__fav"
const val CAT_RECENT = "__recent"
/** Enregistrements et rappels, en tête de TV en direct dès qu'il y en a. */
const val CAT_REC = "__rec"
/** Préfixe des éléments « chaîne de la liste » pour le retour de la sélection (voir returnFocus). */
const val FROM_LIVE = "live/"
/** Même chose pour un épisode de la fiche série. */
const val FROM_EPISODE = "ep/"
/** Même chose pour les affiches des rubriques Films et Séries. */
const val FROM_MOVIES = "gm/"
const val FROM_SERIES = "gs/"
/** Préfixe des groupes de chaînes créés par l'utilisateur. */
const val GRP_PREFIX = "grp:"

data class CustomGroup(val id: String, val name: String, val keys: List<String>)
const val CAT_NEW = "__new"
/** Films ou séries regardés dernièrement. */
const val CAT_HIST = "__hist"

/** Longueur de l'historique : autant de films, et autant de séries. */
private const val HISTORY_MAX = 200

private val EPISODE_LABEL = Regex("""Saison\D(\d+)\D+(\d+)""")
/** « S2 É7 », d'après « Saison 2 · Épisode 7 · Titre ». */
private fun shortEpisode(label: String): String = EPISODE_LABEL.find(label)?.let { "S${it.groupValues[1]} É${it.groupValues[2]}" }.orEmpty()

/** « Films avec Tom Cruise », dit à la voix : on ne garde que le nom. */
private val ACTOR_WORDS = Regex("^(?:(?:les |des )?(?:films?|séries?) (?:avec|de) |avec |acteur |actrice )", RegexOption.IGNORE_CASE)

const val TYPE_LIVE = "live"
const val TYPE_MOVIE = "movie"
const val TYPE_SERIES = "series"

class SearchResults(val channels: List<Channel>, val movies: List<Movie>, val series: List<Series>)

/** Catégorie de films ou de séries (la catégorie ouverte, Favoris, Derniers ajouts…) à laquelle limiter une recherche. */
data class CategoryScope(val type: String, val id: String, val name: String)

/**
 * Acteurs trouvés par leur nom. [best] : celui qu'on cherche sûrement, avec ses [movies] et ses [series] présents dans la
 * playlist ; [sure] : son nom a été tapé en entier ou presque, il passe avant les titres.
 */
class PeopleResults(
    val people: List<com.razhalpox.iptvtablette.data.CastMember>, val best: com.razhalpox.iptvtablette.data.CastMember?,
    val movies: List<Movie>, val series: List<Series>, val sure: Boolean,
)

/** Tri des grilles de films et de séries. */
enum class SortMode(val label: String) {
    DEFAULT("Par défaut"), ADDED("Ajout récent"), RATING("Note"), YEAR("Année"), AZ("A → Z")
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val repo = Repository(app)

    var playlists by mutableStateOf(prefs.playlists)
        private set
    var activeIndex by mutableStateOf(prefs.activePlaylist.coerceIn(0, (prefs.playlists.size - 1).coerceAtLeast(0)))
        private set
    var config by mutableStateOf(playlists.getOrNull(activeIndex))
        private set
    /** Accueil de la dernière fois, lu pendant que l'appli se prépare. */
    private var lastHome: FutureTask<SavedHome?>? = config?.let { readLastHome(it) }
    var account by mutableStateOf<AccountInfo?>(null)
        private set
    var catalog by mutableStateOf<Catalog?>(null)
        private set
    var loadingMessage by mutableStateOf<String?>(null)
        private set
    /** La playlist arrive : l'accueil de la dernière fois est peut-être déjà à l'écran, le reste de l'appli l'attend. */
    var catalogLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var epg by mutableStateOf<Map<String, List<Programme>>>(emptyMap())
        private set
    var epgLoading by mutableStateOf(false)
        private set
    /** Augmente quand on valide une rubrique du menu à la télécommande : l'écran place alors la sélection dans son contenu. */
    var focusContent by androidx.compose.runtime.mutableIntStateOf(0)
    /** Dernière valeur de [focusContent] déjà prise en compte (la sélection n'est placée qu'une fois par validation). */
    var focusContentDone = 0

    var favorites by mutableStateOf(prefs.favorites)
        private set
    var recents by mutableStateOf(prefs.recents)
        private set
    var recordingDir by mutableStateOf(prefs.recordingDir)
        private set
    fun setRecordingDirPref(v: String) { recordingDir = v; prefs.recordingDir = v }
    var recordBefore by mutableStateOf(prefs.recordBefore)
        private set
    fun setRecordBeforePref(v: Int) { recordBefore = v; prefs.recordBefore = v }
    var recordAfter by mutableStateOf(prefs.recordAfter)
        private set
    fun setRecordAfterPref(v: Int) { recordAfter = v; prefs.recordAfter = v }
    var reminderMinutes by mutableStateOf(prefs.reminderMinutes)
        private set
    fun setReminderMinutesPref(v: Int) { reminderMinutes = v; prefs.reminderMinutes = v; Recordings.sync() }

    var liveFormat by mutableStateOf(prefs.liveFormat)
        private set
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set

    // Noms et groupes personnalisés de la TV en direct (déclarés tôt : lus dès le chargement du catalogue)
    var catNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var customGroups by mutableStateOf<List<CustomGroup>>(emptyList())
        private set
    var catOrders by mutableStateOf(
        listOf(TYPE_LIVE, TYPE_MOVIE, TYPE_SERIES).associateWith { prefs.categoryOrder(catScope(), it) }
    )
        private set
    var catHidden by mutableStateOf(
        listOf(TYPE_LIVE, TYPE_MOVIE, TYPE_SERIES).associateWith { prefs.hiddenCategories(catScope(), it) }
    )
        private set
    private var altFormats = prefs.altFormatChannels

    var subtitleStyle by mutableStateOf(prefs.subtitleStyle)
        private set

    fun updateSubtitleStyle(s: SubtitleStyle) {
        subtitleStyle = s
        prefs.subtitleStyle = s
    }

    var liveEngine by mutableStateOf(prefs.liveEngine)
        private set
    var vodEngine by mutableStateOf(prefs.vodEngine)
        private set
    private var vlcChannels = prefs.vlcChannels

    fun setLiveEnginePref(e: String) {
        liveEngine = e
        prefs.liveEngine = e
    }

    fun setVodEnginePref(e: String) {
        vodEngine = e
        prefs.vodEngine = e
    }

    fun channelNeedsVlc(ch: Channel): Boolean = ch.key in vlcChannels && ch.key !in vlcBlocked

    /** VLC a fait planter l'appli sur cette chaîne : on ne bascule plus vers lui automatiquement. */
    var vlcBlocked by mutableStateOf(prefs.vlcBlocked)
        private set
    fun vlcBlockedFor(ch: Channel) = ch.key in vlcBlocked

    /** Message affiché au démarrage si l'appli s'est fermée brutalement la dernière fois. */
    var crashMessage by mutableStateOf<String?>(null)

    /** Chaînes pour lesquelles VLC a dû passer en mode performance (pour cette session). */
    private val vlcPerfChannels = HashSet<String>()
    fun channelNeedsVlcPerf(ch: Channel) = ch.key in vlcPerfChannels
    fun rememberVlcPerf(ch: Channel) { vlcPerfChannels.add(ch.key) }

    /** Chaîne affichée pour chaque lecture en cours (pour y revenir après l'écran Replay). */
    val liveIndexMemory = java.util.IdentityHashMap<PlayRequest, Int>()

    /** Moteur choisi à la main pour chaque chaîne (retenu quel que soit le réglage général). */
    private var channelEngines: Map<String, Boolean> =
        prefs.channelEngines.mapNotNull { e -> e.substringBeforeLast('|', "").takeIf { it.isNotEmpty() }?.let { it to (e.substringAfterLast('|') == "vlc") } }.toMap()

    /** true = VLC, false = ExoPlayer, null = pas de choix manuel pour cette chaîne. */
    fun manualEngineFor(ch: Channel): Boolean? = channelEngines[ch.key]

    /** Choix fait avec le bouton EXO/VLC : retenu pour cette chaîne, et VLC n'est plus « interdit » si on le choisit soi-même. */
    fun setManualEngine(ch: Channel, vlc: Boolean) {
        channelEngines = channelEngines + (ch.key to vlc)
        prefs.channelEngines = channelEngines.map { (k, v) -> k + "|" + (if (v) "vlc" else "exo") }.toSet()
        if (vlc && ch.key in vlcBlocked) { vlcBlocked = vlcBlocked - ch.key; prefs.vlcBlocked = vlcBlocked }
        rememberVlcChannel(ch, vlc)
    }

    fun rememberVlcChannel(ch: Channel, vlc: Boolean) {
        val n = if (vlc) vlcChannels + ch.key else vlcChannels - ch.key
        if (n != vlcChannels) {
            vlcChannels = n
            prefs.vlcChannels = n
        }
    }

    // ---------- Réglages ----------
    var startOnLastChannel by mutableStateOf(prefs.startOnLastChannel)
        private set
    var playlistUpdateHours by mutableStateOf(prefs.playlistUpdateHours)
        private set
    var epgUpdateHours by mutableStateOf(prefs.epgUpdateHours)
        private set
    var epgPastDays by mutableStateOf(prefs.epgPastDays)
        private set
    var textScale by mutableStateOf(prefs.textScale)
        private set
    var accentIndex by mutableStateOf(prefs.accentIndex)
        private set
    var showChannelNumbers by mutableStateOf(prefs.showChannelNumbers)
        private set
    var showNextProgramme by mutableStateOf(prefs.showNextProgramme)
        private set
    var bufferSize by mutableStateOf(prefs.bufferSize)
        private set
    var deinterlaceMode by mutableStateOf(prefs.deinterlaceMode)
        private set
    var sharpenLevel by mutableStateOf(0)
        private set

    fun setDeinterlacePref(v: Int) { deinterlaceMode = v; prefs.deinterlaceMode = v }
    var vlcHardware by mutableStateOf(prefs.vlcHardware)
        private set
    var swipeMode by mutableStateOf(prefs.swipeMode)
        private set
    fun setSwipeModePref(v: Int) { swipeMode = v; prefs.swipeMode = v }

    var swipeInverted by mutableStateOf(prefs.swipeInverted)
        private set
    // ---- Touches de la télécommande apprises dans les réglages ----
    var guideKeyCode by androidx.compose.runtime.mutableIntStateOf(prefs.guideKey)
        private set
    var favKeyCode by androidx.compose.runtime.mutableIntStateOf(prefs.favKey)
        private set
    fun setGuideKeyPref(code: Int) { guideKeyCode = code; prefs.guideKey = code }
    fun setFavKeyPref(code: Int) { favKeyCode = code; prefs.favKey = code }
    fun isGuideKey(code: Int) = code == android.view.KeyEvent.KEYCODE_GUIDE || (guideKeyCode != 0 && code == guideKeyCode)
    fun isFavKey(code: Int) = code == android.view.KeyEvent.KEYCODE_BOOKMARK || (favKeyCode != 0 && code == favKeyCode)

    /** Touches apprises pour les autres actions (0 ou absente : aucune). */
    var otherKeys by mutableStateOf(prefs.otherKeys)
        private set
    fun setOtherKey(a: RemoteAction, code: Int) {
        // Une touche ne fait qu'une chose : on la retire de l'action qui l'utilisait
        val rest = otherKeys.filterValues { it != code } - a.name
        otherKeys = if (code == 0) rest else rest + (a.name to code)
        prefs.otherKeys = otherKeys
    }
    fun remoteAction(code: Int): RemoteAction? {
        if (code == android.view.KeyEvent.KEYCODE_LAST_CHANNEL) return RemoteAction.LAST_CHANNEL
        val name = otherKeys.entries.firstOrNull { it.value == code }?.key ?: return null
        return RemoteAction.entries.firstOrNull { it.name == name }
    }

    // Un ancien choix qui n'est plus proposé (15 s) passe au saut juste au-dessus
    var seekStepSeconds by mutableStateOf(SEEK_STEPS.firstOrNull { it >= prefs.seekStepSeconds } ?: SEEK_STEPS.last())
        private set
    var defaultResize by mutableStateOf(prefs.resizeMode)
        private set
    var epgUpdatedAt by mutableStateOf(0L)
        private set

    fun setStartOnLastChannelPref(v: Boolean) { startOnLastChannel = v; prefs.startOnLastChannel = v }
    var confirmExit by mutableStateOf(prefs.confirmExit)
        private set
    fun setConfirmExitPref(v: Boolean) { confirmExit = v; prefs.confirmExit = v }
    var startOnBoot by mutableStateOf(prefs.startOnBoot)
        private set
    fun setStartOnBootPref(v: Boolean) { startOnBoot = v; prefs.startOnBoot = v }
    var startOnWake by mutableStateOf(prefs.startOnWake)
        private set
    fun setStartOnWakePref(v: Boolean) {
        startOnWake = v
        prefs.startOnWake = v
        com.razhalpox.iptvtablette.Autostart.updateWakeWatch(getApplication())
    }
    var pipOnHome by mutableStateOf(prefs.pipOnHome)
        private set
    fun setPipOnHomePref(v: Boolean) { pipOnHome = v; prefs.pipOnHome = v }
    /** La vidéo tourne dans une petite fenêtre, par-dessus les autres applis. */
    var inPip by mutableStateOf(false)
    /** On sort de l'appli pour en ouvrir une autre (autre lecteur, fichier…) : pas de petite fenêtre. */
    var leaving = false
    var panelSeconds by mutableStateOf(prefs.panelSeconds)
        private set
    fun setPanelSecondsPref(v: Int) { panelSeconds = v; prefs.panelSeconds = v }
    var playerClock by mutableStateOf(prefs.playerClock)
        private set
    fun setPlayerClockPref(v: Boolean) { playerClock = v; prefs.playerClock = v }
    var audioDelayMs by mutableStateOf(prefs.audioDelayMs)
        private set
    fun setAudioDelayPref(v: Int) { audioDelayMs = v.coerceIn(-2000, 2000); prefs.audioDelayMs = audioDelayMs }
    var preferSurround by mutableStateOf(prefs.preferSurround)
        private set
    fun setPreferSurroundPref(v: Boolean) { preferSurround = v; prefs.preferSurround = v }
    var soundOutput by mutableStateOf(prefs.soundOutput)
        private set
    fun setSoundOutputPref(v: Int) { soundOutput = v; prefs.soundOutput = v }
    var otherPlayer by mutableStateOf(prefs.otherPlayer)
        private set
    fun setOtherPlayerPref(v: Int) { otherPlayer = v; prefs.otherPlayer = v }
    var softAudio by mutableStateOf(prefs.softAudio)
        private set
    fun setSoftAudioPref(v: Boolean) { softAudio = v; prefs.softAudio = v }
    var softVideo by mutableStateOf(prefs.softVideo)
        private set
    fun setSoftVideoPref(v: Boolean) { softVideo = v; prefs.softVideo = v }
    fun setPlaylistUpdateHoursPref(v: Int) { playlistUpdateHours = v; prefs.playlistUpdateHours = v; applyRepoSettings() }
    fun setEpgUpdateHoursPref(v: Int) { epgUpdateHours = v; prefs.epgUpdateHours = v; applyRepoSettings() }
    fun setEpgPastDaysPref(v: Int) { epgPastDays = v; prefs.epgPastDays = v; applyRepoSettings() }
    fun setTextScalePref(v: Int) { textScale = v; prefs.textScale = v }
    fun setAccentPref(v: Int) { accentIndex = v; prefs.accentIndex = v; applyAccent(v) }
    fun setShowChannelNumbersPref(v: Boolean) { showChannelNumbers = v; prefs.showChannelNumbers = v }

    /** Catégories affichées en tête de TV en direct (1 Toutes les chaînes, 2 Favoris, 4 Récentes). */
    var liveHeads by androidx.compose.runtime.mutableIntStateOf(prefs.liveHeads)
        private set
    fun setLiveHeadPref(bit: Int, on: Boolean) {
        liveHeads = if (on) liveHeads or bit else liveHeads and bit.inv()
        prefs.liveHeads = liveHeads
    }
    fun setShowNextProgrammePref(v: Boolean) { showNextProgramme = v; prefs.showNextProgramme = v }
    var liveGrid by mutableStateOf(prefs.liveGrid)
        private set
    fun setLiveGridPref(v: Boolean) { liveGrid = v; prefs.liveGrid = v }
    fun setBufferSizePref(v: Int) { bufferSize = v; prefs.bufferSize = v }
    fun setVlcHardwarePref(v: Boolean) { vlcHardware = v; prefs.vlcHardware = v }
    fun setSwipeInvertedPref(v: Boolean) { swipeInverted = v; prefs.swipeInverted = v }
    fun setSeekStepPref(v: Int) { seekStepSeconds = v; prefs.seekStepSeconds = v }
    fun setDefaultResizePref(v: Int) { defaultResize = v; prefs.resizeMode = v }

    private fun applyRepoSettings() {
        // 0 = à chaque lancement : le lancement affiche ce qui est enregistré, puis met à jour (voir refresh)
        repo.catalogMaxAgeMs = if (playlistUpdateHours == 0) Long.MAX_VALUE else playlistUpdateHours * 3600_000L
        repo.epgMaxAgeMs = if (epgUpdateHours == 0) Long.MAX_VALUE else epgUpdateHours * 3600_000L
        repo.epgPastDays = epgPastDays
    }

    /** Oublie les chaînes mémorisées pour VLC et pour l'autre format. */
    fun resetChannelMemory() {
        vlcChannels = emptySet(); prefs.vlcChannels = emptySet()
        altFormats = emptySet(); prefs.altFormatChannels = emptySet()
        channelEngines = emptyMap(); prefs.channelEngines = emptySet()
    }

    // ---------- Contrôle parental ----------
    var parentalPin by mutableStateOf(prefs.parentalPin)
        private set
    var catLocked by mutableStateOf(
        listOf(TYPE_LIVE, TYPE_MOVIE, TYPE_SERIES).associateWith { prefs.lockedCategories(catScope(), it) }
    )
        private set
    /** Déverrouillé avec le code pour cette session. */
    var parentalUnlocked by mutableStateOf(false)
        private set

    fun setPin(pin: String) {
        parentalPin = pin
        prefs.parentalPin = pin
        if (pin.isEmpty()) parentalUnlocked = false
    }

    fun checkPin(pin: String): Boolean = parentalPin.isNotEmpty() && pin == parentalPin

    fun unlockParental(pin: String): Boolean {
        if (!checkPin(pin)) return false
        parentalUnlocked = true
        rematchHome()
        return true
    }

    fun relockParental() {
        parentalUnlocked = false
        rematchHome()
    }

    fun setCategoryLocked(type: String, id: String, locked: Boolean) {
        val cur = catLocked[type].orEmpty()
        val n = if (locked) cur + id else cur - id
        catLocked = catLocked + (type to n)
        prefs.setLockedCategories(catScope(), type, n)
        if (type == TYPE_MOVIE || type == TYPE_SERIES) rematchHome()
    }

    private class EffHidden(val hidden: Set<String>, val locked: Set<String>, val result: Set<String>)
    private val effHiddenCache = java.util.concurrent.ConcurrentHashMap<String, EffHidden>() // lu aussi en arrière-plan

    /** Catégories à ne pas montrer : masquées + verrouillées (si le contrôle parental est actif). */
    fun effectiveHidden(type: String): Set<String> {
        val hidden = catHidden[type].orEmpty()
        val locked = if (parentalPin.isNotEmpty() && !parentalUnlocked) catLocked[type].orEmpty() else emptySet()
        if (locked.isEmpty()) return hidden
        val c = effHiddenCache[type]
        if (c != null && c.hidden === hidden && c.locked === locked) return c.result
        val r = hidden + locked
        effHiddenCache[type] = EffHidden(hidden, locked, r)
        return r
    }

    // ---------- Mises à jour de l'appli ----------
    var updateState by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var updateBannerHidden by mutableStateOf(false)
    /** Fenêtre « nouvelle version » affichée d'elle-même quand une mise à jour est trouvée au lancement. */
    var updateDialog by mutableStateOf(false)
    private var promptedVersion = 0L
    private var promptedAt = 0L
    /** Dernière vérification réussie (temps depuis l'allumage) ; 0 à chaque lancement, qui vérifie donc toujours. */
    private var lastUpdateCheck = 0L

    private val installedVersion: Long = try {
        val pm = app.packageManager
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(app.packageName, 0))
    } catch (e: Exception) {
        0L
    }


    /**
     * Surveille les nouvelles versions tant que l'appli est à l'écran : à chaque ouverture, puis toutes les heures.
     * Si GitHub ne répond pas (boîtier réveillé avant le Wi-Fi…), on réessaie au lieu d'abandonner sans rien dire.
     */
    suspend fun watchUpdates() {
        var failures = 0
        while (true) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (lastUpdateCheck == 0L || now - lastUpdateCheck >= UPDATE_RECHECK_MS) {
                try {
                    showUpdate(com.razhalpox.iptvtablette.data.Updater.latest(installedVersion), manual = false)
                    failures = 0
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    delay(UPDATE_RETRY_MS[failures.coerceAtMost(UPDATE_RETRY_MS.lastIndex)])
                    failures++
                    continue
                }
            }
            delay(UPDATE_WATCH_MS)
        }
    }

    /** Bouton « Vérifier maintenant » des réglages : le résultat s'affiche toujours, erreur comprise. */
    fun checkForUpdate() {
        if (updateState is UpdateState.Checking || updateState is UpdateState.Downloading || updateState is UpdateState.Ready) return
        viewModelScope.launch {
            updateState = UpdateState.Checking
            try {
                showUpdate(com.razhalpox.iptvtablette.data.Updater.latest(installedVersion), manual = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                updateState = UpdateState.Failed(com.razhalpox.iptvtablette.data.friendlyNetError(e, "Vérification impossible."))
            }
        }
    }

    private fun showUpdate(info: com.razhalpox.iptvtablette.data.UpdateInfo?, manual: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        lastUpdateCheck = now
        val current = updateState
        if (current is UpdateState.Downloading) return
        if (info == null) {
            updateState = UpdateState.UpToDate
            return
        }
        val ready = current is UpdateState.Ready && current.info.versionCode == info.versionCode
        if (!ready) updateState = UpdateState.Available(info)
        if (manual) {
            updateBannerHidden = false
        } else if (info.versionCode != promptedVersion || now - promptedAt >= UPDATE_REMIND_MS) {
            // Après « Plus tard », on laisse tranquille jusqu'au prochain lancement (ou une demi-journée si l'appli reste ouverte)
            promptedVersion = info.versionCode
            promptedAt = now
            updateBannerHidden = false
            if (!ready) updateDialog = true
        }
    }

    fun downloadUpdate() {
        val info = when (val s = updateState) {
            is UpdateState.Available -> s.info
            is UpdateState.Failed -> s.info ?: return
            else -> return
        }
        viewModelScope.launch {
            val file = java.io.File(getApplication<Application>().cacheDir, "maj/LunarTV-${info.versionName.replace(Regex("[^0-9A-Za-z.]+"), "_")}.apk")
            try {
                updateState = UpdateState.Downloading(info, 0f)
                com.razhalpox.iptvtablette.data.Updater.download(info, file) { p ->
                    updateState = UpdateState.Downloading(info, p)
                }
                updateState = UpdateState.Ready(info, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                updateState = UpdateState.Failed(com.razhalpox.iptvtablette.data.friendlyNetError(e, "Téléchargement impossible."), info)
            }
        }
    }

    /** Rubrique affichée. */
    var tab: Tab
        get() = shownTab
        set(t) { shownTab = t; tabPicks++ }
    private var shownTab by mutableStateOf(Tab.HOME)

    /** Change à chaque rubrique choisie, même si c'est déjà la bonne : une recherche laissée ouverte dans Films ou Séries se referme. */
    var tabPicks by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    var liveCategory by mutableStateOf(prefs.lastLiveCategory.ifBlank { CAT_ALL })
    /** Façon TiviMate : dans TV en direct, Films et Séries, le menu de gauche s'efface au profit des catégories. */
    var railCollapsed by mutableStateOf(false)

    var movieCategory by mutableStateOf(CAT_ALL)
    var seriesCategory by mutableStateOf(CAT_ALL)

    // ---------- Tri des films et séries ----------
    var movieSort by mutableStateOf(SortMode.entries.getOrElse(prefs.movieSort) { SortMode.DEFAULT })
        private set
    var seriesSort by mutableStateOf(SortMode.entries.getOrElse(prefs.seriesSort) { SortMode.DEFAULT })
        private set
    fun setMovieSortPref(m: SortMode) { movieSort = m; prefs.movieSort = m.ordinal }
    fun setSeriesSortPref(m: SortMode) { seriesSort = m; prefs.seriesSort = m.ordinal }

    fun sortMovies(list: List<Movie>, mode: SortMode): List<Movie> = when (mode) {
        SortMode.DEFAULT -> list
        SortMode.ADDED -> list.sortedByDescending { it.added }
        SortMode.RATING -> list.sortedByDescending { ratingValue(it.rating) ?: -1.0 }
        SortMode.YEAR -> list.sortedWith(compareByDescending<Movie> { it.year }.thenByDescending { it.added })
        SortMode.AZ -> list.map { it to Tmdb.norm(it.name) }.sortedBy { it.second }.map { it.first }
    }

    fun sortSeries(list: List<Series>, mode: SortMode): List<Series> = when (mode) {
        SortMode.DEFAULT -> list
        SortMode.ADDED -> list.sortedByDescending { it.added }
        SortMode.RATING -> list.sortedByDescending { ratingValue(it.rating) ?: -1.0 }
        SortMode.YEAR -> list.sortedWith(compareByDescending<Series> { it.year }.thenByDescending { it.added })
        SortMode.AZ -> list.map { it to Tmdb.norm(it.name) }.sortedBy { it.second }.map { it.first }
    }

    val stack = mutableStateListOf<Screen>()

    // Index construits une fois le catalogue chargé
    private var channelsByCat: Map<String, List<Channel>> = emptyMap()
    private var moviesByCat: Map<String, List<Movie>> = emptyMap()
    private var seriesByCat: Map<String, List<Series>> = emptyMap()
    private var channelByKey: Map<String, Channel> = emptyMap()
    private var movieByKeyMap: Map<String, Movie> = emptyMap()
    private var seriesByKeyMap: Map<String, Series> = emptyMap()
    private var newestMovies: List<Movie> = emptyList()

    val current: Screen get() = stack.lastOrNull() ?: Screen.Main

    /** Élément ouvert pour arriver à chaque écran de la pile (boîtier TV : la sélection y revient au retour). */
    private val openedFrom = java.util.IdentityHashMap<Screen, String>()
    /** Élément qui doit reprendre la sélection maintenant qu'on revient en arrière (null : rien de particulier). */
    var returnTo by mutableStateOf<String?>(null)

    /** Ouvre un écran. [from] : identifiant de l'élément sur lequel on a appuyé (voir returnFocus). */
    fun navigate(s: Screen, from: String? = null) {
        if (s is Screen.Player && openedElsewhere(s.request)) return
        returnTo = null
        if (from != null) openedFrom[s] = from
        stack.add(s)
    }

    /** Réglage « Toujours ouvrir dans une autre appli » : vrai si la vidéo y est partie. */
    private fun openedElsewhere(r: PlayRequest): Boolean {
        val (url, title) = when (r) {
            is PlayRequest.Vod -> if (otherPlayer == 0 || r.url.startsWith("file:")) return false else r.url to r.title
            is PlayRequest.Live -> {
                val ch = r.channels.getOrNull(r.index)
                if (otherPlayer != 2 || r.guide || ch == null) return false
                liveUrl(ch, prefersAltFormat(ch)) to ch.name
            }
        }
        return com.razhalpox.iptvtablette.player.openInOtherPlayer(getApplication<Application>(), url, title) == null
    }

    /** Revient à l'écran précédent. */
    fun back(): Boolean {
        if (stack.size > 1) {
            val removed = stack.removeAt(stack.lastIndex)
            var from = openedFrom.remove(removed)
            if (removed is Screen.Player) {
                // En direct, on a pu zapper : la sélection revient sur la dernière chaîne regardée
                val zapped = liveIndexMemory.remove(removed.request)
                val live = removed.request as? PlayRequest.Live
                if (from != null && from.startsWith(FROM_LIVE) && zapped != null) {
                    live?.channels?.getOrNull(zapped)?.let { from = FROM_LIVE + it.key }
                }
            }
            returnTo = from
            return true
        }
        return false
    }

    // ---------- Playlist ----------

    private var connectJob: kotlinx.coroutines.Job? = null

    /** « Annuler » pendant la connexion : la playlist n'est pas ajoutée quand même un peu plus tard. */
    fun cancelConnect() {
        val job = connectJob?.takeIf { it.isActive } ?: return
        job.cancel()
        connectJob = null
        loadingMessage = null
        // La playlist en cours avait peut-être été interrompue : on la recharge (depuis le cache)
        if (config != null && catalog == null) refresh(force = false)
    }

    fun connect(input: PlaylistConfig, editIndex: Int = -1) {
        // Un ancien chargement de playlist encore en cours ne sert plus à rien
        refreshJob?.cancel()
        connectJob?.cancel()
        catalogLoading = false
        connectJob = viewModelScope.launch {
            error = null
            loadingMessage = "Connexion…"
            val gen = ++loadGeneration
            try {
                val c = repo.normalize(input)
                val acc = if (c.isXtream) repo.checkAccount(c) else null
                val cat = repo.loadCatalog(c, force = true) { loadingMessage = it }
                val list = playlists.toMutableList()
                val idx = if (editIndex in list.indices) {
                    // Nouvelle adresse ou nouvel identifiant : le tri, les groupes et les reprises suivent
                    moveSettings(list[editIndex], c)
                    list[editIndex] = c
                    editIndex
                } else {
                    list.add(c)
                    list.lastIndex
                }
                playlists = list
                prefs.playlists = list
                activeIndex = idx
                prefs.activePlaylist = idx
                if (config?.cacheId() != c.cacheId()) {
                    catalog = null
                    clearHome()
                }
                config = c
                reloadCategoryPrefs()
                account = acc // seulement une fois la playlist vraiment chargée
                epg = emptyMap()
                setCatalog(withContext(Dispatchers.Default) { prepare(cat) })
                liveCategory = CAT_ALL
                stack.clear()
                liveIndexMemory.clear()
                stack.add(Screen.Main)
                tab = Tab.HOME
                loadingMessage = null
                // Nouvelle playlist : bilan puis tri des catégories
                if (editIndex == -1) sortWizard = 1
                loadEpg(force = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = com.razhalpox.iptvtablette.data.friendlyNetError(e, "Connexion impossible")
            } finally {
                if (gen == loadGeneration) loadingMessage = null
            }
        }
    }

    /**
     * Playlist modifiée (le fournisseur a changé d'adresse, par exemple) : ses réglages sont rangés sous un
     * identifiant tiré du serveur et de l'utilisateur, on les recopie donc sous le nouveau.
     */
    private fun moveSettings(old: PlaylistConfig, new: PlaylistConfig) {
        val from = old.cacheId()
        val to = new.cacheId()
        if (from == to) return
        prefs.copyPlaylistSettings(from, to)
        // Sans doublon : la rangée « Reprendre » plante si la même vidéo y est deux fois
        continueItems = continueItems.map { if (it.playlistId == from) it.copy(playlistId = to) else it }.distinctBy { it.playlistId to it.key }
        prefs.continueList = continueItems
    }

    /** Passe sur une autre playlist enregistrée. */
    fun setActivePlaylist(i: Int) {
        if (i !in playlists.indices || i == activeIndex) return
        activeIndex = i
        prefs.activePlaylist = i
        config = playlists[i]
        account = null
        reloadCategoryPrefs()
        catalog = null
        clearHome()
        showLastHome(readLastHome(playlists[i]), 200)
        epg = emptyMap()
        epgUpdatedAt = 0L
        liveCategory = CAT_ALL
        movieCategory = CAT_ALL
        seriesCategory = CAT_ALL
        refresh(force = false)
    }

    fun deletePlaylist(i: Int) {
        if (i !in playlists.indices) return
        val list = playlists.toMutableList()
        list.removeAt(i)
        playlists = list
        prefs.playlists = list
        if (list.isEmpty()) {
            // Un chargement encore en cours ne doit pas ramener l'ancienne playlist
            refreshJob?.cancel()
            loadGeneration++
            loadingMessage = null
            catalogLoading = false
            config = null
            catalog = null
            clearHome()
            epg = emptyMap()
            account = null
            activeIndex = 0
            prefs.activePlaylist = 0
            stack.clear()
            liveIndexMemory.clear()
            stack.add(Screen.Setup())
            return
        }
        if (i != activeIndex) {
            // Ce n'était pas la playlist en cours : seule sa position dans la liste change
            if (i < activeIndex) activeIndex--
            prefs.activePlaylist = activeIndex
            return
        }
        activeIndex = -1
        setActivePlaylist(0)
    }

    /** Remonte ou descend une playlist dans la liste (celle en cours le reste). */
    fun movePlaylist(i: Int, delta: Int) {
        val j = i + delta
        if (i !in playlists.indices || j !in playlists.indices) return
        val list = playlists.toMutableList()
        list.add(j, list.removeAt(i))
        playlists = list
        prefs.playlists = list
        activeIndex = when (activeIndex) { i -> j; j -> i; else -> activeIndex }
        prefs.activePlaylist = activeIndex
    }

    fun clearEpgCache() {
        val c = config ?: return
        repo.clearEpg(c)
        epg = emptyMap()
        epgUpdatedAt = 0L
    }

    fun clearAllCache() {
        repo.clearCache()
        refresh(force = true)
    }

    private var startedOnLastChannel = false
    /** Mise à jour « à chaque lancement » déjà faite depuis l'ouverture de l'appli. */
    private var launchUpdateDone = false

    /** Numéro du dernier chargement lancé : un chargement plus ancien qui finit après ne doit rien écraser. */
    private var loadGeneration = 0

    /** Chargement de playlist en cours (refresh) : annulé par le suivant, il cesse aussi de télécharger. */
    private var refreshJob: kotlinx.coroutines.Job? = null

    /**
     * Charge la playlist en cours. Sauf demande de l'utilisateur ([force]), celle qui est enregistrée s'affiche tout de
     * suite, même ancienne ; la nouvelle se télécharge ensuite, pendant qu'on utilise l'appli, et la remplace.
     */
    fun refresh(force: Boolean) {
        val c = config ?: return
        val gen = ++loadGeneration
        refreshJob?.cancel()
        catalogLoading = true
        refreshJob = viewModelScope.launch {
            error = null
            // Accueil de la dernière fois déjà à l'écran : rien ne vient s'afficher par-dessus
            val quiet = !force && homeLists != null
            if (!quiet) loadingMessage = "Chargement…"
            // La vérification du compte ne retient plus rien : un fournisseur lent à répondre faisait attendre l'accueil
            if (c.isXtream) launch {
                val acc = try { repo.checkAccount(c) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                if (gen == loadGeneration && acc != null) account = acc
            }
            val atLaunch = !launchUpdateDone && !force
            // Réglage « À chaque lancement » (0) : rien si la dernière mise à jour a moins de 10 minutes (appli fermée puis rouverte)
            fun due(time: Long, hours: Int): Boolean {
                val age = System.currentTimeMillis() - time
                return if (hours == 0) atLaunch && age > 600_000L else age > hours * 3600_000L
            }
            suspend fun stored() = withContext(Dispatchers.Default) { repo.storedCatalog(c)?.let { it.outdated to prepare(it.catalog) } }
            var old = due(repo.catalogFileTime(c), playlistUpdateHours) // playlist trop ancienne : la nouvelle se télécharge une fois l'accueil affiché
            var outdated = false // elle est déjà téléchargée, il reste à la décoder
            // Pas la place d'avoir l'ancienne et la nouvelle en mémoire : on attend la nouvelle, comme au premier chargement
            val both = repo.roomForBoth(c, crashMessage != null)
            try {
                // Lecture et index d'une traite, sans repasser par le fil de l'affichage, occupé à dessiner l'accueil
                val saved = if (force || !both && (old || repo.outdated(c))) null else stored()
                val ready = saved?.second ?: try {
                    val new = repo.loadCatalog(c, force || old) { if (gen == loadGeneration && !quiet) loadingMessage = it }
                    withContext(Dispatchers.Default) { prepare(new) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    (if (force) null else stored()?.second) ?: throw e
                }
                old = old && saved != null
                outdated = saved?.first == true
                if (gen != loadGeneration) return@launch
                setCatalog(ready, last = !old && !outdated)
                Chrono.mark("playlist prête")
                if (startOnLastChannel && !startedOnLastChannel && stack.size == 1) {
                    startedOnLastChannel = true
                    val last = recents.firstNotNullOfOrNull { channelByKey[it] }
                    if (last != null) {
                        val list = channelsFor(last.categoryId).ifEmpty { listOf(last) }
                        playChannel(list, list.indexOf(last).coerceAtLeast(0))
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == loadGeneration) error = "Impossible de charger la playlist. " + com.razhalpox.iptvtablette.data.friendlyNetError(e)
            } finally {
                if (gen == loadGeneration) {
                    loadingMessage = null
                    catalogLoading = false
                }
            }
            if (gen != loadGeneration || catalog == null) return@launch
            launchUpdateDone = true
            repo.markUpdate(c, true)
            try {
                if (old || outdated) {
                    showLastGuide(c, gen)
                    delay(HOME_FIRST_MS)
                    val replaced = updatePlaylist(c, gen, download = old)
                    if (gen != loadGeneration) return@launch
                    if (!replaced) loadTrending()
                }
                loadEpg(force || epgUpdateHours == 0 && due(repo.epgFileTime(c), 0))
            } finally {
                repo.markUpdate(c, false)
            }
        }
    }

    /** Remplace la playlist affichée par sa nouvelle version. Faux si elle n'est pas arrivée : l'ancienne reste affichée. */
    private suspend fun updatePlaylist(c: PlaylistConfig, gen: Int, download: Boolean): Boolean {
        try {
            val old = rawCatalog
            val new = repo.loadCatalog(c, force = download, shown = old) { }
            val ready = withContext(com.razhalpox.iptvtablette.data.Behind) { prepare(new) }
            if (gen != loadGeneration || config !== c) return false
            shownBasis = if (sameCatalog(old, ready.raw)) shownBasis?.copy(playlist = repo.catalogTime(c)) else null
            setCatalog(ready)
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return false // pas de réseau, fournisseur en panne…
        }
    }

    fun refreshEpg() {
        viewModelScope.launch { loadEpg(force = true) }
    }

    /** Guide de la dernière fois, en attendant le nouveau. */
    private suspend fun showLastGuide(c: PlaylistConfig, gen: Int) {
        if (!repo.roomForBoth(c, crashMessage != null)) return
        val guide = repo.lastEpg(c) ?: return
        if (gen != loadGeneration || config !== c || epg.isNotEmpty()) return
        epg = guide
        epgUpdatedAt = repo.epgFileTime(c)
    }

    private suspend fun loadEpg(force: Boolean) {
        val c = config ?: return
        val cat = catalog ?: return
        val gen = loadGeneration
        epgLoading = true
        try {
            // Seulement les chaînes des catégories affichées (les catégories masquées n'ont pas besoin du guide)
            val hiddenLive = catHidden[TYPE_LIVE].orEmpty()
            // Chaînes dont une autre emprunte le guide : gardées même si leur catégorie est masquée
            val lenders = channelPrefs.guideFrom.values.toSet()
            val wanted = withContext(Dispatchers.Default) {
                if (hiddenLive.isEmpty()) cat.channels else cat.channels.filter { it.categoryId !in hiddenLive || it.key in lenders }
            }
            val sig = (hiddenLive.sorted().joinToString("|") + "#" + cat.channels.size + lenders.sorted().joinToString("|")).hashCode()
            val r = repo.loadEpg(c, cat.m3uEpgUrl, force, wanted, sig) { if (epg.isEmpty()) showLastGuide(c, gen) }
            if (r != null && gen == loadGeneration && config === c) {
                epg = r
                epgHiddenUsed = hiddenLive
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Guide TV indisponible. " + com.razhalpox.iptvtablette.data.friendlyNetError(e)
        } finally {
            epgLoading = false
            now = System.currentTimeMillis()
            epgUpdatedAt = repo.epgFileTime(c)
            Chrono.mark("guide chargé : ${epg.size} chaînes")
        }
    }

    /** Identifiant de la playlist active, pour ses réglages de catégories. */
    private fun catScope(): String = config?.cacheId() ?: ""

    /** Recharge l'ordre, les masquées et les verrouillées de la playlist active. */
    private fun reloadCategoryPrefs() {
        val types = listOf(TYPE_LIVE, TYPE_MOVIE, TYPE_SERIES)
        catOrders = types.associateWith { prefs.categoryOrder(catScope(), it) }
        catHidden = types.associateWith { prefs.hiddenCategories(catScope(), it) }
        catLocked = types.associateWith { prefs.lockedCategories(catScope(), it) }
        catNames = prefs.categoryNames(catScope(), TYPE_LIVE)
        channelPrefs = prefs.channelPrefs(catScope())
        watchTimes = prefs.watchTimes(catScope())
        customGroups = try {
            val a = org.json.JSONArray(prefs.customGroupsJson(catScope(), TYPE_LIVE))
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val k = o.optJSONArray("k")
                CustomGroup(o.optString("id"), o.optString("n"), (0 until (k?.length() ?: 0)).map { k!!.optString(it) })
            }.filter { it.id.startsWith(GRP_PREFIX) }
        } catch (_: Exception) { emptyList() }
    }

    // ---------- Noms et groupes personnalisés (TV en direct) ----------

    private fun saveGroups() {
        val a = org.json.JSONArray()
        customGroups.forEach { g ->
            a.put(org.json.JSONObject().put("id", g.id).put("n", g.name).put("k", org.json.JSONArray(g.keys)))
        }
        prefs.setCustomGroupsJson(catScope(), TYPE_LIVE, a.toString())
    }

    /** Nom d'origine d'une catégorie de TV (celui du fournisseur), pour « Remettre le nom d'origine ». */
    fun originalLiveCategoryName(id: String): String? = when (id) {
        CAT_ALL -> "Toutes les chaînes"
        CAT_FAV -> "Favoris"
        CAT_RECENT -> "Récentes"
        else -> catalog?.liveCategories?.firstOrNull { it.id == id }?.name
    }

    /** Renomme une catégorie (nom vide = nom d'origine) ou un groupe personnalisé. */
    fun renameLiveCategory(id: String, name: String) {
        val n = name.trim()
        if (id.startsWith(GRP_PREFIX)) {
            if (n.isEmpty()) return
            customGroups = customGroups.map { if (it.id == id) it.copy(name = n) else it }
            saveGroups()
        } else {
            catNames = if (n.isEmpty() || n == originalLiveCategoryName(id)) catNames - id else catNames + (id to n)
            prefs.setCategoryNames(catScope(), TYPE_LIVE, catNames)
        }
    }

    /** Crée un groupe (avec une première chaîne éventuelle) et renvoie son identifiant. */
    fun createGroup(name: String, firstKey: String? = null): String {
        val id = GRP_PREFIX + System.currentTimeMillis().toString(36)
        customGroups = customGroups + CustomGroup(id, name.trim().ifEmpty { "Mon groupe" }, listOfNotNull(firstKey))
        saveGroups()
        return id
    }

    fun deleteGroup(id: String) {
        customGroups = customGroups.filter { it.id != id }
        saveGroups()
        if (liveCategory == id) saveLiveCategory(CAT_ALL)
    }

    /** Ajoute la chaîne au groupe, ou l'en retire si elle y est déjà. */
    fun toggleInGroup(id: String, key: String) {
        customGroups = customGroups.map { g ->
            if (g.id != id) g else g.copy(keys = if (key in g.keys) g.keys - key else g.keys + key)
        }
        saveGroups()
    }

    // ---------- Chaînes : noms, masquées, verrouillées, ordre ----------

    /** Ce qu'on a changé sur les chaînes de la playlist active. */
    var channelPrefs by mutableStateOf(ChannelPrefs())
        private set
    var cleanNames by mutableStateOf(prefs.cleanNames)
        private set
    /** Minutes passées sur chaque chaîne. */
    private var watchTimes: Map<String, Int> = emptyMap()
    /** Le catalogue tel que le fournisseur l'envoie, avant les noms choisis dans l'appli. */
    private var rawCatalog: Catalog? = null

    private fun saveChannels(p: ChannelPrefs) {
        channelPrefs = p
        prefs.setChannelPrefs(catScope(), p)
    }

    /** Le catalogue avec les noms de chaînes choisis (ou nettoyés). Les films et séries restent les mêmes objets. */
    private fun named(raw: Catalog, names: Map<String, String>, clean: Boolean): Catalog {
        if (names.isEmpty() && !clean) return raw
        val channels = raw.channels.map { ch ->
            val n = names[ch.key] ?: if (clean) ChannelNames.clean(ch.name) else ch.name
            if (n == ch.name) ch else ch.copy(name = n)
        }
        return Catalog(raw.liveCategories, channels, raw.movieCategories, raw.movies, raw.seriesCategories, raw.series, raw.m3uEpgUrl)
    }

    /** Un nom a changé : seule la liste des chaînes est refaite (pas les films, ni les recommandations). */
    private fun rebuildNames() {
        val raw = rawCatalog ?: return
        val names = channelPrefs.names
        val clean = cleanNames
        viewModelScope.launch {
            val cat = withContext(Dispatchers.Default) { named(raw, names, clean) }
            if (rawCatalog !== raw || channelPrefs.names !== names || cleanNames != clean) return@launch
            channelsByCat = withContext(Dispatchers.Default) { cat.channels.groupBy { it.categoryId } }
            channelByKey = withContext(Dispatchers.Default) { cat.channels.associateBy { it.key } }
            catalog = cat
        }
    }

    /** Même playlist chargée, aux noms des chaînes près. */
    private fun sameCatalog(a: Catalog?, b: Catalog) = a != null && a.movies === b.movies && a.series === b.series

    fun setCleanNamesPref(v: Boolean) { cleanNames = v; prefs.cleanNames = v; rebuildNames() }

    /** Renomme une chaîne ; un nom vide remet celui du fournisseur. */
    fun renameChannel(ch: Channel, name: String) {
        val n = name.trim()
        val names = channelPrefs.names
        saveChannels(channelPrefs.copy(names = if (n.isEmpty() || n == ch.rawName) names - ch.key else names + (ch.key to n)))
        rebuildNames()
    }

    fun setChannelHidden(key: String, hidden: Boolean) {
        val p = channelPrefs
        saveChannels(p.copy(hidden = if (hidden) p.hidden + key else p.hidden - key))
    }

    /** Pour les chaînes [keys] : masquées si elles sont dans [hidden], affichées sinon. */
    fun setChannelsHidden(keys: List<String>, hidden: Set<String>) {
        val p = channelPrefs
        val n = (p.hidden - keys.toSet()) + keys.filter { it in hidden }
        if (n != p.hidden) saveChannels(p.copy(hidden = n))
    }

    fun setChannelLocked(key: String, locked: Boolean) {
        val p = channelPrefs
        saveChannels(p.copy(locked = if (locked) p.locked + key else p.locked - key))
    }

    /** Chaînes masquées une par une, pour pouvoir les réafficher. */
    fun hiddenChannels(): List<Channel> = channelPrefs.hidden.mapNotNull { channelByKey[it] }

    fun showAllChannels() = saveChannels(channelPrefs.copy(hidden = emptySet()))

    fun channelSort(catId: String): ChannelSort = ChannelSort.entries.getOrElse(channelPrefs.sorts[catId] ?: 0) { ChannelSort.PROVIDER }

    fun setChannelSort(catId: String, sort: ChannelSort) {
        val p = channelPrefs
        saveChannels(p.copy(sorts = if (sort == ChannelSort.PROVIDER) p.sorts - catId else p.sorts + (catId to sort.ordinal)))
    }

    /** Ordre fait à la main ([order] vide : on revient à celui du fournisseur). */
    fun saveChannelOrder(catId: String, order: List<String>) {
        val p = channelPrefs
        saveChannels(
            if (order.isEmpty()) p.copy(orders = p.orders - catId, sorts = p.sorts - catId)
            else p.copy(orders = p.orders + (catId to order), sorts = p.sorts + (catId to ChannelSort.MANUAL.ordinal))
        )
    }

    /** Chaînes d'une catégorie pour « Organiser » : dans l'ordre affiché, masquées comprises. */
    fun channelsToArrange(catId: String): List<Channel> {
        val cat = catalog ?: return emptyList()
        val source = when {
            catId == CAT_FAV -> cat.channels.filter { it.key in favorites }
            catId.startsWith(GRP_PREFIX) -> customGroups.firstOrNull { it.id == catId }?.keys?.mapNotNull { channelByKey[it] }.orEmpty()
            else -> channelsByCat[catId].orEmpty()
        }
        val locked = lockedChannels()
        val cats = lockedNow(TYPE_LIVE)
        return sorted(catId, source.filter { it.key !in locked && it.categoryId !in cats })
    }

    private fun lockedChannels(): Set<String> = if (parentalPin.isNotEmpty() && !parentalUnlocked) channelPrefs.locked else emptySet()

    private fun sorted(catId: String, list: List<Channel>): List<Channel> = when (channelSort(catId)) {
        ChannelSort.PROVIDER -> list
        ChannelSort.AZ -> list.map { it to normalize(it.name) }.sortedBy { it.second }.map { it.first }
        ChannelSort.WATCHED -> { val t = watchTimes; list.sortedByDescending { t[it.key] ?: 0 } }
        ChannelSort.MANUAL -> {
            val pos = HashMap<String, Int>()
            channelPrefs.orders[catId].orEmpty().forEachIndexed { i, k -> pos[k] = i }
            list.sortedBy { pos[it.key] ?: Int.MAX_VALUE }
        }
    }

    private class Arranged(val source: List<Channel>, val prefs: ChannelPrefs, val locked: Set<String>, val times: Map<String, Int>, val result: List<Channel>)
    private val arranged = java.util.concurrent.ConcurrentHashMap<String, Arranged>() // lu aussi en arrière-plan, comme les suivants

    /** Une liste de chaînes telle qu'elle s'affiche : sans les masquées ni les verrouillées, dans l'ordre choisi. */
    private fun arrange(catId: String, source: List<Channel>): List<Channel> {
        val p = channelPrefs
        val locked = lockedChannels()
        if (p.hidden.isEmpty() && locked.isEmpty() && channelSort(catId) == ChannelSort.PROVIDER) return source
        arranged[catId]?.let { if (it.source === source && it.prefs === p && it.locked == locked && it.times === watchTimes) return it.result }
        val shown = if (p.hidden.isEmpty() && locked.isEmpty()) source else source.filter { it.key !in p.hidden && it.key !in locked }
        val r = sorted(catId, shown)
        arranged[catId] = Arranged(source, p, locked, watchTimes, r)
        return r
    }

    private var watchTicks = 0

    /** Une minute de plus passée sur cette chaîne. */
    fun addWatchMinute(ch: Channel) {
        watchTimes = watchTimes + (ch.key to (watchTimes[ch.key] ?: 0) + 1)
        if (++watchTicks % 3 == 0) prefs.setWatchTimes(catScope(), watchTimes)
    }

    // ---------- Assistant de tri après l'ajout d'une playlist ----------
    /** 0 : rien ; 1 : bilan de la playlist ; 2, 3, 4 : tri des catégories TV, films, séries. */
    var sortWizard by mutableStateOf(0)

    /** Une playlist prête à afficher : ses index sont construits en arrière-plan, puis tout est mis en place d'un coup. */
    private class Ready(
        val raw: Catalog, val names: Map<String, String>, val clean: Boolean, val catalog: Catalog,
        val channelsByCat: Map<String, List<Channel>>, val channelByKey: Map<String, Channel>,
        val moviesByCat: Map<String, List<Movie>>, val movieByKey: Map<String, Movie>,
        val seriesByCat: Map<String, List<Series>>, val seriesByKey: Map<String, Series>,
        val newest: List<Movie>,
    )

    private suspend fun prepare(raw: Catalog): Ready {
        val names = channelPrefs.names
        val clean = cleanNames
        return coroutineScope {
            val cat = Chrono.step("noms") { named(raw, names, clean) }
            val channels = async { Chrono.step("index chaînes") { cat.channels.groupBy { it.categoryId } to cat.channels.associateBy { it.key } } }
            val movies = async { Chrono.step("index films") { cat.movies.groupBy { it.categoryId } to cat.movies.associateBy { it.key } } }
            val series = async { Chrono.step("index séries") { cat.series.groupBy { it.categoryId } to cat.series.associateBy { it.key } } }
            // Les 300 derniers ajouts. Seules les dates sont triées : trier tous les films prenait plus de temps que le reste
            val newest = Chrono.step("derniers ajouts") {
                val dates = LongArray(cat.movies.size) { cat.movies[it].added }
                dates.sort()
                val from = dates.getOrElse(dates.size - 300) { 0L }.coerceAtLeast(1L)
                cat.movies.filter { it.added >= from }.sortedByDescending { it.added }.take(300)
            }
            Ready(
                raw, names, clean, cat, channels.await().first, channels.await().second, movies.await().first, movies.await().second,
                series.await().first, series.await().second, newest,
            )
        }
    }

    /** [last] : faux si une version plus récente va suivre ; inutile alors de recalculer les recommandations deux fois. */
    private suspend fun setCatalog(r: Ready, last: Boolean = true) {
        rawCatalog = r.raw
        channelsByCat = r.channelsByCat
        channelByKey = r.channelByKey
        moviesByCat = r.moviesByCat
        movieByKeyMap = r.movieByKey
        seriesByCat = r.seriesByCat
        seriesByKeyMap = r.seriesByKey
        newestMovies = r.newest
        catalog = r.catalog
        searchIndex = null // il gardait l'ancienne playlist en mémoire
        // Une chaîne a été renommée pendant la préparation
        if (r.names !== channelPrefs.names || r.clean != cleanNames) rebuildNames()
        if (homeLists == null) homeLists = withContext(Dispatchers.Default) { Chrono.step("rangées") { buildHomeLists() } }
        if (last || trendMovies.isEmpty() && trendSeries.isEmpty()) loadTrending(later = true)
        openPendingChannel()
    }

    /** La playlist, en attendant s'il le faut qu'elle ait fini d'arriver. Null si elle n'a pas pu être chargée. */
    suspend fun awaitCatalog(): Catalog? =
        snapshotFlow { catalog to catalogLoading }.first { (cat, loading) -> cat != null || !loading }.first

    // ---------- Listes affichées ----------

    /** Toutes les catégories (non vides) d'un type, dans l'ordre choisi, masquées comprises ou non. */
    fun orderedCategories(type: String, includeHidden: Boolean): List<Category> {
        val cat = catalog ?: return emptyList()
        val raw = when (type) {
            TYPE_LIVE -> cat.liveCategories.filter { channelsByCat.containsKey(it.id) }
            TYPE_MOVIE -> cat.movieCategories.filter { moviesByCat.containsKey(it.id) }
            else -> cat.seriesCategories.filter { seriesByCat.containsKey(it.id) }
        }
        val order = catOrders[type].orEmpty()
        val sorted = if (order.isEmpty()) raw else {
            val pos = HashMap<String, Int>(order.size * 2)
            order.forEachIndexed { i, id -> pos[id] = i }
            raw.sortedBy { pos[it.id] ?: Int.MAX_VALUE }
        }
        // Noms personnalisés (TV en direct) : aussi dans « Organiser », pas seulement dans la liste
        val names = if (type == TYPE_LIVE) catNames else emptyMap()
        val named = if (names.isEmpty()) sorted else sorted.map { c -> names[c.id]?.let { c.copy(name = it) } ?: c }
        if (includeHidden) return named
        val hidden = effectiveHidden(type)
        return if (hidden.isEmpty()) named else named.filter { it.id !in hidden }
    }

    fun saveCategoryLayout(type: String, order: List<String>, hidden: Set<String>) {
        catOrders = catOrders + (type to order)
        catHidden = catHidden + (type to hidden)
        prefs.setCategoryOrder(catScope(), type, order)
        prefs.setHiddenCategories(catScope(), type, hidden)
        if (type == TYPE_MOVIE || type == TYPE_SERIES) rematchHome()
        // Catégories de TV affichées modifiées : le guide est repréparé en arrière-plan pour les bonnes chaînes
        if (type == TYPE_LIVE && hidden != epgHiddenUsed && catalog != null) {
            epgReloadJob?.cancel()
            epgReloadJob = viewModelScope.launch { delay(1500); loadEpg(force = false) }
        }
    }

    fun hideLiveCategory(id: String) =
        saveCategoryLayout(TYPE_LIVE, orderedCategories(TYPE_LIVE, true).map { it.id }, catHidden[TYPE_LIVE].orEmpty() + id)

    /** Catégories masquées prises en compte lors de la dernière préparation du guide. */
    private var epgHiddenUsed: Set<String>? = null
    private var epgReloadJob: kotlinx.coroutines.Job? = null

    // Listes « tout » sans les catégories masquées (mémorisées pour ne pas refiltrer à chaque affichage)
    private class VisCache(val hidden: Set<String>, val all: List<*>, val result: List<*>)
    private val visCache = java.util.concurrent.ConcurrentHashMap<String, VisCache>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> visible(type: String, all: List<T>, catOf: (T) -> String): List<T> {
        val hidden = effectiveHidden(type)
        if (hidden.isEmpty()) return all
        val c = visCache[type]
        if (c != null && c.hidden === hidden && c.all === all) return c.result as List<T>
        val r = all.filter { catOf(it) !in hidden }
        visCache[type] = VisCache(hidden, all, r)
        return r
    }

    fun liveCategories(): List<Category> {
        if (catalog == null) return emptyList()
        val heads = ArrayList<Category>(3)
        if (liveHeads and 1 != 0) heads.add(Category(CAT_ALL, "Toutes les chaînes"))
        if (liveHeads and 2 != 0) heads.add(Category(CAT_FAV, "Favoris"))
        if (liveHeads and 4 != 0) heads.add(Category(CAT_RECENT, "Récentes"))
        val names = catNames
        val renamed = (heads + orderedCategories(TYPE_LIVE, false)).map { c -> names[c.id]?.let { c.copy(name = it) } ?: c }
        // Groupes personnalisés juste après Toutes / Favoris / Récentes
        return renamed.take(heads.size) + customGroups.map { Category(it.id, it.name) } + renamed.drop(heads.size)
    }

    fun channelsFor(catId: String): List<Channel> {
        val cat = catalog ?: return emptyList()
        return when (catId) {
            CAT_ALL -> arrange(catId, visible(TYPE_LIVE, cat.channels) { it.categoryId })
            CAT_FAV -> arrange(catId, cachedFavorites(TYPE_LIVE, cat.channels, { it.key }, { it.categoryId }))
            CAT_RECENT -> lockedNow(TYPE_LIVE).let { l -> arrange(catId, recents.mapNotNull { channelByKey[it] }.filter { it.categoryId !in l }) }
            else -> if (catId.startsWith(GRP_PREFIX)) {
                val l = lockedNow(TYPE_LIVE)
                arrange(catId, customGroups.firstOrNull { it.id == catId }?.keys?.mapNotNull { channelByKey[it] }?.filter { it.categoryId !in l }.orEmpty())
            } else arrange(catId, channelsByCat[catId] ?: emptyList())
        }
    }

    fun channelCount(catId: String): Int = when (catId) {
        CAT_ALL -> channelsFor(CAT_ALL).size
        CAT_FAV -> channelsFor(CAT_FAV).size
        CAT_RECENT -> channelsFor(CAT_RECENT).size
        else -> if (catId.startsWith(GRP_PREFIX)) channelsFor(catId).size else channelsByCat[catId]?.size ?: 0
    }

    fun movieCategories(): List<Category> {
        if (catalog == null) return emptyList()
        val head = mutableListOf(Category(CAT_ALL, "Tous les films"), Category(CAT_FAV, "Favoris"), Category(CAT_HIST, "Historique"))
        if (newestMovies.isNotEmpty()) head.add(Category(CAT_NEW, "Derniers ajouts"))
        return head + orderedCategories(TYPE_MOVIE, false)
    }

    fun moviesFor(catId: String): List<Movie> {
        val cat = catalog ?: return emptyList()
        return when (catId) {
            CAT_ALL -> visible(TYPE_MOVIE, cat.movies) { it.categoryId }
            CAT_NEW -> {
                val hidden = effectiveHidden(TYPE_MOVIE)
                if (hidden.isEmpty()) newestMovies else newestMovies.filter { it.categoryId !in hidden }
            }
            CAT_FAV -> cachedFavorites(TYPE_MOVIE, cat.movies, { it.key }, { it.categoryId })
            CAT_HIST -> lockedNow(TYPE_MOVIE).let { l -> history.mapNotNull { movieByKeyMap[it.key] }.filter { it.categoryId !in l } }
            else -> moviesByCat[catId] ?: emptyList()
        }
    }

    fun seriesCategories(): List<Category> {
        if (catalog == null) return emptyList()
        return listOf(Category(CAT_ALL, "Toutes les séries"), Category(CAT_FAV, "Favoris"), Category(CAT_HIST, "Historique")) +
            orderedCategories(TYPE_SERIES, false)
    }

    fun seriesFor(catId: String): List<Series> {
        val cat = catalog ?: return emptyList()
        return when (catId) {
            CAT_ALL -> visible(TYPE_SERIES, cat.series) { it.categoryId }
            CAT_FAV -> cachedFavorites(TYPE_SERIES, cat.series, { it.key }, { it.categoryId })
            CAT_HIST -> lockedNow(TYPE_SERIES).let { l -> history.mapNotNull { seriesByKeyMap[it.key] }.filter { it.categoryId !in l } }
            else -> seriesByCat[catId] ?: emptyList()
        }
    }

    fun favoriteChannels() = channelsFor(CAT_FAV)
    fun favoriteMovies() = moviesFor(CAT_FAV)
    fun favoriteSeries() = seriesFor(CAT_FAV)

    /**
     * Favoris d'un type, dans l'ordre du catalogue. Le résultat est gardé tant que le catalogue,
     * les favoris et les verrous parentaux restent les mêmes : la colonne des catégories et l'accueil
     * le redemandent souvent, et le recalcul parcourait tout le catalogue à chaque fois.
     */
    private class FavMemo(val source: List<*>, val favs: Set<String>, val locked: Set<String>, val result: List<*>)
    private val favMemo = java.util.concurrent.ConcurrentHashMap<String, FavMemo>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> cachedFavorites(type: String, source: List<T>, key: (T) -> String, category: (T) -> String): List<T> {
        val favs = favorites
        val locked = lockedNow(type)
        favMemo[type]?.let { m ->
            if (m.source === source && m.favs === favs && m.locked == locked) return m.result as List<T>
        }
        val result = if (favs.isEmpty()) emptyList() else source.filter { key(it) in favs && category(it) !in locked }
        favMemo[type] = FavMemo(source, favs, locked, result)
        return result
    }

    private fun lockedNow(type: String): Set<String> =
        if (parentalPin.isNotEmpty() && !parentalUnlocked) catLocked[type].orEmpty() else emptySet()

    // ---------- Sport ----------

    /** Événements sportifs en cours et des 36 prochaines heures, repérés dans le guide TV. */
    fun sportEvents(): List<com.razhalpox.iptvtablette.data.SportEvent> {
        val locked = lockedNow(TYPE_LIVE)
        val lockedCh = lockedChannels()
        val byKey = channelByKey
        val p = channelPrefs
        val guide = epg
        val guides = guide.asSequence().filter { it.key !in p.guideFrom }.map { it.key to it.value } +
            p.guideFrom.asSequence().mapNotNull { (key, from) -> guide[from]?.let { key to it } }
        return com.razhalpox.iptvtablette.data.Sports.events(
            guides, { k -> byKey[k]?.takeIf { it.categoryId !in locked && it.key !in p.hidden && it.key !in lockedCh } },
            { k -> (p.guideShift + (p.shifts[k] ?: 0)) * 60_000L }, System.currentTimeMillis(), 36 * 3600_000L,
        )
    }

    // ---------- Guide TV ----------

    private class Shifted(val base: List<Programme>, val minutes: Int, val result: List<Programme>)
    private val shifted = java.util.concurrent.ConcurrentHashMap<String, Shifted>()

    /** Programmes d'une chaîne, avec le guide d'une autre chaîne ou le décalage choisis pour elle. */
    fun programmes(ch: Channel): List<Programme> {
        val p = channelPrefs
        val base = epg[p.guideFrom[ch.key] ?: ch.key] ?: return emptyList()
        val minutes = p.guideShift + (p.shifts[ch.key] ?: 0)
        if (minutes == 0) return base
        shifted[ch.key]?.let { if (it.base === base && it.minutes == minutes) return it.result }
        val d = minutes * 60_000L
        return base.map { it.copy(start = it.start + d, stop = it.stop + d) }.also { shifted[ch.key] = Shifted(base, minutes, it) }
    }

    fun nowProgramme(ch: Channel, at: Long = now): Programme? = programmes(ch).firstOrNull { it.start <= at && it.stop > at }

    fun nextProgramme(ch: Channel, at: Long = now): Programme? = programmes(ch).firstOrNull { it.start > at }

    /** Décalage de tout le guide de la playlist, en minutes. */
    fun setGuideShift(minutes: Int) = saveChannels(channelPrefs.copy(guideShift = minutes.coerceIn(-720, 720)))

    /** Décalage du guide d'une seule chaîne, en minutes. */
    fun setChannelShift(key: String, minutes: Int) {
        val m = minutes.coerceIn(-720, 720)
        val p = channelPrefs
        saveChannels(p.copy(shifts = if (m == 0) p.shifts - key else p.shifts + (key to m)))
    }

    /** Fait suivre à une chaîne le guide d'une autre ([from] null : le sien). */
    fun setGuideFrom(key: String, from: String?) {
        val p = channelPrefs
        saveChannels(p.copy(guideFrom = if (from == null || from == key) p.guideFrom - key else p.guideFrom + (key to from)))
    }

    /** Chaînes qui ont un guide TV et dont le nom contient [query], pour « Guide d'une autre chaîne ». */
    fun channelsWithGuide(query: String): List<Channel> {
        val cat = catalog ?: return emptyList()
        val q = normalize(query.trim())
        val hidden = effectiveHidden(TYPE_LIVE)
        val seen = HashSet<String>()
        return cat.channels.asSequence()
            .filter { it.key in epg && it.categoryId !in hidden && (q.isEmpty() || normalize(it.name).contains(q)) }
            .filter { seen.add(it.name) }.take(60).toList()
    }

    fun channelOf(key: String): Channel? = channelByKey[key]

    /** Dernier replay ouvert : il se réaffiche aussitôt en revenant d'un programme (gardé 10 minutes). */
    private var archiveCache: Triple<String, Long, List<Programme>>? = null
    fun cachedArchive(ch: Channel): List<Programme>? =
        archiveCache?.takeIf { it.first == ch.key && System.currentTimeMillis() - it.second < 600_000L }?.third

    /** Programmes de la chaîne pour le replay : liste d'archive du serveur, sinon le guide TV. */
    suspend fun archiveFor(ch: Channel): List<Programme> {
        val c = config ?: return programmes(ch)
        val fromServer = try { repo.channelArchive(c, ch) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        return fromServer.ifEmpty { programmes(ch) }.also { archiveCache = Triple(ch.key, System.currentTimeMillis(), it) }
    }

    fun canReplay(ch: Channel): Boolean = ch.hasArchive && config?.isXtream == true

    fun canCatchup(ch: Channel, p: Programme): Boolean {
        val c = config ?: return false
        if (!c.isXtream || !ch.hasArchive) return false
        val t = System.currentTimeMillis()
        val days = if (ch.archiveDays > 0) ch.archiveDays else 7
        return p.stop < t && p.start > t - days * 24 * 3600 * 1000L
    }

    /** Le programme en cours peut-il être repris depuis le début ? */
    fun canStartOver(ch: Channel, p: Programme): Boolean {
        val t = System.currentTimeMillis()
        return canReplay(ch) && p.start < t - 60_000 && p.stop > t
    }

    // ---------- Favoris ----------

    fun isFavorite(key: String) = key in favorites

    fun toggleFavorite(key: String) {
        val on = key !in favorites
        favorites = if (on) favorites + key else favorites - key
        prefs.favorites = favorites
        if (on) when {
            key.startsWith("movie:") -> notice = "Ajouté aux favoris. Tu le retrouves dans Films → Favoris."
            key.startsWith("series:") -> notice = "Ajoutée aux favoris. Tu la retrouves dans Séries → Favoris."
        }
    }

    /** Petit message en bas de l'écran, qui s'efface tout seul. */
    var notice by mutableStateOf<String?>(null)

    // ---------- Déjà vus ----------

    /** Films, séries (quand tous leurs épisodes le sont) et épisodes vus. */
    var seen by mutableStateOf(prefs.seen)
        private set

    fun isSeen(key: String) = key in seen

    private fun setSeen(keys: Set<String>, on: Boolean) {
        val n = if (on) seen + keys else seen - keys
        if (n.size != seen.size) {
            seen = n
            prefs.seen = n
        }
        if (!on) return
        // Vu : plus rien à reprendre
        prefs.forgetResumes(keys)
        val rest = continueItems.filter { it.key !in keys }
        if (rest.size != continueItems.size) {
            continueItems = rest
            prefs.continueList = rest
        }
    }

    /** Ce que le dernier appui sur « Vu » a effacé. */
    private class BeforeSeen(
        val keys: Set<String>, val seen: Set<String>, val resumes: Map<String, Long>, val items: List<ContinueItem>, val last: Pair<String, Boolean>?,
    )
    private var beforeSeen: BeforeSeen? = null

    /**
     * « Vu » choisi à la main. Appuyer une deuxième fois (erreur de bouton) remet tout comme avant, y compris l'endroit où
     * on s'était arrêté. [series] : la série de ces épisodes. Vrai si on est revenu en arrière.
     */
    private fun markSeen(keys: Set<String>, on: Boolean, series: String = ""): Boolean {
        val before = beforeSeen?.takeIf { !on && it.keys == keys }
        beforeSeen = if (!on) null else BeforeSeen(
            keys, keys.filterTo(HashSet()) { isSeen(it) }, keys.associateWith { prefs.getResume(it) }.filterValues { it > 0 },
            continueItems.filter { it.key in keys }, prefs.lastEpisode(series),
        )
        setSeen(keys, on)
        if (before == null) return false
        setSeen(before.seen, true)
        prefs.restoreResumes(before.resumes)
        if (before.items.isNotEmpty()) {
            continueItems = (continueItems + before.items).sortedByDescending { it.updated }
            prefs.continueList = continueItems
        }
        before.last?.let { prefs.setLastEpisode(series, it.first, it.second) }
        return true
    }

    /** Marque un film comme vu, ou non, avec ses autres versions (4K, 1080p…) : c'est le même film. */
    fun setMovieSeen(m: Movie, on: Boolean) {
        markSeen(setOf(m.key), on)
        progressStamp++
        otherVersionsToo(m)
    }

    private fun otherVersionsToo(m: Movie) {
        viewModelScope.launch {
            val others = movieVersions(m).mapTo(HashSet()) { it.movie.key } - m.key
            setSeen(others, isSeen(m.key))
        }
    }

    /** Marque ces épisodes comme vus, ou non. [info] : tous ceux de la série. */
    fun setEpisodesSeen(s: Series, info: com.razhalpox.iptvtablette.data.SeriesInfo, episodes: List<Episode>, on: Boolean) {
        val back = markSeen(episodes.mapTo(LinkedHashSet()) { "ep:${it.id}" }, on, s.key)
        val last = prefs.lastEpisode(s.key)?.takeIf { l -> episodes.any { it.id == l.first } }
        when {
            back || last == null || last.second == on -> {}
            // « Reprendre » repart de l'épisode d'après
            on -> prefs.setLastEpisode(s.key, last.first, true)
            // Plus rien de vu : la série reprend au début. Sinon, à cet épisode
            allEpisodes(info).none { isSeen("ep:${it.id}") } -> prefs.forgetLastEpisode(s.key)
            else -> prefs.setLastEpisode(s.key, last.first, false)
        }
        syncSeriesSeen(s.key, info)
        progressStamp++
    }

    /** Toute la série : depuis sa fiche, ou depuis son affiche (ses épisodes sont alors demandés au fournisseur). */
    fun setSeriesSeen(s: Series, on: Boolean) {
        viewModelScope.launch {
            val info = seriesInfoOf(s)
            val all = info?.let { allEpisodes(it) }.orEmpty()
            if (info == null || all.isEmpty()) {
                notice = "Impossible pour le moment : les épisodes de cette série n'ont pas pu être chargés."
                return@launch
            }
            setEpisodesSeen(s, info, all, on)
            notice = when {
                on -> "Série marquée comme vue (${plural(all.size, "épisode")})."
                all.any { isSeen("ep:${it.id}") } -> "Série remise comme avant."
                else -> "Série marquée comme non vue."
            }
        }
    }

    private fun allEpisodes(info: com.razhalpox.iptvtablette.data.SeriesInfo) = info.seasons.values.flatten()

    /** La série est « vue » quand tous ses épisodes le sont (hors épisodes spéciaux), et ne l'est plus quand il en arrive un nouveau. */
    private fun syncSeriesSeen(key: String, info: com.razhalpox.iptvtablette.data.SeriesInfo) {
        val eps = info.seasons.filterKeys { it > 0 }.ifEmpty { info.seasons }.values.flatten()
        if (eps.isNotEmpty()) setSeen(setOf(key), eps.all { isSeen("ep:${it.id}") })
    }

    /** Film ou épisode regardé jusqu'au bout. */
    private fun watchedToEnd(v: PlayRequest.Vod) {
        if (isSeen(v.resumeKey)) return
        setSeen(setOf(v.resumeKey), true)
        if (v.resumeKey.startsWith("ep:")) seriesInfoCache[v.parentKey]?.let { syncSeriesSeen(v.parentKey, it) }
        else movieByKeyMap[v.resumeKey]?.let { otherVersionsToo(it) }
    }

    // ---------- Lecture ----------

    fun liveUrl(ch: Channel, alt: Boolean): String {
        val f = if (alt) (if (liveFormat == "ts") "m3u8" else "ts") else liveFormat
        return repo.liveUrl(config!!, ch, f)
    }

    /** Vrai si cette chaîne a déjà eu besoin de l'autre format pour démarrer. */
    fun prefersAltFormat(ch: Channel): Boolean = ch.key in altFormats

    fun rememberWorkingFormat(ch: Channel, alt: Boolean) {
        val n = if (alt) altFormats + ch.key else altFormats - ch.key
        if (n != altFormats) {
            altFormats = n
            prefs.altFormatChannels = n
        }
    }

    fun userAgent(): String = config?.userAgent?.ifBlank { null } ?: com.razhalpox.iptvtablette.data.DEFAULT_USER_AGENT

    /** [from] : élément qui reprend la sélection de la télécommande au retour (voir returnFocus). */
    fun playChannel(list: List<Channel>, index: Int, from: String? = null) {
        val ch = list.getOrNull(index) ?: return
        markRecent(ch)
        navigate(Screen.Player(PlayRequest.Live(list, index)), from)
    }

    /** Touche Guide hors du direct : lance la dernière chaîne regardée avec le guide TV ouvert. */
    fun openGuide() {
        if (catalog == null) return
        val last = recents.firstNotNullOfOrNull { channelByKey[it] }
        var list = channelsFor(liveCategory).ifEmpty { channelsFor(CAT_ALL) }
        var idx = if (last != null) list.indexOf(last) else 0
        if (idx < 0) {
            list = channelsFor(CAT_ALL)
            idx = list.indexOf(last).coerceAtLeast(0)
        }
        if (list.isEmpty()) return
        while (stack.size > 1) back()
        markRecent(list[idx])
        navigate(Screen.Player(PlayRequest.Live(list, idx, guide = true)))
    }

    fun markRecent(ch: Channel) {
        recents = (listOf(ch.key) + recents.filter { it != ch.key }).take(30)
        prefs.recents = recents
    }

    /** Chaîne regardée juste avant [current] (touche ou bouton « Chaîne précédente »). */
    fun previousChannel(current: Channel?): Channel? {
        val hidden = channelPrefs.hidden + lockedChannels()
        val cats = lockedNow(TYPE_LIVE)
        return recents.asSequence().filter { it != current?.key && it !in hidden }.mapNotNull { channelByKey[it] }.firstOrNull { it.categoryId !in cats }
    }

    /** Depuis le lecteur : passe à une chaîne d'une autre liste (la lecture en cours est remplacée). */
    fun switchToChannel(ch: Channel) = replacePlayer {
        val list = channelsFor(ch.categoryId).ifEmpty { listOf(ch) }
        val i = list.indexOfFirst { it.key == ch.key }
        if (i >= 0) playChannel(list, i) else playChannel(listOf(ch), 0)
    }

    /** Un écran du multi-écrans passe en plein écran. */
    fun fullScreenFromMulti(ch: Channel) {
        if (current is Screen.Multi) back()
        switchToChannel(ch)
    }

    /** Chaînes visibles dont le nom contient [query] (choix d'une chaîne dans le multi-écrans). */
    fun findChannels(query: String): List<Channel> {
        val q = normalize(query.trim())
        return channelsFor(CAT_ALL).asSequence().filter { normalize(it.name).contains(q) }.take(80).toList()
    }

    // ---------- Enregistrements et rappels ----------

    /** Le fournisseur n'autorise qu'une lecture à la fois : enregistrer empêche alors de regarder une autre chaîne. */
    val singleConnection: Boolean get() = account?.maxConnections?.trim() == "1"

    /** Enregistre une chaîne de [start] à [stop] (dates en millisecondes). */
    fun record(ch: Channel, title: String, start: Long, stop: Long, repeat: Recording.Repeat = Recording.Repeat.NEVER): Recording? {
        val c = config ?: return null
        return Recordings.plan(c, ch, title, start, stop, repeat)
    }

    /** Enregistre un programme du guide, avec les marges réglées avant et après. */
    fun record(ch: Channel, p: Programme, repeat: Recording.Repeat = Recording.Repeat.NEVER): Recording? =
        record(ch, p.title, maxOf(p.start - prefs.recordBefore * 60_000L, System.currentTimeMillis()), p.stop + prefs.recordAfter * 60_000L, repeat)

    fun remind(ch: Channel, p: Programme) {
        config?.let { Recordings.addReminder(it.cacheId(), ch, p) }
    }

    fun playRecording(r: Recording, from: String? = null) {
        val day = formatDay(r.began).replaceFirstChar { it.uppercase() }
        navigate(
            Screen.Player(
                PlayRequest.Vod(
                    r.title, "${r.channelName} · $day, ${formatTime(r.began)}", android.net.Uri.fromFile(java.io.File(r.path)).toString(), "rec:${r.id}", r.logo,
                )
            ),
            from,
        )
    }

    fun deleteRecording(id: String) {
        Recordings.delete(id)
        removeContinue("rec:$id")
    }

    /** Chaîne à ouvrir dès que sa playlist est chargée (rappel). */
    private var pendingChannel: String? = null

    /** Ouvre une chaîne d'une playlist donnée, en changeant de playlist s'il le faut. */
    fun watch(playlistId: String, channelKey: String) {
        val i = playlists.indexOfFirst { it.cacheId() == playlistId }
        if (i < 0) return
        pendingChannel = channelKey
        if (i != activeIndex) setActivePlaylist(i) else openPendingChannel()
    }

    private fun openPendingChannel() {
        val ch = pendingChannel?.let { channelByKey[it] } ?: return
        pendingChannel = null
        while (stack.size > 1) back()
        returnTo = null
        val list = channelsFor(ch.categoryId).ifEmpty { listOf(ch) }
        val at = list.indexOfFirst { it.key == ch.key }
        if (at >= 0) playChannel(list, at) else playChannel(listOf(ch), 0)
    }

    // ---------- Minuterie de veille ----------

    /** Heure à laquelle l'appli s'arrête toute seule (0 : minuterie éteinte). */
    var sleepAt by mutableLongStateOf(0L)
        private set
    /** S'arrêter à la fin de l'épisode ou du film en cours. */
    var sleepAtEnd by mutableStateOf(false)
        private set
    /** Dernière minute : un message propose de continuer. */
    var sleepSoon by mutableStateOf(false)
        private set
    /** Passe à vrai quand il est l'heure de fermer l'appli. */
    var sleepNow by mutableStateOf(false)
    private var sleepJob: kotlinx.coroutines.Job? = null

    /** [minutes] = 0 : éteint la minuterie. */
    fun setSleep(minutes: Int) = sleepUntil(if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L)

    fun sleepUntil(time: Long) {
        sleepJob?.cancel()
        sleepAtEnd = false
        sleepSoon = false
        sleepAt = time
        if (time <= 0) return
        sleepJob = viewModelScope.launch {
            // Par petites attentes : l'heure reste juste même si l'appareil a dormi entre-temps
            while (System.currentTimeMillis() < time) {
                val left = time - System.currentTimeMillis()
                sleepSoon = left <= 60_000
                delay(minOf(left, 1000L).coerceAtLeast(50))
            }
            goToSleep()
        }
    }

    fun sleepAfterEnd() {
        sleepUntil(0L)
        sleepAtEnd = true
    }

    fun goToSleep() {
        sleepJob?.cancel()
        sleepAt = 0L; sleepAtEnd = false; sleepSoon = false
        sleepNow = true
    }

    fun playMovie(m: Movie, from: String? = null) {
        val c = config ?: return
        val img = heroInfo[m.key]?.backdrop ?: trendMovies.firstOrNull { it.second.key == m.key }?.first?.backdrop ?: m.poster
        navigate(Screen.Player(PlayRequest.Vod(m.name, "", repo.movieUrl(c, m), m.key, img, m.key)), from)
    }

    /** « Saison 2 · Épisode 7 · Titre » (sans répéter le nom de la série ni le numéro, souvent déjà dans le titre). */
    private fun episodeLabel(s: Series, e: Episode): String {
        val t = Tmdb.episodeTitle(e.title, s.name)
        return "Saison ${e.season} · Épisode ${e.number}" + if (t.isNotEmpty()) " · $t" else ""
    }

    fun playEpisode(s: Series, e: Episode, from: String? = null) {
        val c = config ?: return
        val url = repo.episodeUrl(c, e)
        navigate(Screen.Player(PlayRequest.Vod(s.name, episodeLabel(s, e), url, "ep:${e.id}", e.image ?: s.cover, s.key)), from)
    }

    // ---------- Anciens téléchargements (fonction retirée) ----------
    // Les fichiers téléchargés avec les versions précédentes restent sur l'appareil tant qu'on ne les efface pas.
    private val oldDownloadsDir: java.io.File
        get() = getApplication<Application>().let { a -> a.getExternalFilesDir("Telechargements") ?: java.io.File(a.filesDir, "Telechargements") }

    /** Place occupée par les anciens téléchargements (octets, 0 s'il n'y en a plus). */
    fun oldDownloadsSize(): Long = try {
        oldDownloadsDir.listFiles()?.sumOf { it.length() } ?: 0L
    } catch (_: Exception) { 0L }

    /** Efface les anciens téléchargements et leur liste. */
    fun deleteOldDownloads() {
        try { oldDownloadsDir.deleteRecursively() } catch (_: Exception) { }
        try { getApplication<Application>().getSharedPreferences("telechargements", android.content.Context.MODE_PRIVATE).edit().clear().apply() } catch (_: Exception) { }
    }

    // ---------- Langues et épisode suivant ----------
    var audioLang by mutableStateOf(prefs.audioLang)
        private set
    var subtitleMode by mutableStateOf(prefs.subtitleMode)
        private set
    var autoNextEpisode by mutableStateOf(prefs.autoNextEpisode)
        private set
    fun setAudioLangPref(v: Int) { audioLang = v; prefs.audioLang = v }
    fun setSubtitleModePref(v: Int) { subtitleMode = v; prefs.subtitleMode = v }
    fun setAutoNextEpisodePref(v: Boolean) { autoNextEpisode = v; prefs.autoNextEpisode = v }
    /** Message « AFR : fonctionne avec EXO » déjà montré pendant cette session. */
    var afrVlcNoticeShown = false
    /** Dernier message AFR affiché (session) : le même message n'est pas répété à chaque chaîne. */
    var afrLastNotice: String? = null
    var afrEnabled by mutableStateOf(prefs.afr)
        private set
    fun setAfrPref(v: Boolean) { afrEnabled = v; prefs.afr = v }
    var skipIntroMode by mutableStateOf(prefs.skipIntroMode)
        private set
    fun setSkipIntroModePref(v: Int) { skipIntroMode = v; prefs.skipIntroMode = v }

    private val imdbIds = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** Identifiant IMDb d'une série, pour la seconde base de génériques. */
    private suspend fun imdbIdFor(tmdbId: Int): String? = imdbIds[tmdbId] ?: try {
        Tmdb.imdbId(tmdbKey, tmdbId)?.also { imdbIds[tmdbId] = it }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }

    /** Minutages des génériques d'un épisode, si une des deux bases les connaît. */
    suspend fun skipSegmentsFor(vod: PlayRequest.Vod, durationMs: Long): com.razhalpox.iptvtablette.data.IntroDb.Lookup {
        fun no(why: String) = com.razhalpox.iptvtablette.data.IntroDb.Lookup(null, why)
        if (skipIntroMode == 2 || !vod.resumeKey.startsWith("ep:")) return no("désactivé")
        val m = Regex("Saison (\\d+) · Épisode (\\d+)").find(vod.subtitle) ?: return no("numéro d'épisode inconnu")
        awaitCatalog()
        val series = seriesByKey(vod.parentKey) ?: return no("série introuvable dans la playlist")
        val id = tmdbIdFor(null, series) ?: return no("série non reconnue par TMDB")
        return com.razhalpox.iptvtablette.data.IntroDb.episode(id, m.groupValues[1].toInt(), m.groupValues[2].toInt(), durationMs) { imdbIdFor(id) }
    }
    var guideOpacity by mutableStateOf(prefs.guideOpacity)
        private set
    fun setGuideOpacityPref(v: Int) { guideOpacity = v; prefs.guideOpacity = v }

    /** Épisodes des séries déjà ouvertes (épisode suivant, et retour sur la fiche sans tout recharger). */
    private val seriesInfoCache = java.util.concurrent.ConcurrentHashMap<String, com.razhalpox.iptvtablette.data.SeriesInfo>()
    fun cachedSeriesInfo(key: String): com.razhalpox.iptvtablette.data.SeriesInfo? = seriesInfoCache[key]
    fun rememberSeriesInfo(key: String, info: com.razhalpox.iptvtablette.data.SeriesInfo) {
        seriesInfoCache[key] = info
        syncSeriesSeen(key, info)
    }

    /** Les épisodes d'une série, gardés en mémoire après le premier chargement ; null si le fournisseur ne répond pas. */
    private suspend fun seriesInfoOf(s: Series): com.razhalpox.iptvtablette.data.SeriesInfo? {
        val c = config ?: return null
        return seriesInfoCache[s.key] ?: try {
            withContext(Dispatchers.IO) { repo.seriesInfo(c, s) }.also { seriesInfoCache[s.key] = it }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
    }

    /** Fiches de films déjà ouvertes : elles se réaffichent aussitôt en revenant du lecteur. */
    private val movieInfoCache = java.util.concurrent.ConcurrentHashMap<String, MovieInfo>()
    fun cachedMovieInfo(key: String): MovieInfo? = movieInfoCache[key]
    fun rememberMovieInfo(key: String, info: MovieInfo) { movieInfoCache[key] = info }
    fun cachedDetails(key: String): com.razhalpox.iptvtablette.data.TmdbDetails? = detailsCache[key]

    /** L'épisode qui suit celui en cours : son titre, son image, et comment le lancer. */
    class NextEpisode(val label: String, val image: String?, val play: () -> Unit)

    /** La série d'un épisode en cours de lecture et ses épisodes (gardés en mémoire après le premier chargement). */
    private suspend fun seriesAndInfo(vod: PlayRequest.Vod): Pair<Series, com.razhalpox.iptvtablette.data.SeriesInfo>? {
        if (!vod.resumeKey.startsWith("ep:")) return null
        awaitCatalog()
        val series = seriesByKey(vod.parentKey) ?: return null
        return series to (seriesInfoOf(series) ?: return null)
    }

    /** Bouton de la fiche série : l'épisode à lancer et son libellé. */
    class ResumeTarget(val episode: com.razhalpox.iptvtablette.data.Episode, val label: String)

    /**
     * Où reprendre une série : le dernier épisode regardé s'il n'est pas fini, sinon le prochain qui n'est pas marqué
     * comme vu ; le premier épisode si la série n'a jamais été commencée ; null si tout est vu.
     */
    fun resumeTargetFor(series: Series, info: com.razhalpox.iptvtablette.data.SeriesInfo): ResumeTarget? {
        val all = info.seasons.toSortedMap().values.flatten()
        // La saison 0 (épisodes spéciaux) n'est pas le début de la série
        val first = all.firstOrNull { it.season > 0 } ?: all.firstOrNull() ?: return null
        fun tag(e: com.razhalpox.iptvtablette.data.Episode) = "S${e.season} É${e.number}"
        // Mémorisé depuis cette version, sinon d'après « Continuer à regarder »
        val last = prefs.lastEpisode(series.key)
            ?: continueForCurrent().firstOrNull { it.parentKey == series.key && it.key.startsWith("ep:") }?.let { it.key.removePrefix("ep:") to false }
        val i = all.indexOfFirst { it.id == last?.first }
        if (i < 0 && all.none { isSeen("ep:${it.id}") }) return ResumeTarget(first, "Regarder · ${tag(first)}")
        if (i >= 0 && last?.second == false) return ResumeTarget(all[i], "Reprendre · ${tag(all[i])}")
        val next = all.drop(i + 1).firstOrNull { !isSeen("ep:${it.id}") && (it.season > 0 || first.season == 0) } ?: return null
        return ResumeTarget(next, "Épisode suivant · ${tag(next)}")
    }

    /** Épisodes de la série en cours, pour le panneau « Épisodes » du lecteur. */
    class EpisodeList(val series: Series, val seasons: List<Pair<Int, List<com.razhalpox.iptvtablette.data.Episode>>>, val currentId: String)

    suspend fun episodesFor(vod: PlayRequest.Vod): EpisodeList? {
        val (series, info) = seriesAndInfo(vod) ?: return null
        val seasons = info.seasons.toSortedMap().filterValues { it.isNotEmpty() }.map { (k, v) -> k to v }
        if (seasons.isEmpty()) return null
        return EpisodeList(series, seasons, vod.resumeKey.removePrefix("ep:"))
    }

    /** Lance un autre épisode depuis le lecteur (il remplace la lecture en cours). */
    fun playEpisodeFromPlayer(series: Series, e: com.razhalpox.iptvtablette.data.Episode) = replacePlayer { playEpisode(series, e) }

    suspend fun nextEpisodeFor(vod: PlayRequest.Vod): NextEpisode? {
        val id = vod.resumeKey.removePrefix("ep:")
        val (series, info) = seriesAndInfo(vod) ?: return null
        run {
            val all = info.seasons.toSortedMap().values.flatten()
            val i = all.indexOfFirst { it.id == id }
            val next = all.getOrNull(i + 1)?.takeIf { i >= 0 } ?: return null
            return NextEpisode(episodeLabel(series, next), next.image ?: series.cover) { replacePlayer { playEpisode(series, next) } }
        }
    }

    /** Remplace le lecteur en cours par une autre lecture (épisode suivant). */
    private fun replacePlayer(start: () -> Unit) {
        // L'élément d'où l'on vient reste le même : la sélection y reviendra en quittant le nouvel épisode
        val from = stack.lastOrNull()?.let { openedFrom[it] }
        if (stack.lastOrNull() is Screen.Player) back()
        start()
        val opened = stack.lastOrNull() as? Screen.Player ?: return
        val key = (opened.request as? PlayRequest.Vod)?.resumeKey.orEmpty()
        openedFrom[opened] = when {
            from == null -> return
            // Épisodes enchaînés : de retour sur la fiche, on se retrouve sur le dernier regardé
            from.startsWith(FROM_EPISODE) && key.startsWith("ep:") -> FROM_EPISODE + key.removePrefix("ep:")
            else -> from
        }
    }

    fun playCatchup(ch: Channel, p: Programme, from: String? = null) {
        val replay = Replay(ch, p.start / 60_000 * 60_000, p.stop)
        val url = replayUrl(replay, 0) ?: return
        navigate(Screen.Player(PlayRequest.Vod(ch.name, "Replay · ${p.title} · ${formatTime(p.start)}", url, "", replay = replay)), from)
    }

    /** Adresse d'un replay, à partir de la minute [minute] de l'émission. */
    fun replayUrl(r: Replay, minute: Long): String? =
        config?.let { repo.catchupUrl(it, r.channel, r.start + minute * 60_000, r.stop, account?.serverTimezone ?: "") }

    /** Replay d'une émission en cours, arrivé jusqu'au direct : la chaîne reprend (sans l'ouvrir deux fois si on en venait). */
    fun replayToLive(r: Replay) {
        val before = (stack.getOrNull(stack.lastIndex - 1) as? Screen.Player)?.request as? PlayRequest.Live
        if (before != null && before.channels.getOrNull(liveIndexMemory[before] ?: before.index)?.key == r.channel.key) back()
        else switchToChannel(r.channel)
    }

    // ---------- Reprendre la lecture ----------

    var continueItems by mutableStateOf(prefs.continueList)
        private set

    /**
     * Change à chaque position enregistrée. En quittant le lecteur, la fiche se dessine juste avant que la dernière
     * position soit écrite : grâce à ce compteur, elle la relit (un film terminé proposait encore « Reprendre à… »).
     */
    var progressStamp by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** Position de reprise d'un film ou d'un épisode, toujours à jour à l'écran. */
    fun resumeOf(key: String): Long = progressStamp.let { prefs.getResume(key) }

    /** Appelé régulièrement par le lecteur : position de reprise + rangée « Reprendre la lecture ». */
    fun recordProgress(v: PlayRequest.Vod, position: Long, duration: Long) {
        if (v.resumeKey.isEmpty()) return
        if (beforeSeen?.keys?.contains(v.resumeKey) == true) beforeSeen = null // regardé depuis : on ne revient plus à l'ancienne position
        prefs.setResume(v.resumeKey, position, duration)
        progressStamp++
        if (duration <= 0) return
        val finished = isFinished(position, duration)
        // Dernier épisode de la série (bouton « Reprendre » de la fiche)
        if (v.resumeKey.startsWith("ep:") && v.parentKey.isNotEmpty() && (position >= 30_000 || finished)) {
            prefs.setLastEpisode(v.parentKey, v.resumeKey.removePrefix("ep:"), finished)
        }
        val started = position >= 60_000
        if (started || finished) rememberWatched(v)
        val list = continueItems.filter { it.key != v.resumeKey }.toMutableList()
        if (started && !finished) {
            list.add(
                0,
                ContinueItem(
                    v.resumeKey, config?.cacheId() ?: "", v.title, v.subtitle, v.image, v.url, v.parentKey,
                    position, duration, System.currentTimeMillis(),
                )
            )
        }
        val n = list.take(30)
        if (n != continueItems) {
            continueItems = n
            prefs.continueList = n
        }
        if (finished && (v.resumeKey.startsWith("movie:") || v.resumeKey.startsWith("ep:"))) watchedToEnd(v)
    }

    fun continueForCurrent(): List<ContinueItem> {
        val id = config?.cacheId() ?: return emptyList()
        return continueItems.filter { it.playlistId == id }
    }

    fun resume(item: ContinueItem, from: String? = null) {
        val url = config?.let { repo.currentVodUrl(it, item.url) } ?: item.url
        navigate(Screen.Player(PlayRequest.Vod(item.title, item.subtitle, url, item.key, item.image, item.parentKey)), from)
    }

    fun removeContinue(key: String) {
        continueItems = continueItems.filter { it.key != key }
        prefs.continueList = continueItems
        prefs.setResume(key, 0, 0)
        progressStamp++
    }

    /** Où en est ce film ou cet épisode, de 0 à 1 ; 0 s'il n'est pas en cours. */
    fun progressOf(key: String): Float = continueItems.firstOrNull { it.key == key }?.progress ?: 0f

    // ---------- Historique ----------

    /** Films et séries regardés dans l'appli, du plus récent au plus ancien. */
    var history by mutableStateOf(prefs.history ?: earlierHistory())
        private set

    /** Jamais rempli : ce que l'appli savait déjà (« Reprendre la lecture », puis ce qui a été lancé un jour, sans date). */
    private fun earlierHistory(): List<Watched> {
        val dated = prefs.continueList.sortedByDescending { it.updated }.map { Watched(it.parentKey.ifEmpty { it.key }, it.updated, shortEpisode(it.subtitle)) }
        val all = (dated + prefs.startedBefore().map { Watched(it, 0) }).filter { it.isMovie || it.key.startsWith("series:") }.distinctBy { it.key }
        if (all.isNotEmpty()) prefs.history = all
        return all
    }

    private fun saveHistory(list: List<Watched>) {
        val (movies, series) = list.partition { it.isMovie }
        history = movies.take(HISTORY_MAX) + series.take(HISTORY_MAX)
        prefs.history = history
    }

    private fun rememberWatched(v: PlayRequest.Vod) {
        // Un épisode compte pour sa série ; un replay ou un enregistrement n'est ni l'un ni l'autre
        val key = if (v.resumeKey.startsWith("ep:")) v.parentKey else v.resumeKey.takeIf { it.startsWith("movie:") }.orEmpty()
        if (key.isEmpty()) return
        val w = Watched(key, System.currentTimeMillis(), if (key == v.resumeKey) "" else shortEpisode(v.subtitle))
        // Appelé toutes les 10 secondes : rien à réécrire tant que c'est la même vidéo
        val last = history.firstOrNull { it.isMovie == w.isMovie }
        if (last != null && last.key == key && last.episode == w.episode && w.time - last.time in 0..600_000) return
        saveHistory(listOf(w) + history.filter { it.key != key })
        // Le même film dans une autre version (4K, 1080p…) n'est pas un deuxième film
        if (w.isMovie) movieByKeyMap[key]?.let { m ->
            viewModelScope.launch {
                val others = movieVersions(m).mapTo(HashSet()) { it.movie.key } - key
                if (history.any { it.key in others }) saveHistory(history.filter { it.key !in others })
            }
        }
    }

    /** Retire un titre de l'historique affiché ; à la télécommande, la sélection passe au voisin au lieu de repartir au menu. */
    fun forgetWatched(key: String) {
        val movie = key.startsWith("movie:")
        val shown = if (movie) moviesFor(CAT_HIST).map { it.key } else seriesFor(CAT_HIST).map { it.key }
        val i = shown.indexOf(key)
        val next = shown.getOrNull(i + 1) ?: shown.getOrNull(i - 1)
        if (next != null) returnTo = (if (movie) FROM_MOVIES else FROM_SERIES) + next else focusContent++
        saveHistory(history.filter { it.key != key })
    }

    fun clearHistory(movies: Boolean) {
        saveHistory(history.filter { it.isMovie != movies })
        focusContent++ // boîtier TV : les affiches disparaissent, la sélection revient sur la catégorie
    }

    fun movieByKey(key: String): Movie? = movieByKeyMap[key]
    fun seriesByKey(key: String): Series? = seriesByKeyMap[key]

    // ---------- Accueil ----------

    /**
     * Rangées de l'accueil tirées de la playlist : préparées en arrière-plan, elles sont déjà prêtes quand l'écran se
     * dessine. À l'ouverture, ce sont celles de la dernière fois, en attendant la playlist. Null : rien à montrer encore.
     */
    var homeLists by mutableStateOf<HomeLists?>(null)
        private set
    /** Ce dont viennent les recommandations affichées. */
    private var shownBasis: HomeBasis? = null

    private fun buildHomeLists() = HomeLists(
        hero = heroMovies(),
        news = moviesFor(CAT_NEW).take(30),
        topRated = topRatedMovies(),
        favMovies = favoriteMovies().take(30),
        favSeries = favoriteSeries().take(30),
        favChannels = channelsFor(CAT_FAV),
        recentChannels = channelsFor(CAT_RECENT),
        movieCats = orderedCategories(TYPE_MOVIE, false).take(5).map { it to moviesFor(it.id).take(24) },
        seriesCats = orderedCategories(TYPE_SERIES, false).take(4).map { it to seriesFor(it.id).take(24) },
    )

    /** Autre playlist : rien de l'ancienne ne doit rester à l'écran. */
    private fun clearHome() {
        trendJob?.cancel()
        homeLists = null
        shownBasis = null
        trendMovies = emptyList()
        trendSeries = emptyList()
        trendLoading = false
        recRows = emptyList()
        becauseRows = emptyList()
    }

    /** Lit l'accueil enregistré de cette playlist, sur un autre fil : l'appli continue de se préparer pendant ce temps. */
    private fun readLastHome(c: PlaylistConfig): FutureTask<SavedHome?> {
        val file = repo.homeFile(c)
        return FutureTask { HomeStore.load(file) }.also { Thread(it, "accueil").start() }
    }

    /**
     * Remet à l'écran l'accueil de la dernière fois, sans attendre la playlist. La lecture dure un instant : on lui laisse
     * [wait] millisecondes pour qu'il soit là dès la première image ; au-delà, il s'affiche quand il est prêt.
     */
    private fun showLastHome(task: FutureTask<SavedHome?>, wait: Long) {
        val c = config ?: return
        try {
            task.get(wait, TimeUnit.MILLISECONDS)?.let { show(it) }
        } catch (_: TimeoutException) {
            viewModelScope.launch {
                val saved = withContext(Dispatchers.IO) { try { task.get() } catch (_: ExecutionException) { null } }
                if (saved != null && config === c && homeLists == null) show(saved)
            }
        } catch (_: ExecutionException) {
            // Illisible : on attend la playlist
        }
    }

    private fun show(h: SavedHome) {
        // Ce qui a été masqué ou verrouillé depuis n'apparaît pas (ni ce qui n'était visible qu'avec le code parental)
        val hm = effectiveHidden(TYPE_MOVIE)
        val hs = effectiveHidden(TYPE_SERIES)
        fun films(l: List<Movie>) = l.filter { it.categoryId !in hm }
        fun rows(l: List<RecRow>) = l.map { r -> r.copy(entries = r.entries.filter { (it.movie?.categoryId ?: "") !in hm && (it.series?.categoryId ?: "") !in hs }) }
            .filter { it.entries.size >= 4 }
        val lockedM = lockedNow(TYPE_MOVIE)
        val lockedS = lockedNow(TYPE_SERIES)
        val lockedL = lockedNow(TYPE_LIVE)
        val hiddenCh = channelPrefs.hidden + lockedChannels()
        fun chans(l: List<Channel>) = l.filter { it.categoryId !in lockedL && it.key !in hiddenCh }
        val l = h.lists
        trendMovies = h.trendMovies.filter { it.second.categoryId !in hm }
        trendSeries = h.trendSeries.filter { it.second.categoryId !in hs }
        recRows = rows(h.recRows)
        becauseRows = rows(h.becauseRows)
        shownBasis = h.basis
        savedHome = h
        homeLists = HomeLists(
            hero = films(l.hero), news = films(l.news), topRated = films(l.topRated),
            favMovies = l.favMovies.filter { it.key in favorites && it.categoryId !in lockedM },
            favSeries = l.favSeries.filter { it.key in favorites && it.categoryId !in lockedS },
            favChannels = chans(l.favChannels).filter { it.key in favorites },
            recentChannels = chans(l.recentChannels),
            movieCats = l.movieCats.filter { it.first.id !in hm },
            seriesCats = l.seriesCats.filter { it.first.id !in hs },
        )
        Chrono.mark("accueil de la dernière fois")
    }

    private var savedHome: SavedHome? = null
    private var saveHomeJob: kotlinx.coroutines.Job? = null

    /** Enregistre l'accueil affiché, pour la prochaine ouverture (une seule fois quand plusieurs rangées changent à la suite). */
    private fun saveHomeSoon() {
        saveHomeJob?.cancel()
        saveHomeJob = viewModelScope.launch {
            delay(1500)
            val c = config ?: return@launch
            val lists = homeLists ?: return@launch
            // Pas d'accueil à moitié prêt : les recommandations n'ont pas encore été cherchées
            if (catalog == null || tmdbKey.isNotEmpty() && shownBasis == null) return@launch
            val h = SavedHome(shownBasis, trendMovies, trendSeries, recRows, becauseRows, lists)
            if (h == savedHome) return@launch
            withContext(Dispatchers.IO) { HomeStore.save(repo.homeFile(c), h) }
            savedHome = h
        }
    }

    // ---------- Tendances (TMDB) ----------

    /** Clé TMDB intégrée à Nexora (plus rien à saisir dans les réglages). */
    val tmdbKey: String = com.razhalpox.iptvtablette.BuildConfig.TMDB_KEY
    var trendMovies by mutableStateOf<List<Pair<TrendItem, Movie>>>(emptyList())
        private set
    var trendSeries by mutableStateOf<List<Pair<TrendItem, Series>>>(emptyList())
        private set
    private var trendRaw: Pair<List<TrendItem>, List<TrendItem>>? = null
    private var trendFetchedAt = 0L
    private val trendFile get() = java.io.File(getApplication<Application>().filesDir, "tendances.json")
    /** Vrai pendant la recherche des tendances : l'accueil garde la place du bandeau au lieu d'afficher autre chose entre-temps. */
    var trendLoading by mutableStateOf(false)
        private set
    private var indexedCatalog: Catalog? = null
    private val indexLock = Mutex()

    /** Index pour retrouver un titre dans le catalogue (tendances, versions d'un film, acteurs) : calculés une fois par catalogue. */
    private suspend fun ensureTitleIndexes(cat: Catalog) = indexLock.withLock {
        if (sameCatalog(indexedCatalog, cat)) return@withLock
        withContext(Dispatchers.Default) {
            val m = async { cat.movies.groupBy { Tmdb.norm(it.name) } }
            val s = async { cat.series.groupBy { Tmdb.norm(it.name) } }
            val mt = async { cat.movies.filter { it.tmdbId > 0 }.groupBy { it.tmdbId } }
            val st = async { cat.series.filter { it.tmdbId > 0 }.groupBy { it.tmdbId } }
            movieTitleIndex = m.await(); seriesTitleIndex = s.await(); movieTmdbIndex = mt.await(); seriesTmdbIndex = st.await()
        }
        indexedCatalog = cat
        Chrono.mark("titres indexés")
    }

    @Volatile private var movieTitleIndex: Map<String, List<Movie>> = emptyMap()
    @Volatile private var seriesTitleIndex: Map<String, List<Series>> = emptyMap()
    @Volatile private var movieTmdbIndex: Map<Int, List<Movie>> = emptyMap()
    @Volatile private var seriesTmdbIndex: Map<Int, List<Series>> = emptyMap()

    private var trendJob: kotlinx.coroutines.Job? = null
    private var rematchJob: kotlinx.coroutines.Job? = null

    /** Catégories affichées ou verrouillées modifiées : les recommandations sont recalculées (sans retélécharger). */
    private fun rematchHome() {
        if (catalog == null) return
        rematchJob?.cancel()
        rematchJob = viewModelScope.launch { delay(400); loadTrending() }
    }

    private fun recent(time: Long) = System.currentTimeMillis() - time < TMDB_MAX_AGE_MS

    /**
     * Recommandations de l'accueil. Rien n'est refait si elles ont déjà été calculées avec la même playlist, les mêmes
     * catégories et des listes TMDB récentes. [later] : l'accueil est déjà à l'écran, son ouverture passe d'abord.
     */
    fun loadTrending(later: Boolean = false) {
        val key = tmdbKey
        val cat = catalog ?: return
        val c = config ?: return
        trendJob?.cancel()
        if (key.isEmpty()) {
            trendMovies = emptyList(); trendSeries = emptyList()
            return
        }
        val empty = trendMovies.isEmpty() && trendSeries.isEmpty()
        trendJob = viewModelScope.launch {
            var basis = HomeBasis(
                repo.catalogTime(c), 0L, 0L, effectiveHidden(TYPE_MOVIE).hashCode() * 31 + effectiveHidden(TYPE_SERIES).hashCode(),
                continueForCurrent().map { it.parentKey }.filter { it.isNotEmpty() }.distinct().take(2).joinToString(),
            )
            val shown = shownBasis
            if (shown != null && shown == basis.copy(trends = shown.trends, lists = shown.lists) && recent(shown.trends) && recent(shown.lists)) {
                trendLoading = false
                delay(2 * HOME_FIRST_MS)
                ensureTitleIndexes(cat) // prêt d'avance pour les versions d'un film, « Similaires » et les acteurs
                return@launch
            }
            trendLoading = empty
            if (empty) launch { delay(1500); trendLoading = false } // jamais plus d'1,5 s d'attente à l'écran
            else if (later) delay(HOME_FIRST_MS)
            try {
                loadTrends(key, cat, empty)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // TMDB injoignable : l'accueil garde ce qu'il affiche, on réessaiera à la prochaine ouverture
            }
            trendLoading = false
            // Puis les autres rangées de recommandations de l'accueil
            val complete = try {
                loadHomeRows(key, cat)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            Chrono.mark("rangées recalculées")
            if (!sameCatalog(catalog, cat)) return@launch
            basis = basis.copy(trends = trendFetchedAt, lists = if (complete) homeFetchedAt else 0L)
            shownBasis = basis
            saveHomeSoon()
        }
    }

    /** Tendances de la semaine présentes dans la playlist. [empty] : rien à l'écran, celles de la dernière fois dépannent. */
    private suspend fun loadTrends(key: String, cat: Catalog, empty: Boolean) {
        suspend fun match(raw: Pair<List<TrendItem>, List<TrendItem>>) {
            ensureTitleIndexes(cat)
            val (m, s) = withContext(Dispatchers.Default) {
                raw.first.mapNotNull { t -> matchMovie(t)?.let { t to it } }.distinctBy { it.second.key } to
                    raw.second.mapNotNull { t -> matchSeries(t)?.let { t to it } }.distinctBy { it.second.key }
            }
            if (!sameCatalog(catalog, cat)) return
            trendMovies = m
            trendSeries = s
        }
        if (trendRaw == null) {
            withContext(Dispatchers.IO) { com.razhalpox.iptvtablette.data.TrendCache.load(trendFile) }?.let { (m, s, t) ->
                trendRaw = m to s
                trendFetchedAt = t
            }
        }
        if (!recent(trendFetchedAt)) {
            if (empty) trendRaw?.let { match(it) }
            try {
                val new = coroutineScope {
                    val m = async { Tmdb.trending(key, tv = false) }
                    val t = async { Tmdb.trending(key, tv = true) }
                    m.await() to t.await()
                }
                trendRaw = new
                trendFetchedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) { com.razhalpox.iptvtablette.data.TrendCache.save(trendFile, new.first, new.second, trendFetchedAt) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (trendRaw == null) throw e // TMDB injoignable : sinon, on garde les précédentes
            }
        }
        trendRaw?.let { match(it) }
    }

    // ---------- Recommandations TMDB de l'accueil ----------

    private class RowSpec(val id: String, val title: String, val tv: Boolean, val path: String, val pages: Int, val extra: String = "")

    private fun homeSpecs(): List<RowSpec> {
        val today = java.time.LocalDate.now()
        val m6 = today.minusMonths(6)
        val y1 = today.minusYears(1)
        fun g(id: String, title: String, genre: Int, tv: Boolean) = RowSpec(
            id, title, tv, if (tv) "discover/tv" else "discover/movie", 3,
            "&sort_by=popularity.desc&vote_count.gte=${if (tv) 100 else 200}&with_genres=$genre",
        )
        return listOf(
            RowSpec("pop_m", "Films populaires en ce moment", false, "movie/popular", 3),
            RowSpec("pop_s", "Séries populaires en ce moment", true, "tv/popular", 3),
            RowSpec("new_m", "Sorties récentes", false, "discover/movie", 3,
                "&sort_by=popularity.desc&vote_count.gte=20&primary_release_date.gte=$m6&primary_release_date.lte=$today"),
            RowSpec("new_s", "Nouvelles séries", true, "discover/tv", 3,
                "&sort_by=popularity.desc&vote_count.gte=10&first_air_date.gte=$y1&first_air_date.lte=$today"),
            g("g_action", "Action", 28, false),
            g("g_comedy", "Comédies", 35, false),
            g("g_anim", "Animation", 16, false),
            g("g_thriller", "Thrillers", 53, false),
            g("g_sf", "Science-fiction", 878, false),
            g("g_horror", "Horreur", 27, false),
            g("gs_crime", "Séries policières", 80, true),
            g("gs_comedy", "Séries comiques", 35, true),
            g("gs_sf", "Séries de science-fiction et fantastique", 10765, true),
            RowSpec("top_m", "Les films les mieux notés", false, "movie/top_rated", 5),
            RowSpec("top_s", "Les séries les mieux notées", true, "tv/top_rated", 5),
        )
    }

    /** Rangées « Populaires », « Sorties récentes », genres, « Mieux notés » : uniquement ce qui existe chez le fournisseur. */
    var recRows by mutableStateOf<List<RecRow>>(emptyList())
        private set
    /** Rangées « Parce que tu as regardé… ». */
    var becauseRows by mutableStateOf<List<RecRow>>(emptyList())
        private set
    private var homeRaw: Map<String, List<TrendItem>>? = null
    private var homeFetchedAt = 0L
    private val homeFile get() = java.io.File(getApplication<Application>().filesDir, "tmdb_accueil.json")

    private fun matchEntries(list: List<TrendItem>?, tv: Boolean): List<RecEntry> =
        list.orEmpty().mapNotNull { t ->
            if (tv) matchSeries(t)?.let { RecEntry(t, null, it) } else matchMovie(t)?.let { RecEntry(t, it, null) }
        }.distinctBy { it.key }

    /** Faux si une partie n'a pas pu être téléchargée (l'ancien contenu reste, on réessaie à la prochaine ouverture). */
    private suspend fun loadHomeRows(key: String, cat: Catalog): Boolean {
        val specs = homeSpecs()
        if (homeRaw == null) {
            withContext(Dispatchers.IO) { com.razhalpox.iptvtablette.data.TrendCache.loadLists(homeFile) }?.let { (m, t) ->
                homeRaw = m
                homeFetchedAt = t
            }
        }
        val old = homeRaw.orEmpty()
        var complete = true
        if (!recent(homeFetchedAt) || specs.any { it.id !in old }) {
            val got = coroutineScope {
                specs.map { sp ->
                    async {
                        try {
                            Tmdb.list(key, sp.path, sp.tv, sp.pages, sp.extra)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll()
            }
            complete = got.all { it != null }
            if (got.any { it != null }) {
                val raw = specs.indices.associate { i -> specs[i].id to (got[i] ?: old[specs[i].id].orEmpty()) }
                homeRaw = raw
                if (complete) {
                    homeFetchedAt = System.currentTimeMillis()
                    withContext(Dispatchers.IO) { com.razhalpox.iptvtablette.data.TrendCache.saveLists(homeFile, raw, homeFetchedAt) }
                }
            }
        }
        val raw = homeRaw ?: return false
        ensureTitleIndexes(cat)
        val rows = withContext(Dispatchers.Default) {
            specs.mapNotNull { sp ->
                val e = matchEntries(raw[sp.id], sp.tv)
                if (e.size >= 4) RecRow(sp.id, sp.title, e.take(24)) else null
            }
        }
        if (!sameCatalog(catalog, cat)) return false
        recRows = rows
        val because = loadBecause(key) ?: return false
        becauseRows = because
        return complete
    }

    /** « Parce que tu as regardé… » : recommandations TMDB à partir des 2 derniers films ou séries regardés. Null : TMDB injoignable. */
    private suspend fun loadBecause(key: String): List<RecRow>? {
        val sources = continueForCurrent().mapNotNull { c ->
            movieByKeyMap[c.parentKey]?.let { it.key to (it as Any) } ?: seriesByKeyMap[c.parentKey]?.let { it.key to (it as Any) }
        }.distinctBy { it.first }.take(2)
        val out = ArrayList<RecRow>()
        for ((k, src) in sources) {
            val movie = src as? Movie
            val series = src as? Series
            val tv = series != null
            val list = try {
                val id = findTmdbId(movie, series) ?: continue
                Tmdb.list(key, "${if (tv) "tv" else "movie"}/$id/recommendations", tv, 2)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
            val e = withContext(Dispatchers.Default) { matchEntries(list, tv).filter { it.key != k } }
            if (e.size >= 4) {
                out.add(RecRow("because_$k", "Parce que tu as regardé « ${Tmdb.displayTitle(movie?.name ?: series?.name.orEmpty())} »", e.take(24)))
            }
        }
        return out
    }

    private val tmdbIds = HashMap<String, Int>()

    /** Identifiant TMDB d'un film ou d'une série du catalogue : donné par le fournisseur, sinon trouvé par recherche. */
    suspend fun tmdbIdFor(movie: Movie?, series: Series?): Int? = try {
        findTmdbId(movie, series)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Même chose, mais une erreur de réseau n'est pas confondue avec un titre inconnu. */
    private suspend fun findTmdbId(movie: Movie?, series: Series?): Int? {
        val key = tmdbKey.ifEmpty { return null }
        val k = movie?.key ?: series?.key ?: return null
        (movie?.tmdbId ?: series?.tmdbId)?.takeIf { it > 0 }?.let { return it }
        tmdbIds[k]?.let { return it.takeIf { id -> id > 0 } }
        val name = movie?.name ?: series?.name.orEmpty()
        val id = Tmdb.search(key, Tmdb.displayTitle(name).replace(Regex("""\s*\((?:19|20)\d{2}\)"""), ""), Tmdb.yearOf(name), series != null)
        tmdbIds[k] = id ?: 0
        return id
    }

    private val detailsCache = HashMap<String, com.razhalpox.iptvtablette.data.TmdbDetails>()

    /** Fiche TMDB (casting, bande-annonce, résumé) d'un film ou d'une série du catalogue. */
    suspend fun tmdbDetails(movie: Movie?, series: Series?): com.razhalpox.iptvtablette.data.TmdbDetails? {
        val k = movie?.key ?: series?.key ?: return null
        detailsCache[k]?.let { return it }
        val id = tmdbIdFor(movie, series) ?: return null
        return try {
            Tmdb.details(tmdbKey, id, series != null).also { detailsCache[k] = it }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun yearOk(t: TrendItem, name: String): Boolean {
        val y = Tmdb.yearOf(name) ?: return true
        val ty = t.year.toIntOrNull() ?: return true
        return kotlin.math.abs(ty - y.toInt()) <= 1
    }

    /**
     * Film du catalogue correspondant à un titre TMDB, pris uniquement dans les catégories affichées
     * (s'il existe en plusieurs langues, c'est la version d'une catégorie visible qui est choisie).
     */
    private fun matchMovie(t: TrendItem): Movie? {
        val h = effectiveHidden(TYPE_MOVIE)
        movieTmdbIndex[t.tmdbId]?.firstOrNull { it.categoryId !in h }?.let { return it }
        for (title in listOf(t.title, t.originalTitle)) {
            val n = Tmdb.norm(title)
            if (n.length < 2) continue
            movieTitleIndex[n]?.firstOrNull { it.categoryId !in h && yearOk(t, it.name) }?.let { return it }
        }
        return null
    }

    private fun matchSeries(t: TrendItem): Series? {
        val h = effectiveHidden(TYPE_SERIES)
        seriesTmdbIndex[t.tmdbId]?.firstOrNull { it.categoryId !in h }?.let { return it }
        for (title in listOf(t.title, t.originalTitle)) {
            val n = Tmdb.norm(title)
            if (n.length < 2) continue
            seriesTitleIndex[n]?.firstOrNull { it.categoryId !in h && yearOk(t, it.name) }?.let { return it }
        }
        return null
    }

    /** Résultats des pages « Acteur » et « Similaires » déjà ouvertes : elles se réaffichent aussitôt en revenant d'une fiche. */
    private val worksCache = HashMap<String, Pair<List<Movie>, List<Series>>>()
    private var worksCacheStamp: Any? = null
    private fun worksStamp(): Any = listOf(System.identityHashCode(catalog), parentalUnlocked, catHidden, catLocked)
    fun cachedWorks(key: String): Pair<List<Movie>, List<Series>>? = worksCache[key]?.takeIf { worksCacheStamp == worksStamp() }
    fun rememberWorks(key: String, w: Pair<List<Movie>, List<Series>>) {
        val stamp = worksStamp()
        if (stamp != worksCacheStamp) { worksCache.clear(); worksCacheStamp = stamp }
        worksCache[key] = w
    }

    /** Films et séries de ta playlist dans lesquels a joué cet acteur (filmographie TMDB rapprochée du catalogue). */
    suspend fun actorWorks(person: com.razhalpox.iptvtablette.data.CastMember, within: CategoryScope? = null): Pair<List<Movie>, List<Series>>? {
        val cat = awaitCatalog() ?: return null
        if (tmdbKey.isBlank() || person.id <= 0) return null
        val credits = creditsCache[actorKey(person)] ?: try {
            Tmdb.personCredits(tmdbKey, person.id, person.directs).also { if (creditsCache.size > 40) creditsCache.clear(); creditsCache[actorKey(person)] = it }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return null }
        return strictMatch(cat, credits, within)
    }
    private val creditsCache = HashMap<String, List<TrendItem>>()

    /**
     * Films et séries du catalogue qui correspondent à une liste TMDB, dans l'ordre de la liste.
     * Rapprochement plus strict que pour les tendances : même identifiant TMDB, ou même titre ET
     * même année (à un an près) ; un titre du fournisseur rattaché à une autre œuvre TMDB est écarté.
     * [within] : seulement ce qui est dans cette catégorie (un même film est souvent dans plusieurs).
     */
    private suspend fun strictMatch(cat: Catalog, items: List<TrendItem>, within: CategoryScope? = null): Pair<List<Movie>, List<Series>> {
        return withContext(Dispatchers.Default) {
            ensureTitleIndexes(cat)
            val lockedM = lockedNow(TYPE_MOVIE)
            val lockedS = lockedNow(TYPE_SERIES)
            val hm = effectiveHidden(TYPE_MOVIE)
            val hs = effectiveHidden(TYPE_SERIES)
            val only = within?.let { c -> if (c.type == TYPE_MOVIE) moviesFor(c.id).mapTo(HashSet()) { it.key } else seriesFor(c.id).mapTo(HashSet()) { it.key } }
            fun shown(m: Movie) = m.categoryId !in hm && (only == null || m.key in only)
            fun shown(s: Series) = s.categoryId !in hs && (only == null || s.key in only)
            fun ok(itemTmdb: Int, itemYear: Int, name: String, t: TrendItem): Boolean {
                if (itemTmdb > 0) return itemTmdb == t.tmdbId
                val y = itemYear.takeIf { it > 1900 } ?: Tmdb.yearOf(name)?.toInt()
                val ty = t.year.toIntOrNull() ?: return false
                return y != null && kotlin.math.abs(y - ty) <= 1
            }
            fun findMovie(t: TrendItem): Movie? {
                movieTmdbIndex[t.tmdbId]?.firstOrNull { shown(it) }?.let { return it }
                for (title in listOf(t.title, t.originalTitle)) {
                    val n = Tmdb.norm(title)
                    if (n.length < 2) continue
                    movieTitleIndex[n]?.firstOrNull { shown(it) && ok(it.tmdbId, it.year, it.name, t) }?.let { return it }
                }
                return null
            }
            fun findSeries(t: TrendItem): Series? {
                seriesTmdbIndex[t.tmdbId]?.firstOrNull { shown(it) }?.let { return it }
                for (title in listOf(t.title, t.originalTitle)) {
                    val n = Tmdb.norm(title)
                    if (n.length < 2) continue
                    seriesTitleIndex[n]?.firstOrNull { shown(it) && ok(it.tmdbId, it.year, it.name, t) }?.let { return it }
                }
                return null
            }
            val movies = items.filter { !it.isTv }.mapNotNull { findMovie(it) }.filter { it.categoryId !in lockedM }.distinctBy { it.key }
            val series = items.filter { it.isTv }.mapNotNull { findSeries(it) }.filter { it.categoryId !in lockedS }.distinctBy { it.key }
            movies to series
        }
    }

    /**
     * « Similaires » : recommandations TMDB (puis titres proches) pour ce film ou cette série,
     * gardées seulement si elles sont dans la playlist. null si TMDB n'est pas disponible.
     */
    suspend fun similarTo(movie: Movie?, series: Series?): Pair<List<Movie>, List<Series>>? {
        val cat = awaitCatalog() ?: return null
        val key = tmdbKey.ifEmpty { return null }
        val id = tmdbIdFor(movie, series) ?: return null
        val tv = series != null
        val kind = if (tv) "tv" else "movie"
        val items = ArrayList<TrendItem>()
        for (path in listOf("$kind/$id/recommendations", "$kind/$id/similar")) {
            try {
                items += Tmdb.list(key, path, tv, 3)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                if (items.isEmpty() && path.endsWith("similar")) return null
            }
        }
        val (m, s) = strictMatch(cat, items.filter { it.tmdbId != id }.distinctBy { it.tmdbId })
        // Sans l'œuvre elle-même (une autre version du même titre peut ressortir par son nom)
        return m.filter { it.key != movie?.key && (movie == null || Tmdb.norm(it.name) != Tmdb.norm(movie.name)) } to
            s.filter { it.key != series?.key && (series == null || Tmdb.norm(it.name) != Tmdb.norm(series.name)) }
    }

    /** Une version d'un film : le film du catalogue et son étiquette (« 4K », « 1080p · MULTI », nom de la catégorie…). */
    class MovieVersion(val movie: Movie, val label: String)

    /**
     * Toutes les versions d'un même film dans tes catégories affichées (1080p, 4K, 4K Light, VOSTFR…) :
     * même identifiant TMDB, ou même titre et même année.
     */
    suspend fun movieVersions(movie: Movie): List<MovieVersion> {
        val cat = awaitCatalog() ?: return emptyList()
        return withContext(Dispatchers.Default) {
            ensureTitleIndexes(cat)
            val h = effectiveHidden(TYPE_MOVIE)
            val year = Tmdb.yearOf(movie.name)
            val same = LinkedHashMap<String, Movie>()
            same[movie.key] = movie
            if (movie.tmdbId > 0) movieTmdbIndex[movie.tmdbId]?.forEach { if (it.categoryId !in h) same.putIfAbsent(it.key, it) }
            movieTitleIndex[Tmdb.norm(movie.name)]?.forEach { m ->
                val y = Tmdb.yearOf(m.name)
                val tmdbOk = movie.tmdbId <= 0 || m.tmdbId <= 0 || m.tmdbId == movie.tmdbId
                if (m.categoryId !in h && tmdbOk && (year == null || y == null || y == year)) same.putIfAbsent(m.key, m)
            }
            if (same.size < 2) return@withContext emptyList()
            val catNames = cat.movieCategories.associate { it.id to it.name }
            same.values.map { MovieVersion(it, versionLabel(it.name, catNames[it.categoryId].orEmpty())) }
        }
    }

    private fun versionLabel(name: String, category: String): String {
        val t = " ${name.uppercase()} | ${category.uppercase()} "
        val tags = ArrayList<String>()
        when {
            Regex("""\b(4K|UHD|2160P?)\b""").containsMatchIn(t) -> tags.add(if (Regex("""\b(LIGHT|LITE)\b""").containsMatchIn(t)) "4K Light" else "4K")
            Regex("""\b(1080P?|FHD|FULL ?HD)\b""").containsMatchIn(t) -> tags.add("1080p")
            Regex("""\b(720P?|HD)\b""").containsMatchIn(t) -> tags.add("720p")
            Regex("""\b(SD|480P?)\b""").containsMatchIn(t) -> tags.add("SD")
        }
        if (Regex("""\bHDR\b""").containsMatchIn(t)) tags.add("HDR")
        if (Regex("""\b(DOLBY ?VISION|DV)\b""").containsMatchIn(t)) tags.add("Dolby Vision")
        when {
            Regex("""\bMULTI\b""").containsMatchIn(t) -> tags.add("MULTI")
            Regex("""\bVOSTFR|VOST\b""").containsMatchIn(t) -> tags.add("VOSTFR")
        }
        return if (tags.isEmpty()) Tmdb.displayTitle(category).ifBlank { "Version" } else tags.joinToString(" · ")
    }

    /** Tendances visibles (sans les catégories masquées ou verrouillées). */
    fun visibleTrendMovies(): List<Pair<TrendItem, Movie>> {
        val h = effectiveHidden(TYPE_MOVIE)
        return if (h.isEmpty()) trendMovies else trendMovies.filter { it.second.categoryId !in h }
    }

    fun visibleTrendSeries(): List<Pair<TrendItem, Series>> {
        val h = effectiveHidden(TYPE_SERIES)
        return if (h.isEmpty()) trendSeries else trendSeries.filter { it.second.categoryId !in h }
    }

    // ---------- Accueil ----------

    /** Fiches détaillées (image de fond, résumé) des films mis à la une. */
    val heroInfo = androidx.compose.runtime.mutableStateMapOf<String, MovieInfo>()
    private val heroLoading = HashSet<String>()

    fun ensureHeroInfo(m: Movie) {
        val c = config ?: return
        if (!c.isXtream || m.key in heroInfo || !heroLoading.add(m.key)) return
        viewModelScope.launch {
            try {
                heroInfo[m.key] = repo.movieInfo(c, m)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                heroLoading.remove(m.key)
            }
        }
    }

    /** Films à la une : récents et plutôt bien notés, avec une affiche. */
    fun heroMovies(): List<Movie> {
        val recent = moviesFor(CAT_NEW).ifEmpty { moviesFor(CAT_ALL).take(400) }
        val good = recent.filter { !it.poster.isNullOrBlank() && (ratingValue(it.rating) ?: 0.0) >= 6.5 }
        return (good.ifEmpty { recent.filter { !it.poster.isNullOrBlank() } }).take(6)
    }

    fun topRatedMovies(): List<Movie> {
        val pool = moviesFor(CAT_NEW).ifEmpty { moviesFor(CAT_ALL) }
        return pool.mapNotNull { m -> ratingValue(m.rating)?.takeIf { it in 7.0..9.6 }?.let { m to it } }
            .sortedByDescending { it.second }.take(30).map { it.first }
    }

    // ---------- Réglages ----------

    fun setLiveFormatPref(f: String) {
        liveFormat = f
        prefs.liveFormat = f
    }

    fun saveLiveCategory(id: String) {
        liveCategory = id
        prefs.lastLiveCategory = id
    }

    fun updateUserAgentAndEpg(userAgent: String, epgUrl: String, epgUrl2: String) {
        val c = config ?: return
        val n = c.copy(userAgent = userAgent.trim(), epgUrl = epgUrl.trim(), epgUrl2 = epgUrl2.trim())
        val list = playlists.toMutableList()
        if (activeIndex in list.indices) list[activeIndex] = n
        playlists = list
        prefs.playlists = list
        config = n
    }

    // ---------- Recherche ----------

    /** Noms déjà normalisés (minuscules, sans accents), calculés une fois par catalogue : la recherche ne refait plus ce travail à chaque lettre. */
    private class SearchIndex(val cat: Catalog, val channels: Array<String>, val movies: Array<String>, val series: Array<String>)
    @Volatile private var searchIndex: SearchIndex? = null

    suspend fun search(query: String): SearchResults = withContext(Dispatchers.Default) {
        val q = normalize(query)
        val cat = awaitCatalog()
        if (q.length < 2 || cat == null) return@withContext SearchResults(emptyList(), emptyList(), emptyList())
        val idx = searchIndex?.takeIf { it.cat === cat } ?: coroutineScope {
            val c = async { Array(cat.channels.size) { normalize(cat.channels[it].name) } }
            val m = async { Array(cat.movies.size) { normalize(cat.movies[it].name) } }
            val s = async { Array(cat.series.size) { normalize(cat.series[it].name) } }
            SearchIndex(cat, c.await(), m.await(), s.await()).also { searchIndex = it }
        }
        // Uniquement dans les groupes visibles (ni masqués, ni verrouillés par le contrôle parental)
        val hc = effectiveHidden(TYPE_LIVE)
        val hm = effectiveHidden(TYPE_MOVIE)
        val hs = effectiveHidden(TYPE_SERIES)
        val hiddenCh = channelPrefs.hidden + lockedChannels()
        SearchResults(
            cat.channels.indices.asSequence().filter { cat.channels[it].let { c -> c.categoryId !in hc && c.key !in hiddenCh } && idx.channels[it].contains(q) }.map { cat.channels[it] }.take(100).toList(),
            cat.movies.indices.asSequence().filter { cat.movies[it].categoryId !in hm && idx.movies[it].contains(q) }.map { cat.movies[it] }.take(100).toList(),
            cat.series.indices.asSequence().filter { cat.series[it].categoryId !in hs && idx.series[it].contains(q) }.map { cat.series[it] }.take(100).toList(),
        )
    }

    /** Titres d'une seule catégorie. */
    suspend fun searchIn(c: CategoryScope, query: String): SearchResults = withContext(Dispatchers.Default) {
        val q = normalize(query)
        fun ok(name: String) = q.length >= 2 && normalize(name).contains(q)
        if (c.type == TYPE_MOVIE) SearchResults(emptyList(), moviesFor(c.id).filter { ok(it.name) }, emptyList())
        else SearchResults(emptyList(), emptyList(), seriesFor(c.id).filter { ok(it.name) })
    }

    private val peopleCache = HashMap<String, List<com.razhalpox.iptvtablette.data.FoundPerson>>()

    /**
     * Acteurs et cinéastes dont le nom ressemble à [query]. Null : personne, ou TMDB injoignable.
     * [titles] : des films ou des séries de la playlist portent déjà ce nom (« Rocky » est d'abord un film).
     * [within] : leurs films et leurs séries sont cherchés dans cette catégorie seulement.
     */
    suspend fun searchPeople(query: String, titles: Boolean, within: CategoryScope? = null): PeopleResults? {
        val key = tmdbKey.ifEmpty { return null }
        val text = query.replace(ACTOR_WORDS, "").trim()
        val q = words(text)
        if (text.length < 3 || q.isEmpty()) return null
        val found = peopleCache[text.lowercase()] ?: try {
            Tmdb.searchPeople(key, text).also { if (peopleCache.size > 60) peopleCache.clear(); peopleCache[text.lowercase()] = it }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return null }
        val list = found.filter { it.popularity >= (if (q.size > 1) 0.3 else 1.0) && nameMatches(q, words(it.member.name)) }
            // « JCVD », « The Rock » : un surnom que TMDB connaît
            .ifEmpty { if (titles) emptyList() else found.filter { it.popularity >= 4 } .take(1) }
            .sortedByDescending { it.popularity }.take(12)
        if (list.isEmpty()) return null
        // Celui qu'on cherche : nom complet, ou bien plus connu que ceux qui portent le même nom
        val top = list[0].takeIf {
            q.size > 1 || (list.size == 1 || it.popularity >= 2 * list[1].popularity) && (!titles || it.popularity >= 3)
        }
        val works = top?.member?.let { p ->
            val k = actorKey(p)
            if (within != null) actorWorks(p, within) else cachedWorks(k) ?: actorWorks(p)?.also { rememberWorks(k, it) }
        }
        return PeopleResults(
            list.map { it.member }, top?.member?.takeIf { works != null }, works?.first.orEmpty(), works?.second.orEmpty(),
            sure = top != null && q.size > 1 && top.popularity >= 1,
        )
    }

    /** Page d'un acteur déjà ouverte ou déjà cherchée (voir [cachedWorks]). */
    fun actorKey(p: com.razhalpox.iptvtablette.data.CastMember) = "actor/${p.id}" + if (p.directs) "/films" else ""

    private val notLetters = Regex("[^\\p{L}\\p{N}]+")
    private fun words(s: String): List<String> = normalize(s).split(notLetters).filter { it.isNotEmpty() }

    /** Chaque mot tapé commence un mot du nom (« tom cru » → Tom Cruise), ou il s'écrit pareil sans les espaces (« di caprio »). */
    private fun nameMatches(q: List<String>, name: List<String>): Boolean =
        q.all { w -> name.any { it.startsWith(w) } } || q.joinToString("") in name.joinToString("")

    var searches by mutableStateOf(prefs.searches)
        private set

    /** Retient une recherche qui a servi (les 10 dernières). « bat » disparaît quand on a fini de taper « batman ». */
    fun rememberSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        searches = (listOf(q) + searches.filter { !it.equals(q, true) && !q.startsWith(it, true) }).take(10)
        prefs.searches = searches
    }

    fun clearSearches() { searches = emptyList(); prefs.searches = searches }

    private val accents = Regex("\\p{Mn}+")

    private fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(accents, "")

    // Démarrage : placé en dernier pour que toutes les propriétés ci-dessus soient déjà initialisées
    init {
        applyRepoSettings()
        // anciens fichiers de mise à jour déjà installés, et accueil enregistré par les versions précédentes
        try {
            java.io.File(app.cacheDir, "maj").listFiles()?.forEach { it.delete() }
            java.io.File(app.filesDir, "accueil_instantane.json").delete()
        } catch (e: Exception) { }
        applyAccent(accentIndex)
        com.razhalpox.iptvtablette.data.CrashGuard.takeReport(app)?.let { r ->
            val parts = ArrayList<String>()
            if (r.vlcChannelKey != null) {
                vlcBlocked = vlcBlocked + r.vlcChannelKey
                prefs.vlcBlocked = vlcBlocked
                if (r.vlcChannelKey in vlcChannels) { vlcChannels = vlcChannels - r.vlcChannelKey; prefs.vlcChannels = vlcChannels }
                if (channelEngines[r.vlcChannelKey] == true) {
                    channelEngines = channelEngines - r.vlcChannelKey
                    prefs.channelEngines = channelEngines.map { (k, v) -> k + "|" + (if (v) "vlc" else "exo") }.toSet()
                }
                parts.add(
                    "Lunar TV s'est fermé pendant que VLC lisait « ${r.vlcChannelName} ». " +
                        "Cette chaîne restera désormais sur ExoPlayer (tu peux encore essayer VLC avec le bouton EXO/VLC)."
                )
            }
            if (r.errorText != null) parts.add("Détail de l'erreur (une photo de cet écran m'aidera à corriger) :\n\n" + r.errorText)
            crashMessage = parts.joinToString("\n\n")
        }
        val c = config
        if (c == null) stack.add(Screen.Setup()) else {
            stack.add(Screen.Main)
            reloadCategoryPrefs()
            // Après une fermeture anormale, on repart de la playlist, au cas où cet accueil en serait la cause
            if (crashMessage != null) repo.homeFile(c).delete() else lastHome?.let { showLastHome(it, 500) }
            refresh(force = false)
        }
        lastHome = null
        // Rangées de l'accueil : refaites en arrière-plan quand la playlist, les favoris ou les catégories changent
        viewModelScope.launch {
            snapshotFlow { listOf(catalog, favorites, recents, catOrders, catHidden, catLocked, parentalPin, parentalUnlocked, channelPrefs) }.collectLatest {
                if (catalog == null) return@collectLatest
                homeLists = withContext(Dispatchers.Default) { Chrono.step("rangées") { buildHomeLists() } }
                saveHomeSoon()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                now = System.currentTimeMillis()
            }
        }
    }
}
