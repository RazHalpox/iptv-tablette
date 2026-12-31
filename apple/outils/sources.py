#!/usr/bin/env python3
"""Prépare le code de Lunar TV pour Mac, iPhone et iPad à partir de celui de l'appli Android.

Rien n'est recopié à la main : les fichiers d'`app/src/main/java` sont repris à chaque compilation, puis retouchés
seulement là où ils parlent à Android (voir RETOUCHES). Une nouveauté ajoutée à l'appli Android arrive donc ici toute seule.

Si le code Android a changé à un endroit retouché, la compilation s'arrête et dit lequel : rien ne casse en silence.

Utilisation : sources.py mac|ios DOSSIER_DE_SORTIE
"""
import re
import sys
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
ANDROID = RACINE / "app/src/main/java"
PAQUET = "com/razhalpox/iptvtablette"

# Fichiers propres à Android : leur équivalent est écrit dans apple/lunar/src
EXCLUS = {
    "MainActivity.kt", "Autostart.kt", "RecordingService.kt",
    "data/Chrono.kt", "data/CrashGuard.kt", "data/Images.kt", "data/Updater.kt",
    "player/Afr.kt", "player/IptvExtractors.kt", "player/PlayerFactory.kt", "player/ReplaySource.kt",
}
# iOS arrête une appli qui n'est plus à l'écran : pas d'enregistrement de longue durée
EXCLUS_IOS = {"data/Recorder.kt"}

TOUS, MAC, IOS = ("mac", "ios"), ("mac",), ("ios",)


class Echec(Exception):
    pass


def simple(s):
    """Espaces insécables (« … », « ? ») ramenées à des espaces simples, sans changer la place des lettres."""
    return s.replace("\u00a0", " ").replace("\u202f", " ")


def texte(ancien, nouveau, fois=1, pour=TOUS):
    """Remplace un passage exact, qui doit se trouver [fois] fois dans le fichier."""
    def f(s):
        plat, cherche = simple(s), simple(ancien)
        n = plat.count(cherche)
        if n != fois:
            raise Echec(f"trouvé {n} fois au lieu de {fois} : {ancien[:110]!r}")
        morceaux, i = [], 0
        while (j := plat.find(cherche, i)) >= 0:
            morceaux += [s[i:j], nouveau]
            i = j + len(cherche)
        return "".join(morceaux) + s[i:]
    return pour, f


def bloc(debut, fin, nouveau, pour=TOUS):
    """Remplace tout ce qui va de [debut] (compris) à [fin] (non compris ; None : fin du fichier)."""
    def f(s):
        plat = simple(s)
        n = plat.count(simple(debut))
        if n != 1:
            raise Echec(f"début trouvé {n} fois : {debut[:110]!r}")
        i = plat.index(simple(debut))
        if fin is None:
            return s[:i] + nouveau
        j = plat.find(simple(fin), i + len(debut))
        if j < 0:
            raise Echec(f"fin introuvable : {fin[:110]!r}")
        return s[:i] + nouveau + s[j:]
    return pour, f


def imports(*noms, pour=TOUS):
    """Enlève ces imports (préfixes acceptés)."""
    def f(s):
        for n in noms:
            s2 = re.sub(rf"(?m)^import {re.escape(n)}[^\n]*\n", "", s)
            if s2 == s:
                raise Echec(f"import absent : {n}")
            s = s2
        return s
    return pour, f


LECTEUR_APPLE = "Lecteur Apple"

