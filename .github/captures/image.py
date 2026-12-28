"""L'image des chaînes en direct bouge-t-elle, quelle que soit la sorte de flux ? (PARTIE=image)

PARTIE=image_avant : la même chose avec la version publiée, pour montrer un défaut signalé.
"""

SORTES = ["H.264 avec séparateurs", "H.264 sans séparateurs", "H.264 entrelacé", "HEVC", "MPEG-2", "radio"]


def image_bouge():
    """Trois photos de l'écran à 1,2 seconde d'écart : le milieu change-t-il à chaque fois ? Et différence moyenne."""
    from PIL import ImageChops, ImageStat
    vues = []
    for _ in range(3):
        time.sleep(1.2)
        vues.append(Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("L"))
    w, h = vues[0].size
    c = (w // 5, h * 3 // 10, w * 4 // 5, h * 7 // 10)
    d = [ImageStat.Stat(ImageChops.difference(a.crop(c), b.crop(c))).mean[0] for a, b in zip(vues, vues[1:])]
    return min(d) > 0.3, [round(x, 2) for x in d]


def infos_lecteur():
    """Décodeur et images perdues, lus dans les infos techniques du lecteur."""
    if TV:
        key("down", wait=1)
        go("Infos techniques", steps=16, ok=True, wait=1.5)
    else:
        show_controls()
        tap("Infos techniques", exact=True, wait=1.5)
    t = " / ".join(x.replace("\n", " / ") for x in textes() if "Images perdues" in x or x == "VLC")
    if TV:
        key("back", wait=1)
    return t[:260]


def chaines_qui_bougent(titre, sortes):
    for k in sortes:
        fournisseur(flux=k + 1)
        ouvrir("TV en direct")
        if TV:
            key("right")
        if not find("Une FHD"):
            choisir("Toutes les chaînes", wait=1.5) if find("Toutes les chaînes") else None
        lancer("Une FHD", wait=12 if SORTES[k] == "MPEG-2" else 9)
        bouge, d = image_bouge()
        if SORTES[k] == "radio":
            sh("input keyevent 126")
            dit(f"{titre}, radio : pas d'erreur", False, vu("Réessayer") or crashed())
        elif k == 1 and titre != "décodeur logiciel":  # sans séparateurs, la puce du simulateur finit par se bloquer (flux très rares)
            print(f"{titre}, {SORTES[k]} : l'image bouge {d} : {bouge}", flush=True)
        else:
            dit(f"{titre}, {SORTES[k]} : l'image bouge {d}", True, bouge)
        shot("im_" + slug(titre) + f"_{k}", 0)
        if k == 0 and titre != "décodeur logiciel":  # un blocage peut n'arriver qu'au bout d'un moment
            time.sleep(100)
            bouge, d = image_bouge()
            dit(f"{titre}, {SORTES[k]} : toujours, deux minutes plus tard {d}", True, bouge)
        t = infos_lecteur()
        print("infos :", t, flush=True)
        if SORTES[k] == "MPEG-2" and "tabl" in MODE:  # cette tablette n'a pas de décodeur pour lui : VLC prend le relais
            dit(f"{titre}, MPEG-2 sans décodeur", True, "VLC" in t)
        quitter_lecteur()
        time.sleep(1)
    fournisseur(flux=0)


def essai_image():
    # MPEG-2 en dernier : si VLC a pris le relais, l'appli s'en souvient pour cette chaîne
    chaines_qui_bougent("puce de l'appareil", (0, 1, 2, 3, 5, 4))
    relancer(image_logicielle=True, chaines_vlc=None)
    chaines_qui_bougent("décodeur logiciel", range(4))
    dit("plantage", False, crashed())


def essai_image_avant():
    installer_publiee()
    (tele_connexion if TV else connect_touch)()
    chaines_qui_bougent("version publiée", range(3))
