# ======================= Haut des fiches (à demander : PARTIE=saisons ; saisons_avant : avec la version publiée) =======================
#
# Fiche d'une série : la ligne des saisons reste collée en haut et les épisodes passent dessous. Elle doit rester posée sur l'image de
# fond, sans bande derrière elle ni reste d'épisode à côté. L'image d'essai est claire : la moindre trace s'y voit, et se mesure.
# Fiche d'un film à la télé : un titre sur deux lignes reste visible en entier. Chargé par scenario.py.

NUAGES = "Zz nuages d'été"


def ecran_complet():
    return Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")


def a_droite_des_saisons():
    """Zone de l'image juste à droite des saisons, à leur hauteur ; None si elles ne sont pas affichées."""
    f = [b for k in (1, 2, 3) for b in find(f"Saison {k}", True)]
    if len(f) < 3:
        return None
    w = size()[0]
    m = max(b[3] - b[1] for b in f)
    return max(b[2] for b in f) + 2 * m, min(b[1] for b in f) - m // 2, int(w * 0.955), max(b[3] for b in f) + m // 3


def comparer(cas, ref, z):
    """L'image à droite des saisons est-elle celle du fond, sans rien par-dessus ? (écart moyen, sur 255)"""
    from PIL import ImageChops, ImageStat
    im = ecran_complet()
    a, b = ref.crop(z).convert("L"), im.crop(z).convert("L")
    e = ImageStat.Stat(ImageChops.difference(a, b)).mean[0]
    print(f"zone {z} : fond {ImageStat.Stat(a).mean[0]:.0f}, écran {ImageStat.Stat(b).mean[0]:.0f}, écart {e:.1f}", flush=True)
    dit(cas, True, e < 4)
    return im


def garder(nom, im):
    global n_shot
    n_shot += 1
    w = {"tablette": 1500, "tele": 1280, "telephone": 560}[MODE]
    im.resize((w, round(im.height * w / im.width)), Image.LANCZOS).save(f"{OUT}/{MODE}_{n_shot:02d}_{nom}.jpg", quality=80, optimize=True)
    print("capture", n_shot, nom, flush=True)


def film_page(nom, action, apres=1.0):
    """Filme l'écran pendant [action] : pour voir les épisodes s'effacer."""
    global n_shot
    w, h = size()
    k = min(1, 1920 / max(w, h))
    sh("rm -f /sdcard/page.mp4")
    p = subprocess.Popen(["adb", "shell", f"screenrecord --size {int(w * k) // 2 * 2}x{int(h * k) // 2 * 2} --bit-rate 12000000 --time-limit 60 /sdcard/page.mp4"],
                         stdout=subprocess.DEVNULL, stderr=subprocess.STDOUT)
    time.sleep(1.5)
    action()
    time.sleep(apres)
    sh("pkill -INT screenrecord")
    try:
        p.wait(20)
    except subprocess.TimeoutExpired:
        p.kill()
    time.sleep(0.5)
    adb("pull", "/sdcard/page.mp4", "/tmp/page.mp4")
    n_shot += 1
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", "/tmp/page.mp4", "-vf", "fps=30,scale='min(1280,iw)':-2", "-an", "-c:v", "libx264", "-crf", "20", "-pix_fmt", "yuv420p",
                    f"{OUT}/{MODE}_{n_shot:02d}_film_{nom}.mp4"], check=False)


def fiche_nuages():
    ouvrir("Séries")
    loupe("Chercher dans Séries")
    chercher("zz nuages")
    ouvrir_carte(NUAGES, wait=8)


def haut_de_page():
    if TV:
        for _ in range(12):  # (« haut » maintenu ne suffirait pas : la page suit la sélection)
            s = selected()
            if s and any(s[1][0] <= b[0] and s[1][2] >= b[2] and s[1][1] <= b[1] and s[1][3] >= b[3] for b in find("Saison 1", True)):
                break
            key("up", wait=0.3)
        time.sleep(1)
    else:
        for _ in range(4):
            scroll(-0.7, wait=0.4)