RETOUCHES = {
    # ---------- Données ----------
    "data/Repository.kt": [
        # iOS n'a pas les fils d'exécution de Java
        bloc("/** Travail de fond, pendant qu'on utilise l'appli", "class Catalog(",
             "/** Travail de fond, pendant qu'on utilise l'appli : deux tâches à la fois au plus. */\n"
             "val Behind: CoroutineDispatcher by lazy { Dispatchers.Default.limitedParallelism(2) }\n\n", IOS),
        imports("java.util.concurrent.Executors", "android.os.Process", "kotlinx.coroutines.asCoroutineDispatcher", pour=IOS),
    ],
    "data/Recordings.kt": [
        imports("android.app.AlarmManager", "android.app.PendingIntent", "android.content.Intent", "android.os.Build",
                "android.os.Environment", "android.os.storage.StorageManager", "com.razhalpox.iptvtablette.AlarmReceiver"),
        # Pas d'alarmes du système : elles sonnent tant que l'appli est ouverte
        bloc("    private fun intent(action: String, id: String)", "/** Où ranger les enregistrements",
             "    private fun alarm(action: String, id: String, at: Long) = com.razhalpox.iptvtablette.Alarmes.programmer(app, action, id, at)\n\n"
             "    private fun cancelAlarm(action: String, id: String) = com.razhalpox.iptvtablette.Alarmes.annuler(action, id)\n}\n\n"),
        bloc("        fun all(context: Context): List<RecordingPlace> {", "        /** L'emplacement choisi",
             "        fun all(context: Context): List<RecordingPlace> =\n"
             "            com.razhalpox.iptvtablette.apple.Plateforme.dossiersEnregistrements().map { (dir, label) -> RecordingPlace(dir, label) }\n\n"),
        texte("L'appareil était éteint à cette heure-là.", "Lunar TV n'était pas ouverte à cette heure-là."),
        texte("Coupé avant la fin : l'appareil s'est éteint.", "Coupé avant la fin : Lunar TV a été fermée."),
    ],
    "data/LanTransfer.kt": [
        # Cartes réseau d'un Mac et d'un iPhone : ni VPN, ni réseau mobile, ni machines virtuelles ; la carte principale d'abord
        texte('listOf("tun", "ppp", "rmnet", "ccmni", "dummy")', 'listOf("tun", "utun", "ipsec", "ppp", "pdp_ip", "rmnet", "bridge", "vmnet", "vnic", "awdl", "llw", "dummy")'),
        texte('if (name.startsWith("eth")) 0', 'if (name.startsWith("eth") || name == "en0") 0'),
        # La première fois, Apple demande si Lunar TV peut accéder au réseau de la maison : l'envoi attend la réponse
        bloc("        val status = try {\n            client.newCall(request).execute()", "        if (status == 403)",
             "        var status = 0\n"
             "        var essais = 0\n"
             "        while (status == 0) {\n"
             "            status = try {\n"
             "                client.newCall(request).execute().use { it.code }\n"
             "            } catch (e: IOException) {\n"
             "                if ((e is java.net.UnknownHostException || e is java.net.NoRouteToHostException) && essais++ < 20) {\n"
             "                    kotlinx.coroutines.delay(1000)\n"
             "                    0\n"
             "                } else throw IOException(\"Appareil introuvable. Vérifie que les deux sont sur la même box, que l'autre affiche toujours le code, \" +\n"
             "                    \"et que Lunar TV a le droit d'accéder au réseau local (Réglages de l'appareil, Confidentialité).\")\n"
             "            }\n"
             "        }\n"),
    ],
    "data/Recorder.kt": [
        texte("la clé USB a peut-être été retirée", "le disque a peut-être été débranché", pour=MAC),
    ],

    # ---------- Lecteur ----------
    "player/Engine.kt": [
        bloc("// ======================================================================\n// ExoPlayer", None, ""),
        imports("android.net.Uri", "androidx.media3.", "org.videolan."),
        texte("/** Un moteur de lecture : ExoPlayer (rapide) ou VLC (lit presque tout, désentrelace le 1080i). */",
              "/** Un moteur de lecture. */"),
    ],
    "player/PlayerScreen.kt": [
        imports("androidx.media3.common.C", "androidx.core.view."),
        bloc("    val context = LocalContext.current\n    val isPhone = com.razhalpox.iptvtablette.ui.LocalIsPhone.current\n    DisposableEffect(Unit) {",
             "@Composable\nfun PlayerScreen(", "    com.razhalpox.iptvtablette.apple.EcranVideo()\n}\n\n"),
        # Clavier : espace, flèches, F… (les flèches d'un clavier ne servent pas ici à se déplacer comme avec une télécommande)
        texte("        val code = e.nativeKeyEvent.keyCode\n        val down = e.type == KeyEventType.KeyDown\n        if (code == swallowKey) {",
              "        if (toucheVolume(e)) { gaugeType = 1; gaugeValue = Volume.niveau; gaugeTick++; return true }\n"
              "        if (touchePleinEcran(e)) return true\n"
              "        // Dans le guide, les flèches déplacent la sélection\n"
              "        val code = if (guideMode) e.touche.keyCode else e.toucheLecteur\n        val down = e.type == KeyEventType.KeyDown\n        if (code == swallowKey) {"),
        # Mac : VLC seul, toujours avec ses réglages (désentrelacement, sous-titres)
        bloc("        mutableStateOf(\n            if (live != null) channel?.let { vm.manualEngineFor(it) }", "    var triedVlc by", "        mutableStateOf(true)\n    }\n", pour=MAC),
        # Mac : la souris réveille les commandes et règle le volume avec sa molette ; double-clic pour le plein écran
        texte("            .onPreviewKeyEvent { onRemoteKey(it) }\n",
              "            .sourisVideo(controlsVisible, { if (!guideMode) poke() }) { v -> Volume.regler(Volume.niveau + v); gaugeType = 1; gaugeValue = Volume.niveau; gaugeTick++ }\n"
              "            .onPreviewKeyEvent { onRemoteKey(it) }\n", pour=MAC),
        texte("                        onDoubleTap = { off ->\n                            if (live == null) {\n"
              "                                val step = vm.seekStepSeconds * 1000L\n"
              "                                if (off.x < size.width / 2) seekBy(-step) else seekBy(step)\n                            }\n                        },\n",
              "                        onDoubleTap = { com.razhalpox.iptvtablette.apple.Plateforme.pleinEcran() },\n", pour=MAC),
        bloc("                .pointerInput(Unit) {\n                    var total = 0f\n", "        )\n\n        if (gaugeType != 0) {\n", "", pour=MAC),
        # iPhone et iPad : ce que le lecteur d'Apple ne sait pas lire (mkv, avi, replays…) part directement dans VLC
        texte('            else vm.vodEngine == "vlc"\n', '            else vm.vodEngine == "vlc" || vod?.let { !ExoEngine.saitLire(it.url) } == true\n', pour=IOS),
        # Fournisseur dont les chaînes ne passent jamais avec le lecteur d'Apple : VLC directement
        texte("(autoEngine && channel != null && vm.channelNeedsVlc(channel))",
              "(autoEngine && channel != null && (vm.channelNeedsVlc(channel) || !ChainesApple.possible(vm.liveUrl(channel, false))))", pour=IOS),
        texte("            if (autoEngine) vm.rememberVlcChannel(channel, useVlc)\n",
              "            if (autoEngine) vm.rememberVlcChannel(channel, useVlc)\n"
              "            if (autoEngine && (!useVlc || triedVlc)) ChainesApple.noter(vm.liveUrl(channel, false), !useVlc)\n", pour=IOS),
        # … et s'il échoue quand même, VLC prend le relais aussitôt
        texte("        if (channel == null || !autoEngine || useVlc || triedVlc || vm.vlcBlockedFor(channel)) return false\n",
              "        if (channel == null) {\n"
              "            if (useVlc) return false\n"
              "            resumeAt = maxOf(resumeAt, lastPos)\n"
              "            useVlc = true\n"
              "            infoToast = why\n"
              "            return true\n"
              "        }\n"
              "        if (!autoEngine || useVlc || triedVlc || vm.vlcBlockedFor(channel)) return false\n", pour=IOS),
        texte("            } else if (live != null && retries < 3) {\n",
              '            } else if (!useVlc && !readySeen && tryVlc("Le lecteur Apple n\'y arrive pas : essai avec VLC…")) {\n'
              "                errorText = null\n"
              "            } else if (live != null && retries < 3) {\n", pour=IOS),
        # Les deux formats d'une chaîne (TS, HLS) ne concernent que VLC : le lecteur d'Apple ne connaît que le second
        texte("                if (!switched && channel.url.isEmpty()) {\n", "                if (useVlc && !switched && channel.url.isEmpty()) {\n", pour=IOS),
        # Petite fenêtre : elle est à part, la lecture ne s'arrête pas quand on quitte l'appli
        texte("            engine.stopStream()\n            stoppedInBackground = true\n        } else {\n",
              "            if (!vm.inPip) engine.stopStream()\n            stoppedInBackground = true\n        } else if (!vm.inPip) {\n", pour=IOS),
        texte("            stoppedInBackground = false\n            engine.restart()\n", "            stoppedInBackground = false\n            if (!engine.isPlaying) engine.restart()\n", pour=IOS),
        # Le lecteur d'Apple ne sait pas décaler le son
        texte('                item(Icons.Filled.GraphicEq, "Décalage du son", delayLabel(vm.audioDelayMs).takeIf { vm.audioDelayMs != 0 }) { showDelay = true },\n',
              '                if (useVlc) item(Icons.Filled.GraphicEq, "Décalage du son", delayLabel(vm.audioDelayMs).takeIf { vm.audioDelayMs != 0 }) { showDelay = true } else null,\n', pour=IOS),
        texte("if (remember { pipSupported(context) }) item(", "if (!useVlc && pipSupported(context)) item(", pour=IOS),
        texte("                    Modifier\n                        .padding(start = GUIDE_VIDEO_PAD, top = GUIDE_VIDEO_PAD)\n",
              "                    Modifier\n                        .sansEncoche()\n                        .padding(start = GUIDE_VIDEO_PAD, top = GUIDE_VIDEO_PAD)\n"),
        # La fréquence de l'écran ne se règle que sur les boîtiers TV
        # … à la place : les essais automatiques font apparaître les commandes pour les photographier
        bloc("    // AFR (boîtiers TV) : une fois l'image lancée", "    // Minutages des génériques : demandés une fois",
             "    LaunchedEffect(Essai.commandes) { if (Essai.commandes > 0) poke() }\n\n"),
        texte("Android refuse la petite fenêtre : vérifie que « Image dans l'image » est autorisé pour Lunar TV",
              "La petite fenêtre ne marche pas avec cette vidéo."),
        texte("Cet appareil ne lit pas l'image avec ExoPlayer : essai avec VLC…", "Le lecteur Apple ne lit pas cette image : essai avec VLC…"),
        texte("Cet appareil ne lit pas l'image avec ExoPlayer. Essaie VLC : bouton « EXO » en bas.",
              "Le lecteur Apple ne lit pas cette image. Essaie VLC : bouton « APPLE » en bas."),
        texte("Pas d'image avec ExoPlayer : essai avec VLC…", "Pas d'image avec le lecteur Apple : essai avec VLC…"),
        texte('if (useVlc) "Essayer avec ExoPlayer" else "Essayer avec VLC"', 'if (useVlc) "Essayer avec le lecteur Apple" else "Essayer avec VLC"'),
        texte('if (useVlc) "VLC" else "EXO"', 'if (useVlc) "VLC" else "APPLE"'),
        # Mac : un seul moteur, VLC. Le bouton qui en change et « Essayer avec… » n'ont rien à proposer
        texte("                        // Bascule ExoPlayer <-> VLC\n                        Text(", "                        // Bascule lecteur Apple <-> VLC\n                        if (com.razhalpox.iptvtablette.apple.DEUX_MOTEURS) Text("),
        texte("                        com.razhalpox.iptvtablette.ui.GhostButton(\n                            if (useVlc)",
              "                        if (com.razhalpox.iptvtablette.apple.DEUX_MOTEURS) com.razhalpox.iptvtablette.ui.GhostButton(\n                            if (useVlc)"),
        texte('vm.swipeMode == 0 -> "Glisser à droite : volume · à gauche : luminosité"',
              'live != null -> "Espace : pause · ▲ ▼ : changer de chaîne · F : plein écran"', pour=MAC),
        texte('live != null -> "Glisse vers le haut ou le bas pour changer de chaîne"\n                                    else -> ""',
              'else -> "Espace : pause · ◀ ▶ : ${seekStepLabel(vm.seekStepSeconds)} · F : plein écran"', pour=MAC),
        # iPhone et iPad : pas d'enregistrement
        texte('                if (channel != null) {\n                    if (recordingId != null) item(',
              '                if (channel != null && com.razhalpox.iptvtablette.apple.ENREGISTREMENTS) {\n                    if (recordingId != null) item('),
        texte("else if (live != null) showRecord = true", "else if (live != null && com.razhalpox.iptvtablette.apple.ENREGISTREMENTS) showRecord = true"),
    ],
    "player/MultiScreen.kt": [
        # Une chaîne que le lecteur d'Apple ne lit pas passe à VLC au deuxième essai
        texte("    val vlc = remember(ch.key) { vm.manualEngineFor(ch) ?: (vm.liveEngine == \"vlc\" || (vm.liveEngine == \"auto\" && vm.channelNeedsVlc(ch))) }\n",
              "    val vlc = remember(ch.key, attempt > 0) {\n"
              "        vm.manualEngineFor(ch) ?: (vm.liveEngine == \"vlc\" ||\n"
              "            (vm.liveEngine == \"auto\" && (attempt > 0 || vm.channelNeedsVlc(ch) || !ChainesApple.possible(vm.liveUrl(ch, false)))))\n"
              "    }\n", pour=IOS),
        texte("vm.prefersAltFormat(ch) != (attempt % 2 == 1)", "vm.prefersAltFormat(ch) != (attempt > 0 && attempt % 2 == 0)", pour=IOS),
    ],
    "player/GuideOverlay.kt": [
        # iPad tenu debout, petite fenêtre : la vidéo réduite laisse la place à la fiche du programme
        texte("if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 12.dp", "if (ecranEtroit()) 12.dp"),
        texte("if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 288.dp", "if (ecranEtroit()) 288.dp"),
        texte("if (com.razhalpox.iptvtablette.ui.LocalIsPhone.current) 162.dp", "if (ecranEtroit()) 162.dp"),
        # iPhone couché : rien sous l'encoche
        texte("            .then(if (seeThrough) Modifier.background(Bg.copy(alpha = op)) else Modifier)\n    ) {\n",
              "            .then(if (seeThrough) Modifier.background(Bg.copy(alpha = op)) else Modifier)\n            .sansEncoche()\n    ) {\n"),
    ],
    "player/PlayerMenus.kt": [
        bloc("fun openInOtherPlayer(", "/** L'appareil sait-il afficher une vidéo dans une petite fenêtre ? */",
             "fun openInOtherPlayer(context: android.content.Context, url: String, title: String): String? =\n"
             "    com.razhalpox.iptvtablette.apple.Plateforme.ouvrirAilleurs(url, title)\n\n"),
        bloc("fun pipSupported(context: android.content.Context): Boolean =", None,
             "fun pipSupported(context: android.content.Context): Boolean = com.razhalpox.iptvtablette.apple.Plateforme.petiteFenetre\n"),
        texte("    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {\n",
              "    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {\n"
              "        androidx.activity.compose.BackHandler(onBack = onDismiss)\n", pour=IOS),
        texte("                Modifier.padding(if (short) 10.dp else 24.dp).widthIn(max = 800.dp),\n",
              "                Modifier.dansLEcran().padding(if (short) 10.dp else 24.dp).widthIn(max = 800.dp),\n", pour=IOS),
    ],

    # ---------- Écrans ----------
    # iPhone et iPad : glisser depuis le bord gauche ferme aussi les fenêtres, comme « Retour » sur Android
    "ui/Common.kt": [
        texte("onDismissRequest = onDismissRequest, confirmButton = scaled(confirmButton),",
              "onDismissRequest = onDismissRequest,\n"
              "        confirmButton = scaled { androidx.activity.compose.BackHandler(properties.dismissOnBackPress, onDismissRequest); confirmButton() },", pour=IOS),
        texte("        modifier = Modifier.ignoreHeldOk().then(if (wide)", "        modifier = Modifier.dansLEcran(properties.usePlatformDefaultWidth && !wide).ignoreHeldOk().then(if (wide)", pour=IOS),
    ],
    "ui/CategoryEditor.kt": [
        texte("        properties = DialogProperties(usePlatformDefaultWidth = false),\n    ) {\n",
              "        properties = DialogProperties(usePlatformDefaultWidth = false),\n    ) {\n"
              "        androidx.activity.compose.BackHandler { save(); onClose() }\n", pour=IOS),
        texte("Surface(color = Bg, contentColor = Color.White, modifier = Modifier.fillMaxSize())", "Surface(color = Bg, contentColor = Color.White, modifier = Modifier.dansLEcran().fillMaxSize())", pour=IOS),
    ],
    "ui/Phone.kt": [
        texte("        Dialog(onDismissRequest = { open = false }) {\n",
              "        Dialog(onDismissRequest = { open = false }) {\n            androidx.activity.compose.BackHandler { open = false }\n", pour=IOS),
        texte("                Modifier\n                    .fillMaxWidth()\n                    .heightIn(max = 560.dp)\n",
              "                Modifier\n                    .dansLEcran(normale = true)\n                    .fillMaxWidth()\n                    .heightIn(max = 560.dp)\n", pour=IOS),
    ],
    "ui/Tv.kt": [
        # Clavier à l'écran : iOS place lui-même le champ au-dessus
        texte("androidx.compose.ui.platform.LocalView.current.parent is androidx.compose.ui.window.DialogWindowProvider", "true"),
    ],
    "ui/App.kt": [
        # Échap sur l'accueil ne quitte pas l'appli : il y a Cmd+Q sur Mac, et iOS s'en charge
        texte("    BackHandler(enabled = vm.confirmExit && ", "    BackHandler(enabled = false && "),
    ],
    "ui/AppViewModel.kt": [
        bloc("    private val installedVersion: Long = try {", "    /**\n     * Surveille les nouvelles versions",
             "    private val installedVersion: Long = com.razhalpox.iptvtablette.BuildConfig.VERSION_CODE.toLong()\n\n"),
        texte("        if (code == android.view.KeyEvent.KEYCODE_LAST_CHANNEL) return RemoteAction.LAST_CHANNEL",
              "        if (code == android.view.KeyEvent.KEYCODE_LAST_CHANNEL) return RemoteAction.LAST_CHANNEL\n        ACTIONS_CLAVIER[code]?.let { return it }"),
        texte("Cette chaîne restera désormais sur ExoPlayer (tu peux encore essayer VLC avec le bouton EXO/VLC).",
              "Cette chaîne restera désormais sur le lecteur Apple (tu peux encore essayer VLC avec le bouton APPLE/VLC)."),
    ],
    "ui/HomeScreen.kt": [
        imports("androidx.compose.ui.graphics.nativeCanvas"),
        texte("            coil.Coil.imageLoader(ctx).enqueue(coil.request.ImageRequest.Builder(ctx).data(it).build())\n",
              "            com.razhalpox.iptvtablette.data.Images.precharger(it)\n"),
        texte('                        onSuccess = { com.razhalpox.iptvtablette.data.Chrono.mark("image du bandeau (${it.result.dataSource})") },\n', ""),
        # Dessin propre aux boîtiers TV
        bloc("private fun RankNumberTv(rank: Int, modifier: Modifier = Modifier) {", "/** Retire les préfixes de fournisseur",
             "private fun RankNumberTv(rank: Int, modifier: Modifier = Modifier) = Unit\n\n"),
    ],
    "ui/VodScreens.kt": [
        bloc("private fun openTrailer(ctx: android.content.Context, key: String) {", "/** Casting avec photos. */",
             'private fun openTrailer(ctx: android.content.Context, key: String) =\n'
             '    com.razhalpox.iptvtablette.apple.Plateforme.ouvrirLien("https://www.youtube.com/watch?v=$key")\n\n'),
    ],
    "ui/SearchScreen.kt": [
        imports("androidx.activity."),
        bloc("private fun VoiceButton(", "/** La recherche s'arrête à 100 résultats",
             "private fun VoiceButton(vm: AppViewModel, prompt: String, onHeard: (String) -> Unit) = com.razhalpox.iptvtablette.apple.MicroVoix(prompt, onHeard)\n\n"),
    ],
    "ui/ProgrammeMenu.kt": [
        imports("android.Manifest", "android.content.pm.PackageManager", "android.os.Build", "androidx.activity.", "androidx.core.content.ContextCompat"),
        bloc("fun rememberNotificationAsk(): () -> Unit {", "/** Ce qu'on peut faire d'un programme du guide",
             "fun rememberNotificationAsk(): () -> Unit = { com.razhalpox.iptvtablette.apple.Plateforme.demanderNotifications() }\n\n"),
        texte("                if (!past) {\n                    if (recording != null) {",
              "                if (!past && com.razhalpox.iptvtablette.apple.ENREGISTREMENTS) {\n                    if (recording != null) {"),
    ],
    "ui/LiveGroups.kt": [
        texte('                else ActionRow(Icons.Filled.FiberManualRecord, "Enregistrer…", LiveRed) { go(ChannelPage.RECORD) }',
              '                else if (com.razhalpox.iptvtablette.apple.ENREGISTREMENTS) ActionRow(Icons.Filled.FiberManualRecord, "Enregistrer…", LiveRed) { go(ChannelPage.RECORD) }'),
    ],
    "ui/BackupUi.kt": [
        imports("android.content.Intent"),
        bloc("                        // Nouvelle activité : tout est relu depuis les réglages restaurés", "                    }\n                },\n            ) { Text(\"Restaurer\") }",
             "                        // Tout est relu depuis les réglages restaurés\n"
             "                        com.razhalpox.iptvtablette.apple.Plateforme.relancer()\n"),
        texte("Tablette, téléphone et boîtier TV reliés à la même box", "Tablette, téléphone, ordinateur et boîtier TV reliés à la même box"),
    ],
    "ui/UpdateUi.kt": [
        imports("android.content.Intent", "android.net.Uri", "android.provider.Settings", "androidx.core.content.FileProvider"),
        bloc("/** Lance l'installation Android de l'APK téléchargé", "private fun sizeMo(",
             "/** Ouvre la mise à jour téléchargée. */\n"
             "fun installApk(context: Context, file: File): Boolean = com.razhalpox.iptvtablette.apple.Plateforme.installer(file)\n\n"),
        texte("À la première installation, Android te demandera d'autoriser Lunar TV à installer des applis : accepte, puis appuie à nouveau sur Installer.",
              "Une fois le fichier ouvert, glisse Lunar TV dans Applications pour remplacer l'ancienne version, puis relance-la. Tes réglages sont gardés.", pour=MAC),
        texte("À la première installation, Android te demandera d'autoriser Lunar TV à installer des applis : accepte, puis appuie à nouveau sur Installer.",
              "Une nouvelle version s'installe comme la première fois, par-dessus l'ancienne. Tes réglages sont gardés.", pour=IOS),
    ],
    "ui/SetupScreen.kt": [
        texte("Lunar TV est déjà réglée sur ta tablette ou ton téléphone ?", "Lunar TV est déjà réglée sur un autre appareil ?"),
    ],
    "ui/SettingsScreen.kt": [
        texte("""    SetSwitch("Ouvrir Lunar TV quand l'appareil s'allume", null, vm.startOnBoot) { vm.setStartOnBootPref(it); if (it && !allowed) askRight = true }\n""", ""),
        texte("""    SetSwitch("Deux appuis sur Retour pour quitter", "Évite de fermer l'appli par erreur depuis l'accueil", vm.confirmExit) { vm.setConfirmExitPref(it) }\n""", ""),
        texte('SetInfo("Android", Build.VERSION.RELEASE)', 'SetInfo("Système", Build.VERSION.RELEASE)'),
        texte("Lecteur IPTV personnel pour tablette, téléphone et TV", "Lecteur IPTV personnel pour Mac, iPhone et iPad"),
        texte("Branche une clé USB ou un disque sur l'appareil pour pouvoir le choisir ici.", "Branche un disque ou une clé USB pour pouvoir le choisir ici."),
        texte("L'appareil doit être allumé ou en veille, pas éteint.", "Lunar TV doit rester ouverte, et l'ordinateur allumé."),
        texte("Ils sont effacés si tu désinstalles l'appli.", "Tu peux les ouvrir avec n'importe quel lecteur vidéo."),
        # iPhone et iPad : lecteur Apple et VLC
        texte('"ExoPlayer (Media3) et VLC (libVLC)"', '"Lecteur Apple (AVPlayer) et VLC (VLCKit)"', pour=IOS),
        texte('listOf("Automatique", "ExoPlayer", "VLC")', f'listOf("Automatique", "{LECTEUR_APPLE}", "VLC")', pour=IOS),
        texte('        "Films et séries", null,\n        listOf("ExoPlayer", "VLC"), if (vm.vodEngine',
              '        "Films et séries", "En automatique, le lecteur Apple s\'occupe des fichiers mp4, et VLC de tout le reste (mkv, avi…).",\n'
              '        listOf("Automatique", "VLC"), if (vm.vodEngine', pour=IOS),
        texte('"Format des chaînes (Xtream)", "Si une chaîne ne démarre pas, l\'appli essaie aussi l\'autre format."',
              '"Format des chaînes avec VLC (Xtream)", "Si une chaîne ne démarre pas, l\'appli essaie aussi l\'autre format. Le lecteur Apple, lui, ne lit que le HLS."', pour=IOS),
        texte("Touche Accueil pendant la lecture : la vidéo reste affichée par-dessus les autres applis.",
              "En quittant l'appli pendant la lecture, la vidéo reste affichée par-dessus les autres applis (lecteur Apple seulement).", pour=IOS),
        texte("ExoPlayer démarre plus vite. VLC lit presque tout et corrige les images entrelacées (1080i) des chaînes FHD.",
              "Le lecteur Apple use moins la batterie et permet la petite fenêtre et AirPlay. VLC lit presque tout et corrige les images entrelacées (1080i) des chaînes FHD.", pour=IOS),
        bloc('    SetSwitch(\n        "Son décodé par l\'appli avec ExoPlayer"', '    SetChoice(\n        "Ouvrir dans une autre appli"', "\n"),
        texte('"VLC, MX Player… Lunar TV', '"VLC, Infuse… Lunar TV', pour=IOS),
        texte("items(Section.entries) { s ->", "items(RUBRIQUES) { s ->", fois=2),
        # Essais automatiques : photo de chaque rubrique
        texte("    var section by rememberSaveable { mutableStateOf(Section.GENERAL) }\n",
              "    var section by rememberSaveable { mutableStateOf(Section.GENERAL) }\n"
              "    LaunchedEffect(Essai.rubrique) { RUBRIQUES.getOrNull(Essai.rubrique)?.let { section = it } }\n"),
        texte("private val HOURS = listOf(0, 6, 12, 24, 48)",
              "/** Rubriques utiles sur cet appareil. */\n"
              "private val RUBRIQUES = Section.entries.filter { it != Section.RECORDINGS || com.razhalpox.iptvtablette.apple.ENREGISTREMENTS }\n\n"
              "private val HOURS = listOf(0, 6, 12, 24, 48)"),
        texte("tabs.animateScrollToItem((section.ordinal - 1).coerceAtLeast(0))", "tabs.animateScrollToItem((RUBRIQUES.indexOf(section) - 1).coerceAtLeast(0))"),
        # Mac : VLC seul, et le clavier à la place des gestes
        texte('"ExoPlayer (Media3) et VLC (libVLC)"', '"VLC (libVLC)"', pour=MAC),
        bloc('    Group("Moteur de lecture")\n', '    SetChoice(\n        "Désentrelacement (VLC)"', '    Group("Image et son")\n', pour=MAC),
        texte('"Désentrelacement (VLC)"', '"Désentrelacement"', pour=MAC),
        texte('"Décodage matériel avec VLC"', '"Décodage par la puce vidéo"', pour=MAC),
        texte("À désactiver seulement si l'image reste noire ou saccade avec VLC (utilise plus la batterie).",
              "À désactiver seulement si l'image reste noire ou saccade (utilise plus le processeur).", pour=MAC),
        texte('"VLC, MX Player… Lunar TV', '"VLC, IINA… Lunar TV', pour=MAC),
        bloc("/** Tablette et téléphone : gestes sur l'image. */", "@Composable\nprivate fun ParentalSection(",
             '''/** Ordinateur : clavier, souris et pavé tactile. */
@Composable
private fun TouchSettings(vm: AppViewModel) {
    SeekStepChoice(vm, "Saut avant / arrière (◀ ▶)", "Pour les films, séries et replays. Se change aussi dans les commandes du lecteur.")
    Group("Raccourcis du clavier")
    Hint(
        "Partout :\\n" +
            "• Échap : retour · F : plein écran\\n\\n" +
            "Pendant la lecture :\\n" +
            "• Espace : pause · M : couper le son · + / − : volume\\n" +
            "• ▲ ▼ : changer de chaîne · ◀ ▶ : reculer ou avancer\\n" +
            "• G : guide TV · L : liste des chaînes ou des épisodes · I : programme en cours\\n" +
            "• S : audio et sous-titres · A : format de l'image\\n" +
            "• Chiffres : aller à un numéro de chaîne"
    )
    Group("Souris et pavé tactile")
    Hint(
        "• Sur l'image : bouger la souris montre les commandes, un clic les cache, un double-clic passe en plein écran\\n" +
            "• Molette ou deux doigts sur l'image : volume\\n" +
            "• Clic droit ou clic maintenu sur une chaîne, une catégorie, une affiche ou un épisode : son menu"
    )
}

''', pour=MAC),
        texte("• Appui long sur une chaîne : favoris, groupes, enregistrer, renommer, masquer…", "• Appui long sur une chaîne : favoris, groupes, renommer, masquer…", pour=IOS),
        texte("• Dans le guide, appui long sur un programme : rappel, enregistrement", "• Dans le guide, appui long sur un programme : rappel", pour=IOS),
    ],
}

