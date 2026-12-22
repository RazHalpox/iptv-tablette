# Lunar TV — lecteur IPTV pour tablette, TV et téléphone

Lecteur IPTV personnel dans l'esprit de TiviMate (anciennement « Nexora »).
L'interface s'adapte toute seule à l'appareil :

- **Tablette** (pensée pour la Honor MagicPad 4) : tactile, en paysage.
- **Boîtier TV** (Formuler Z12 Ultra, Xiaomi TV Box, Fire TV Stick…) : tout se pilote à la télécommande, avec un contour lumineux sur l'élément sélectionné.
- **Téléphone Android** : barre d'onglets en bas et écrans adaptés aux petits formats.

## Fonctions

### Playlists
- Connexion **Xtream Codes** ou **lien M3U**. Un lien `get.php?username=…` est converti automatiquement en Xtream.
- Plusieurs playlists, User-Agent personnalisable, lien de guide TV personnalisé.
- **Assistant de tri** des catégories et éditeur de catégories : ordre, masquage et filtre de mots (« Adulte », « XXX »…).
- **Contrôle parental** par code PIN sur les catégories choisies.

### Accueil
- Carrousel des nouveautés, **Top 10** du moment, tendances TMDB présentes dans la playlist.
- **Continuer à regarder** et lignes « **Parce que tu as regardé…** ».

### TV en direct et guide
- Chaînes par catégorie avec le programme en cours et le suivant, affichées en **liste ou en vignettes**.
- **Groupes personnalisés** et **renommage des catégories** par appui long.
- **Guide TV** en grille (XMLTV, fichiers `.gz` acceptés) avec la barre « maintenant » et une opacité réglable sur TV.
- **Replay** (catch-up) si le fournisseur le propose.
- Rubrique **Sport** : matchs et courses du guide classés par discipline (foot, F1, endurance, moto, rugby, tennis, basket…), en direct ou à venir.

### Films et séries
- Fiches détaillées enrichies par **TMDB** : résumé, casting, bande-annonce.
- Choix entre les **différentes versions** d'un même film (4K, 1080p, MULTI…).
- Saisons et épisodes, avec la barre des saisons qui reste en haut.
- **Recherche par acteur** : un appui sur sa photo liste ses films et séries présents dans la playlist.
- Boutons **« Films similaires » / « Séries similaires »** (recommandations TMDB présentes dans la playlist).
- **Passer le générique** de début, le résumé et le générique de fin (minutages de TheIntroDB et d'IntroDB). S'il y a une scène après le générique de fin, on y va directement ; sinon l'épisode suivant démarre.
- **Reprise de lecture** là où tu t'étais arrêté.

### Partout
- **Favoris** (chaînes, films, séries) et **recherche** dans tout le catalogue, sans tenir compte des accents.
- **Thèmes de couleur**, dont « Cosmos » aux couleurs du logo, et taille du texte réglable.

### Lecteur
- Deux moteurs au choix, **ExoPlayer** et **VLC**. Le choix est mémorisé pour chaque chaîne, avec bascule automatique en cas de souci.
- Qualité maximale forcée avec ExoPlayer. Le son AC3 / E-AC3 / DTS est lu même si l'appareil ne le gère pas (décodeur FFmpeg).
- **AFR** (fréquence d'image automatique) sur les boîtiers TV, avec ExoPlayer : l'écran passe en 24, 25, 50 ou 60 Hz selon la vidéo.
- Zapping par glisser haut/bas ou à la télécommande, avec le guide accessible depuis la lecture.
- Avance et retour de 10 s, 20 s, 30 s ou 1 min (pastille « 10 s » de la barre) : les appuis rapprochés s'additionnent, et on peut maintenir la flèche.
- Choix de la piste audio et des sous-titres, format d'image (adapter / étirer / zoom).

## Installer

### Première installation
- **Tablette ou téléphone** : télécharge l'APK depuis l'onglet **Releases** du dépôt et ouvre-le.
- **Boîtier TV** (avec l'appli *Downloader*) : saisis ce lien, qui donne toujours la dernière version :

  https://github.com/RazHalpox/iptv-tablette/releases/latest/download/Nexora.apk

  Le fichier garde le nom `Nexora.apk` pour que ce lien ne change jamais.

### Mises à jour
L'appli vérifie les mises à jour à chaque lancement et propose de les installer, même sur l'écran d'ajout de playlist. Tu peux aussi vérifier à la main dans **Réglages → À propos → Vérifier maintenant**.
Une mise à jour s'installe par-dessus l'ancienne version sans perdre les réglages.

## Comment l'appli est fabriquée

- Chaque envoi sur la branche `main` compile automatiquement l'appli (onglet **Actions**, workflow « Compiler l'APK »).
  - La compilation est publiée dans **Releases** sous le nom `Lunar TV 1.0 (build N)`, avec deux fichiers : `LunarTV-1.0-buildN.apk` et `Nexora.apk`.
  - Le numéro de version vient de `version.txt`, et le numéro de build est celui de la compilation.
- Mettre `[skip ci]` dans le message d'un commit évite la compilation.
- Mettre `[nettoyage]` dans le message d'un commit supprime les anciennes versions publiées.
- Workflow « Vérification du code » (`verif.yml`), à lancer à la main : contrôle Android Lint.
- Workflow « Captures d'écran » (`captures.yml`), à lancer à la main : fait tourner l'appli sur trois appareils simulés (tablette, télé avec télécommande, téléphone) avec un faux fournisseur, et photographie les écrans. Les images sont dans le journal du workflow.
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
