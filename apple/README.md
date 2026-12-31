# Lunar TV pour Mac, iPhone et iPad

Même appli que sur Android, fabriquée à partir du **même code** : les écrans, la playlist, le guide, les favoris… viennent
de `app/src/main/java`. Rien n'est recopié à la main. Ce dossier ne contient que ce qui change d'un appareil à l'autre.

L'appli Android n'est pas concernée : tout vit dans la branche `apple`, et rien n'y est publié.

## Ce que contient le dossier

| Où | Quoi |
|---|---|
| `outils/sources.py` | Reprend le code Android et le retouche là où il parle à Android (liste `RETOUCHES`) |
| `lunar/src/partage` | Les fonctions d'Android dont se sert l'appli, réécrites pour Apple sous le même nom |
| `lunar/src/jvmMain` | Mac (et tout ordinateur) : fenêtre, souris, clavier, lecteur VLC |
| `lunar/src/iosMain` | iPhone et iPad : fichiers, réseau, dates (les fonctions de Java n'y existent pas) |
| `ios` | L'appli Xcode : fenêtre, lecteur Apple et lecteur VLC, en Swift |
| `outils` | Fabrication, VLC, essais automatiques et photos |

## Quand l'appli Android change

Une nouveauté Android arrive ici toute seule à la compilation suivante, une fois `main` fusionnée dans `apple`.

Si le code a changé à un endroit retouché, la compilation s'arrête et `sources.py` dit lequel. Il suffit de remettre la
retouche d'accord avec le nouveau code, puis de vérifier :

    python3 apple/outils/sources.py mac /tmp/mac
    python3 apple/outils/sources.py ios /tmp/ios

Si l'appli se sert d'une nouvelle fonction d'Android ou de Java, le compilateur la réclame : l'ajouter dans `partage` (Android)
ou `iosMain` (Java). Une nouvelle image se déclare dans `partage/…/R.kt` ; si elle existe en plusieurs tailles, c'est celle de
`drawable-xxxhdpi` qui sert partout.

## Fabriquer et essayer

Tout se fait sur GitHub, en envoyant un commit sur la branche `apple`. Son message dit quoi faire :

| Mot dans le message | Ce qui se passe |
|---|---|
| *(rien)* ou `[ordinateur]` | Compile pour ordinateur, parcourt l'appli, et s'en sert à la souris et au clavier |
| `[verif-ios]` | Vérifie seulement que le code compile pour iPhone et iPad (2 minutes) |
| `[mac]` | Fabrique le `.dmg` et l'essaie sur un vrai Mac |
| `[ios]` | Fabrique l'appli et l'essaie dans un iPhone et un iPad simulés, puis au doigt (`ios/Essais`) |
| `[ipa]` | Fabrique le `.ipa` pour un vrai iPhone ou iPad, sans signature, et essaie cette version définitive dans un iPhone simulé |
| `[reseau]` | Sans l'appli : cherche si des connexions ratées pendant un essai viennent de la machine de GitHub |

Les fichiers à installer sont en bas de la page de chaque exécution, dans l'onglet Actions (« Artifacts »).
Les essais utilisent le faux fournisseur de `.github/captures/serveur.py` : aucun vrai abonnement n'est nécessaire.

## Bon à savoir

- **Mac** : puces Apple (M1 et suivantes), macOS 13 ou plus récent. Un seul lecteur, VLC, livré avec l'appli.
  La puce vidéo garde ses images pour elle et VLC ne peut pas y écrire de sous-titres : les films passent donc par le
  processeur, sauf en 4K sans sous-titres (voir `VlcEngine.kt`).
- **iPhone et iPad** : iOS 16 ou plus récent. Le lecteur d'Apple lit le HLS et le mp4 ; VLC (VLCKit) lit le reste et prend le
  relais tout seul. Pas d'enregistrement : iOS met en pause une appli qui n'est plus à l'écran.
- **Fenêtres sur iPhone** : après une rotation, Compose oublie parfois de limiter leur taille, et leur texte disparaît. Toute
  nouvelle fenêtre doit passer par `NxDialog` ou recevoir `Modifier.dansLEcran()` (voir `Ecrans.kt`).
- **Images PNG** : ne pas laisser Xcode les « optimiser » (`COMPRESS_PNG_FILES`), l'appli ne saurait plus les lire.
- La clé TMDB vient du secret GitHub `TMDB_KEY`, comme pour Android. Aucun identifiant n'est écrit dans le dépôt.