# Fonctions de Java et de Kotlin/JVM qui n'existent pas sur iOS : même nom, même usage, écrites dans src/iosMain
IMPORTS_IOS = "import java.lang.*\nimport kotlin.concurrent.Volatile\nimport kotlinx.coroutines.IO\nimport com.razhalpox.iptvtablette.apple.jvm.*\n"


def preparer(plateforme, chemin, s):
    for pour, f in RETOUCHES.get(chemin, []):
        if plateforme in pour:
            s = f(s)
    s = s.replace(" (OK maintenu à la télécommande)", "")
    if plateforme == "mac":
        # À la souris, l'appui long est un clic droit
        for a, b in [("Appui long", "Clic droit"), ("appui long", "clic droit"), ("Appuie sur l'étoile", "Clique sur l'étoile"), ("Appuie sur « Favori »", "Clique sur « Favori »")]:
            s = s.replace(a, b)
    s = re.sub(r"\.nativeKeyEvent\b", ".touche", s)
    extra = "import com.razhalpox.iptvtablette.apple.*\n"
    if plateforme == "ios":
        extra += IMPORTS_IOS
        s = s.replace(".javaClass.simpleName", ".nomClasse")
        s = s.replace("e.javaClass == IOException::class.java", "e::class == IOException::class")
        s = re.sub(r"(?m)^(\s*)@Synchronized\n", r"\1// (une seule tâche à la fois : tout se passe sur le fil principal)\n", s)
    ligne = re.search(r"(?m)^package .*\n", s)
    if not ligne:
        raise Echec("ligne « package » introuvable")
    return s[:ligne.end()] + "\n" + extra + s[ligne.end():]


