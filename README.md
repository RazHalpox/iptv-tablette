# Lunar TV — lecteur IPTV pour tablette, TV et téléphone

Lecteur IPTV personnel dans l'esprit de TiviMate (anciennement « Nexora »).
L'interface s'adapte toute seule à l'appareil :

- **Tablette** (pensée pour la Honor MagicPad 4) : tactile, en paysage.
- **Boîtier TV** (Formuler Z12 Ultra, Xiaomi TV Box, Fire TV Stick…) : tout se pilote à la télécommande, avec un contour lumineux sur l'élément sélectionné.
- **Téléphone Android** : barre d'onglets en bas et écrans adaptés aux petits formats.

## Fonctions

### Playlists
- Connexion **Xtream Codes** ou **lien M3U**. Un lien `get.php?username=…` est converti automatiquement en Xtream.
- Plusieurs playlists, qu'on change d'un appui dans le menu (tablette et TV) et qu'on range dans l'ordre voulu. User-Agent personnalisable.
- **Ouverture immédiate** : la playlist enregistrée s'affiche tout de suite, et sa mise à jour se télécharge ensuite, sans rien bloquer. Une réponse vide du fournisseur ne l'efface pas.
- **Assistant de tri** des catégories et éditeur de catégories : ordre, masquage et filtre de mots (« Adulte », « XXX »…).
- **Contrôle parental** par code PIN, sur une catégorie entière ou une seule chaîne.

### Accueil
- Carrousel des nouveautés, **Top 10** du moment, tendances TMDB présentes dans la playlist.
- **Continuer à regarder** et lignes « **Parce que tu as regardé…** ».
- Il s'affiche dès l'ouverture tel qu'on l'a laissé, même si le fournisseur est lent ou en panne, puis se met à jour.

### TV en direct et guide
- Chaînes par catégorie avec le programme en cours et le suivant, affichées en **liste ou en vignettes**.
- **Appui long sur une chaîne** : favori, groupe personnalisé, enregistrer, renommer, masquer, verrouiller, décaler son guide ou prendre celui d'une autre chaîne.
- **Appui long sur une catégorie** : renommer, trier (ordre du fournisseur, A à Z, les plus regardées), ranger ses chaînes à la main, masquer, verrouiller.
- **Noms nettoyés** au choix (« FR - TF1 FHD » devient « TF1 FHD »).
- **Guide TV** en grille (XMLTV, fichiers `.gz` acceptés) avec la barre « maintenant » et une opacité réglable sur TV. Un **deuxième guide** peut compléter le premier, et une chaîne sans programmes récupère ceux du guide qui portent le même nom.
- **Rappels** : un programme à venir choisi dans le guide prévient à l'heure dite, dans l'appli ou par une notification.
- **Replay** (catch-up) si le fournisseur le propose : barre à la durée de l'émission, on avance et on recule librement, et la lecture reprend au même endroit après une coupure. « Revoir depuis le début » continue jusqu'au direct.
- Rubrique **Sport** : matchs et courses du guide classés par discipline (foot, F1, endurance, moto, rugby, tennis, basket…), en direct ou à venir.

### Enregistrements
- Tout de suite, jusqu'à la fin du programme, depuis le guide, ou à l'heure de ton choix ; une fois, tous les jours ou toutes les semaines.
- L'enregistrement continue quand on change de chaîne ou qu'on quitte l'appli, et reprend tout seul après une coupure.
- Rangés dans la mémoire de l'appareil ou sur une clé USB, avec une marge réglable avant et après le programme. Compter environ 3 Go par heure en HD.
- Ils se retrouvent dans **TV en direct → Enregistrements**. L'appareil doit rester allumé (ou en veille), et un enregistrement compte comme une lecture pour l'abonnement.

### Multi-écrans
- Jusqu'à **4 chaînes** en même temps. Le son est celui de l'écran entouré ; on peut agrandir un écran, changer sa chaîne ou le passer en plein écran.
- Chaque chaîne compte comme une lecture : l'abonnement doit en autoriser autant à la fois.

