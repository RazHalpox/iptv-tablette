# Nexora — lecteur IPTV pour tablette

Lecteur IPTV personnel pour tablette Android (pensé pour la Honor MagicPad 4), en mode tactile et paysage.

## Fonctions (V1)

- Connexion **Xtream Codes** ou **lien M3U** (un lien `get.php?username=…` est converti automatiquement en Xtream)
- **TV en direct** par catégories, avec le programme en cours et le suivant
- **Guide TV** en grille (XMLTV, fichiers `.gz` acceptés), barre « maintenant »
- **Replay** (catch-up) des programmes passés, si le fournisseur le propose
- **Films** et **séries** avec affiches, fiches détaillées, saisons et épisodes
- **Reprise de lecture** là où tu t'étais arrêté
- **Favoris** (chaînes, films, séries) et **chaînes récentes**
- **Recherche** dans tout le catalogue (sans tenir compte des accents)
- Lecteur : glisser haut/bas pour zapper, double appui ±10 s, choix de la piste audio et des sous-titres, format d'image (adapter / étirer / zoom)
- Son AC3 / E-AC3 / DTS lu même si la tablette ne le gère pas (décodeur FFmpeg)

## Installer

Chaque envoi sur la branche `main` compile automatiquement l'appli (onglet **Actions**).
L'APK est publié dans **Releases** : télécharge le dernier `Nexora-x.x.x.apk` sur la tablette et ouvre-le.

Les mises à jour se font aussi depuis l'appli (Réglages → À propos) et s'installent par-dessus l'ancienne version sans perdre tes réglages.

## Signature

La clé de signature n'est pas dans le dépôt : elle est fournie à la compilation par les secrets GitHub `NEXORA_KEYSTORE` (fichier .jks en base64) et `NEXORA_KEYSTORE_PASSWORD`.