def ligne_des_saisons():
    fiche_nuages()
    ref = ecran_complet()
    garder("saisons_haut", ref)
    if PHONE:  # la ligne des saisons défile avec le reste
        scroll(0.35)
        garder("saisons_plus_bas", ecran_complet())
        return
    if TV:
        key("right", wait=0.8)
        where("à droite des boutons")
        go("1. ", steps=12)
        where("premier épisode")
        garder("saisons_e1", ecran_complet())
        for n in (2, 3, 4):
            key("down", wait=1.2)
            z = a_droite_des_saisons()
            im = comparer(f"rien derrière les saisons, épisode {n}", ref, z) if z else ecran_complet()
            garder(f"saisons_e{n}", im)
        where("quatrième épisode")

        def aller_retour():
            for _ in range(4):
                key("down", wait=0.75)
            for _ in range(6):
                key("up", wait=0.75)
        film_page("saisons", aller_retour)
        # Choisir une saison pendant que la ligne est collée en haut
        for _ in range(3):
            key("down", wait=0.5)
        haut_de_page()
        where("ligne des saisons")
        garder("saisons_selection", ecran_complet())
        go("Saison 2", exact=True, ok=True, wait=1.5)
        where("saison 2 choisie")
        garder("saisons_2", ecran_complet())
        dit("saison 2 affichée", True, vu("Saison 2", True))
        return
    w, h = size()
    # Au doigt : plusieurs arrêts, un épisode plus ou moins engagé sous les saisons
    for k, pas in enumerate((0.42, 0.06, 0.05, 0.05, 0.25)):
        sh(f"input swipe {int(w * 0.7)} {int(h * 0.85)} {int(w * 0.7)} {int(h * (0.85 - pas))} 900")
        time.sleep(1.2)
        z = a_droite_des_saisons()
        # Arrivée en haut : la ligne est collée tant que l'épisode au-dessus d'elle reste caché
        im = comparer(f"rien derrière les saisons, arrêt {k + 1}", ref, z) if z and z[1] < h * 0.12 else ecran_complet()
        garder(f"saisons_arret_{k + 1}", im)

    def glisser():
        for a, b, d in ((0.85, 0.45, 2500), (0.85, 0.35, 2500), (0.35, 0.85, 2500), (0.35, 0.95, 2000)):
            sh(f"input swipe {int(w * 0.7)} {int(h * a)} {int(w * 0.7)} {int(h * b)} {d}", timeout=30)
            time.sleep(0.4)
    film_page("saisons", glisser)
    # Toucher à droite des saisons ne lance pas l'épisode caché dessous
    sh(f"input swipe {int(w * 0.7)} {int(h * 0.85)} {int(w * 0.7)} {int(h * 0.3)} 600")
    time.sleep(1.5)
    z = a_droite_des_saisons()
    if z:
        sh(f"input tap {(z[0] + z[2]) // 2} {(z[1] + z[3]) // 2}")
        time.sleep(3)
        dit("un appui à côté des saisons ne lance rien", True, vu("Saison 1", True) and not vu("Infos techniques"))
    tap("Saison 2", exact=True, wait=1.5)
    garder("saisons_2", ecran_complet())


def titre_du_film():
    """Télécommande : le titre (deux lignes) reste visible à l'ouverture, d'un bouton à l'autre, et quand on revient d'en bas."""
    for taille in (1.0, 1.15, 1.3):
        sh(f"settings put system font_scale {taille}")
        time.sleep(4)
        fiche_film("Black Pearl")
        time.sleep(5)

        def titre():
            f = [b for b in find("Black Pearl") if b[0] > 500]  # (l'affiche, à gauche, porte le même texte)
            return (f[0][1], f[0][3] - f[0][1]) if f else None
        t = titre()
        garder(f"titre_{round(taille * 100)}", ecran_complet())
        dit(f"titre entier à l'ouverture, texte x{taille} {t}", True, bool(t) and t[0] >= 100 and t[1] >= 110)
        key("right", "right", wait=0.8)
        t = titre()
        dit(f"titre entier sur un autre bouton, texte x{taille} {t}", True, bool(t) and t[0] >= 100 and t[1] >= 110)
        key("down", "down", wait=1.2)
        where("en bas de la fiche")
        garder(f"titre_{round(taille * 100)}_bas", ecran_complet())
        key("up", "up", wait=1.2)
        t = titre()
        dit(f"titre entier en revenant d'en bas, texte x{taille} {t}", True, bool(t) and t[0] >= 100 and t[1] >= 110)
        key("back", wait=2)
        fermer_recherche()
    sh("settings put system font_scale 1.0")
    time.sleep(3)


def essai_saisons():
    ligne_des_saisons()
    if TV:
        for _ in range(4):
            if not find("Saison 1", True):
                break
            key("back", wait=1.5)
        fermer_recherche()
        titre_du_film()
    dit("plantage", False, crashed())


def essai_saisons_avant():
    """La même page avec la version publiée."""
    installer_publiee()
    (tele_connexion if TV else connect_touch)()
    ligne_des_saisons()