### Films et séries
- Fiches détaillées enrichies par **TMDB** : résumé, casting, bande-annonce.
- Choix entre les **différentes versions** d'un même film (4K, 1080p, MULTI…).
- Saisons et épisodes, avec la barre des saisons qui reste en haut.
- **Loupe** à côté du titre pour chercher dans tous les films (ou toutes les séries), et loupe en haut à droite pour chercher seulement dans la catégorie ouverte.
- **Recherche par acteur** : tape son nom dans une recherche, ou appuie sur sa photo dans une fiche, pour voir ses films et séries présents dans la playlist.
- Bouton **« Vu »** sur les fiches et une coche à droite de chaque épisode ; un film ou un épisode regardé jusqu'au bout est coché tout seul. « Reprendre » saute les épisodes vus. En cas d'erreur, un deuxième appui remet tout comme avant.
- Catégorie **Favoris** en deuxième place, avec une étoile et le nombre de titres.
- Catégorie **Historique** juste en dessous : ce qui a été regardé, le dernier en premier, avec le jour et, pour une série, le dernier épisode lancé. Appui long sur une affiche pour l'en retirer, bouton « Effacer » pour tout vider.
- **Appui long** sur une affiche : favori ou vu. Sur un épisode : le marquer comme vu, avec tous ceux d'avant ou toute la saison.
- Boutons **« Films similaires » / « Séries similaires »** (recommandations TMDB présentes dans la playlist).
- **Passer le générique** de début, le résumé et le générique de fin (minutages de TheIntroDB et d'IntroDB). S'il y a une scène après le générique de fin, on y va directement ; sinon l'épisode suivant démarre.
- **Reprise de lecture** là où tu t'étais arrêté.

### Partout
- **Favoris** (chaînes, films, séries) et **recherche** dans tout le catalogue (chaînes, films, séries, acteurs, réalisateurs), sans tenir compte des accents.
- Recherche à la voix, et rappel des dernières recherches.
- **11 thèmes de couleur**, dont « Cosmos » aux couleurs du logo, et « Noir violet » et « Noir bleu » à fond entièrement noir ; taille du texte réglable.
- **Sauvegarde** de tous les réglages dans un fichier, ou envoi direct d'un appareil à l'autre sur le même Wi-Fi avec un code à 7 chiffres.
- Ouverture automatique à l'allumage de l'appareil ou à la sortie de veille du boîtier, dernière chaîne au démarrage, deux appuis sur Retour pour quitter.

### Lecteur
- Deux moteurs au choix, **ExoPlayer** et **VLC**. Le choix est mémorisé pour chaque chaîne, avec bascule automatique en cas de souci.
- Qualité maximale forcée avec ExoPlayer. Le son AC3 / E-AC3 / DTS est lu même si l'appareil ne le gère pas (décodeur FFmpeg).
- **AFR** (fréquence d'image automatique) sur les boîtiers TV, avec ExoPlayer : l'écran passe en 24, 25, 50 ou 60 Hz selon la vidéo.
- Zapping par glisser haut/bas ou à la télécommande, avec le guide accessible depuis la lecture.
- Avance et retour de 5 s à 10 min, au choix parmi 18 sauts (pastille « 10 s » de la barre). L'image se fige au premier appui, les suivants s'additionnent (total affiché : « [+00:30] ») et la vidéo n'est déplacée qu'une fois, 2 secondes après le dernier (0,7 seconde au doigt) ; OK y va tout de suite, Retour annule. Un saut plus long que ce qui reste s'arrête 15 secondes avant la fin.
- Barre de lecture à la télécommande : un gros point rond apparaît, un appui avance d'une minute, et la touche maintenue la fait défiler en quelques secondes.
- Choix de la piste audio et des sous-titres, format d'image (adapter, étirer, zoom, 16:9, 4:3).
- Bouton **« Plus de fonctions »** (⋮) : revoir depuis le début, enregistrer, multi-écrans, chaîne précédente, mettre en pause le direct, minuterie de veille, décalage du son, image dans l'image, ouvrir dans un autre lecteur.
- Son **5.1 / 7.1** préféré au choix, Dolby et DTS envoyés à l'ampli ou décodés par l'appareil, décodage par l'appli si l'appareil bute sur une vidéo.
- Touches de la télécommande à apprendre pour les fonctions les plus utiles, horloge permanente, durée d'affichage des commandes.

## Installer

### Première installation
- **Tablette ou téléphone** : télécharge l'APK depuis l'onglet **Releases** du dépôt et ouvre-le.
- **Boîtier TV** (avec l'appli *Downloader*) : saisis ce lien, qui donne toujours la dernière version :

  https://github.com/RazHalpox/iptv-tablette/releases/latest/download/Nexora.apk

  Le fichier garde le nom `Nexora.apk` pour que ce lien ne change jamais.

### Mises à jour
L'appli vérifie les mises à jour à chaque lancement et propose de les installer, même sur l'écran d'ajout de playlist. Tu peux aussi vérifier à la main dans **Réglages → À propos → Vérifier maintenant**.
Une mise à jour s'installe par-dessus l'ancienne version sans perdre les réglages. Si l'appareil n'a plus assez de place ou si la connexion coupe, l'appli le dit et propose de réessayer.

### « Un problème est survenu lors de l'analyse du package »
Le fichier est arrivé incomplet, ou l'appareil est plein :
1. dans Downloader, onglet **Files**, supprime `Nexora.apk` ;
2. garde au moins 500 Mo libres sur l'appareil ;
3. relance le téléchargement, et attends la fin avant d'installer.

Si le message revient, vérifie la version d'Android (réglages de l'appareil → Système → À propos) : il faut Android 8.0 ou plus récent.

## Comment l'appli est fabriquée

- Chaque envoi sur la branche `main` compile automatiquement l'appli (onglet **Actions**, workflow « Compiler l'APK »).
  - La compilation est publiée dans **Releases** sous le nom `Lunar TV 1.0 (build N)`, avec deux fichiers : `LunarTV-1.0-buildN.apk` et `Nexora.apk`.
  - Le numéro de version vient de `version.txt`, et le numéro de build est celui de la compilation.
- Mettre `[skip ci]` dans le message d'un commit évite la compilation.
- Mettre `[nettoyage]` dans le message d'un commit supprime les anciennes versions publiées.
- Workflow « Vérification du code » (`verif.yml`), à lancer à la main : contrôle Android Lint.
- Workflow « Captures d'écran » (`captures.yml`), à lancer à la main : fait tourner l'appli sur des appareils simulés (tablette, télé avec télécommande, téléphone) avec un faux fournisseur, et photographie les écrans. Les images sont dans le journal du workflow.
  - `appareils` accepte aussi des boîtiers plus anciens : `tele11` (Android 11), `tele9` (Android 9) et `tele8` (Android 8.0).
  - `partie` ne rejoue que certains morceaux : `accueil`, `tv`, `sport`, `films`, `series`, `reprendre`, `recherche`, `reglages`, `coupure`, `maj`, `fins`, `sauts`, `choix` (chacun des 18 sauts), `barre`, `barre_vlc`, `barre_generiques`, `barre_replay` (barre de lecture : total des appuis, image figée, défilement, avec un film de 2 h 09), `chaines`, `confort`, `sauvegarde`, `enreg`, `multi`, `demarrage`, `migration`, `message` (fichier d'installation abîmé, appareil plein), `appui` (OK tenu longtemps sur une vraie télécommande), `installation` (le fichier publié est-il lu par cet Android ?), `ouverture` (accueil immédiat quoi que fasse le fournisseur), `reprise` (données laissées par la version publiée), `vitesse` (temps d'affichage de l'accueil avec une grosse playlist, ex. `vitesse,v1.0.106,essai` ; ajouter `lent` pour un fournisseur lent, `trace` pour voir où passe le temps), `memoire` (mémoire occupée pendant la mise à jour d'une grosse playlist, ex. `memoire,v1.0.106,essai,enorme,petit` sur la tablette), `vod` (recherche dans Films et Séries, par acteur, « Vu » et favoris), `historique` (catégorie Historique de Films et de Séries), `replay` (avancer et reculer dans une émission passée, avec un faux fournisseur qui envoie les replays d'un trait comme les vrais ; `replay_avant` : la même chose avec la version publiée), `image` (l'image des chaînes bouge-t-elle ? six sortes de flux, avec la puce de l'appareil puis le décodeur logiciel ; `image_avant` : avec la version publiée). Ajouter `theme9` ou `theme10` refait les mêmes photos dans le thème Noir violet ou Noir bleu (ex. `theme9,accueil,films`).
- Workflow « menage » (`menage.yml`), à lancer à la main : supprime toutes les versions publiées sauf celle indiquée.

### Secrets GitHub nécessaires
Les clés ne sont jamais dans le dépôt. Elles sont fournies à la compilation par les secrets du dépôt :

| Secret | Contenu |
|---|---|
| `NEXORA_KEYSTORE` | Fichier de signature `.jks`, encodé en base64 |
| `NEXORA_KEYSTORE_PASSWORD` | Mot de passe de ce fichier |
| `TMDB_KEY` | Clé de l'API TMDB (affiches, casting, recommandations) |

Ces secrets gardent leur ancien nom : les renommer obligerait à modifier la compilation. Garde la clé de signature et son mot de passe en lieu sûr : sans eux, les mises à jour ne pourraient plus s'installer par-dessus l'appli.

## Crédits

- Données des films et séries : [TMDB](https://www.themoviedb.org). Cette appli utilise l'API TMDB sans être approuvée ni certifiée par TMDB.
- Repères de générique : [TheIntroDB](https://theintrodb.org) et [IntroDB](https://introdb.app).
- Lecture : Media3 / ExoPlayer, extension FFmpeg et libVLC.
- Skills Claude du dossier `.claude/skills/` : [chrisbanes/skills](https://github.com/chrisbanes/skills) (licence Apache 2.0).
