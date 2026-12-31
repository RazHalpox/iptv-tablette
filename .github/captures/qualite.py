# ======================= Étiquette de qualité du lecteur (à demander : PARTIE=qualite) =======================
#
# « 4K », « FHD », « HD », « SD », en haut à droite : d'après la taille de l'image, largeur comprise. Un film au format cinéma n'a pas
# ses bandes noires dans l'image : 3840×1740 est bien de la 4K. Un petit film par taille (taille_….mkv, films « Zz image A » à « F »),
# lu par ExoPlayer puis par VLC. Chargé par scenario.py.

QUALITES = {"A": ("3840×1740", "4K"), "B": ("3840×2160", "4K"), "C": ("1920×800", "FHD"), "D": ("1440×1080", "FHD"), "E": ("1280×536", "HD"), "F": ("720×576", "SD")}


def etiquette():
    """L'étiquette affichée en haut à droite du lecteur (la touche pause fait apparaître les commandes)."""
    w, h = size()
    for _ in range(6):
        sh("input keyevent 127")
        time.sleep(0.8)
        for q in ("4K", "FHD", "HD", "SD"):
            if any(b[0] > w * 0.4 and b[1] < h * 0.25 for b in find(q, True)):
                return q
        time.sleep(1.5)
    return ""


def essai_qualite():
    for moteur in ("exo", "vlc"):
        relancer(moteur_vod=moteur)
        ouvrir("Films")
        choisir_categorie("Tous les films")
        loupe("Chercher dans Films")
        chercher("zz image")
        for k, (taille, attendu) in QUALITES.items():
            ouvrir_carte(f"Zz image {k}")
            lancer_lecture()
            dit(f"{moteur}, image {taille}", attendu, etiquette())
            shot(f"qualite_{moteur}_{k}", 0)
            for _ in range(5):  # lecteur → fiche → liste
                if find(f"Zz image {k}") and (find("Lecture", True) or any(t.startswith("Reprendre à") for t in textes())) and not find("Infos techniques"):
                    break
                key("back", wait=1.5)
            key("back", wait=1.5)
        fermer_recherche()
    dit("plantage", False, crashed())


def essai_qualite_demo():
    """Le lecteur en entier avec chaque vignette, sur de jolis paysages (sombre, clair…) : pour les montrer."""
    global n_shot
    relancer(moteur_vod="exo", masquage_s=20)
    ouvrir("Films")
    choisir_categorie("Tous les films")
    loupe("Chercher dans Films")
    chercher("zz image")
    for k in ("A", "C", "E", "F"):
        ouvrir_carte(f"Zz image {k}")
        lancer_lecture()
        time.sleep(3)
        if TV:
            key("down", wait=1.2)
        else:
            show_controls()
            time.sleep(0.5)
        n_shot += 1
        ecran_complet().save(f"{OUT}/{MODE}_{n_shot:02d}_vignette_{QUALITES[k][1]}.jpg", quality=93, subsampling=0)
        print("capture", n_shot, "vignette", QUALITES[k][1], flush=True)
        dit(f"image {QUALITES[k][0]}", QUALITES[k][1], etiquette())
        for _ in range(5):
            if find(f"Zz image {k}") and (find("Lecture", True) or any(t.startswith("Reprendre à") for t in textes())) and not find("Infos techniques"):
                break
            key("back", wait=1.5)
        key("back", wait=1.5)