def main():
    plateforme, sortie = sys.argv[1], Path(sys.argv[2])
    exclus = EXCLUS | (EXCLUS_IOS if plateforme == "ios" else set())
    base = ANDROID / PAQUET
    vus, erreurs, garde = set(), [], set()
    for f in sorted(base.rglob("*.kt")):
        chemin = f.relative_to(base).as_posix()
        vus.add(chemin)
        if chemin in exclus:
            continue
        try:
            s = preparer(plateforme, chemin, f.read_text(encoding="utf-8"))
        except Echec as e:
            erreurs.append(f"{chemin} : {e}")
            continue
        cible = sortie / PAQUET / chemin
        garde.add(cible)
        cible.parent.mkdir(parents=True, exist_ok=True)
        if not cible.exists() or cible.read_text(encoding="utf-8") != s:  # intact : pas de recompilation pour rien
            cible.write_text(s, encoding="utf-8")
    for absent in (set(RETOUCHES) | EXCLUS | EXCLUS_IOS) - vus:
        erreurs.append(f"{absent} : ce fichier n'existe plus dans l'appli Android")
    if erreurs:
        print("Le code Android a changé là où il est adapté pour Apple. À revoir dans apple/outils/sources.py :", file=sys.stderr)
        for e in erreurs:
            print("  -", e, file=sys.stderr)
        sys.exit(1)
    if sortie.exists():
        for vieux in sortie.rglob("*.kt"):
            if vieux not in garde:
                vieux.unlink()
    print(f"{len(garde)} fichiers de l'appli Android préparés pour {plateforme}")


if __name__ == "__main__":
    main()
