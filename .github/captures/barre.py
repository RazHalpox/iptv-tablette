# ======================= Barre de lecture et sauts (à demander : PARTIE=barre, barre_vlc, barre_generiques, barre_replay, barre_publiee, barre_demo) =======================
#
# Au premier appui l'image et le son s'arrêtent, le total des appuis s'affiche à côté du temps, et la vidéo n'est déplacée
# qu'une fois, un peu après le dernier. Sur la barre, un appui vaut une minute et la touche maintenue la fait défiler.
# Film d'essai de 2 h 09. L'écran est filmé pendant les appuis : l'arrêt de l'image est mesuré, et le bas de l'écran (barre et
# temps) est réuni en planches (barre_…), à regarder. Chargé par scenario.py.
import glob
import shutil

LONG = 7768  # durée du film d'essai
cadre = None  # taille du film de l'écran


def plages():
    """Morceaux du film demandés au faux fournisseur : un saut hors de la mémoire en fait une nouvelle."""
    return json.loads(urllib.request.urlopen("http://127.0.0.1:8080/plages", timeout=20).read())


def rafale(*suite):
    """Suite d'appuis au rythme voulu, envoyée par un seul programme de l'appareil : (touche ou point (x, y), secondes d'attente
    ensuite[, secondes pendant lesquelles la touche reste enfoncée]). Renvoie l'heure à laquelle le dernier est relâché."""
    l = ["type= raw events", "count= 1", "speed= 1.0", "start data >>"]
    for quoi, apres, *tenue in suite:
        if isinstance(quoi, tuple):
            l.append(f"Tap({quoi[0]},{quoi[1]},50)")
        else:
            c = KEYS[quoi]
            l.append(f"DispatchKey(0,0,0,{c},0,0,0,0)")
            if tenue:  # comme Android : une répétition après 400 ms, puis toutes les 50 ms
                l.append("UserWait(400)")
                for k in range(1, int((tenue[0] - 0.4) / 0.05 + 0.5) + 1):
                    l += [f"DispatchKey(0,0,0,{c},{k},0,0,0)", "UserWait(50)"]
            else:
                l.append("UserWait(50)")
            l.append(f"DispatchKey(0,0,1,{c},0,0,0,0)")
        l.append(f"UserWait({int(apres * 1000)})")
    with open("/tmp/rafale.txt", "w") as f:
        f.write("\n".join(l) + "\n")
    adb("push", "/tmp/rafale.txt", "/data/local/tmp/rafale.txt")
    r = sh("monkey -f /data/local/tmp/rafale.txt 1 2>&1", timeout=90)
    if "injected" not in r:
        print("appuis non envoyés :", r.strip()[:200], flush=True)
    return time.time() - suite[-1][1]


def duree_appuis(suite):
    """Secondes entre le premier appui et le moment où le dernier est relâché."""
    return sum((t[2] if len(t) > 2 else 0.05) + t[1] for t in suite) - suite[-1][1]


def filmer(action, apres=1.0):
    """Filme l'écran pendant [action], puis [apres] secondes. Renvoie (10 images par seconde : le haut du film en petit et le bas
    de l'écran, résultat de l'action)."""
    global cadre
    if cadre is None:
        w, h = size()
        k = 1280 / max(w, h)
        cadre = int(w * k) // 2 * 2, int(h * k) // 2 * 2
    sh("rm -f /sdcard/barre.mp4")
    p = subprocess.Popen(["adb", "shell", f"screenrecord --size {cadre[0]}x{cadre[1]} --bit-rate 6000000 --time-limit 90 /sdcard/barre.mp4"],
                         stdout=subprocess.DEVNULL, stderr=subprocess.STDOUT)
    time.sleep(1.2)
    r = action()
    time.sleep(apres)
    sh("pkill -INT screenrecord")
    try:
        p.wait(20)
    except subprocess.TimeoutExpired:
        p.kill()
    time.sleep(0.5)
    shutil.rmtree("/tmp/barre", ignore_errors=True)
    os.makedirs("/tmp/barre")
    adb("pull", "/sdcard/barre.mp4", "/tmp/barre/f.mp4")
    subprocess.run(["ffmpeg", "-v", "error", "-i", "/tmp/barre/f.mp4", "-vf", "fps=10", "-q:v", "2", "/tmp/barre/%04d.jpg"], check=False)
    vues, (w, h) = [], cadre
    bas = (0, int(h * (0.72 if PHONE else 0.80)), int(w * 0.62), h)
    for f in sorted(glob.glob("/tmp/barre/*.jpg")):
        with Image.open(f) as im:
            im = im.convert("RGB")
            # haut de l'image, loin des commandes
            vues.append((im.crop((w // 10, h * 19 // 100, w * 9 // 10, h * 41 // 100)).convert("L").resize((400, 110)), im.crop(bas)))
    if len(vues) < 25:
        print("écran mal filmé :", len(vues), "images", flush=True)
    return vues, r


def arret(vues):
    """Plus long arrêt de l'image : (durée en s, première image, dernière image, repart-elle ensuite ?)."""
    from PIL import ImageChops, ImageStat
    d = [ImageStat.Stat(ImageChops.difference(a[0], b[0])).mean[0] for a, b in zip(vues, vues[1:])]
    # Le film de l'écran est compressé : chaque chiffre qui change y laisse un peu de bruit partout, bien moins qu'une image qui bouge
    seuil = max(0.12, 0.25 * sorted(d)[len(d) * 85 // 100]) if d else 1
    bouge = [x > seuil for x in d]
    mieux, debut = (0, 0), None
    for i, x in enumerate(bouge + [True]):
        if x:
            if debut is not None and i - debut > mieux[1] - mieux[0]:
                mieux = debut, i
            debut = None
        elif debut is None:
            debut = i
    return (mieux[1] - mieux[0]) / 10, mieux[0], mieux[1], any(bouge[mieux[1]:])


def planche(nom, vues, a, b):
    """Bas gauche de l'écran, cinq fois par seconde, d'un peu avant l'arrêt de l'image à un peu après ; secondes depuis l'arrêt."""
    global n_shot
    from PIL import ImageDraw, ImageFont
    larg, police = 620, ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 18)
    pas = max(2, (b - a + 14) // 24)  # une trentaine d'images au plus
    l = [(i, vues[i][1]) for i in range(max(0, a - 4), min(len(vues), b + 10), pas)]
    if not l:
        return
    k = round(l[0][1].height * larg / l[0][1].width)
    s = Image.new("RGB", (larg * 2 + 10, (k + 26) * ((len(l) + 1) // 2)))
    d = ImageDraw.Draw(s)
    for n, (i, im) in enumerate(l):
        x, y = (n % 2) * (larg + 10), (n // 2) * (k + 26)
        s.paste(im.resize((larg, k), Image.LANCZOS), (x, y + 24))
        d.text((x + 6, y + 2), f"{(i - a) / 10:+.1f} s", fill=(255, 220, 0), font=police)
    n_shot += 1
    s.save(f"{OUT}/{MODE}_{n_shot:02d}_barre_{nom}.jpg", quality=66, optimize=True)
    print("capture", n_shot, "barre_" + nom, flush=True)


def ecran_entier(nom, i):
    """Une image du film, en entier : tout le lecteur pendant les appuis."""
    global n_shot
    if os.path.exists(f"/tmp/barre/{i + 1:04d}.jpg"):
        n_shot += 1
        shutil.copy(f"/tmp/barre/{i + 1:04d}.jpg", f"{OUT}/{MODE}_{n_shot:02d}_ecran_{nom}.jpg")


def essai_sauts(nom, saut_, attente, *suite, action=None, duree=0.0, demande=True, moteur="EXO", avant=None, marge=3):
    """Film en lecture, puis cette suite d'appuis : l'image s'arrête au premier, et un seul déplacement, de [saut_] secondes, a lieu
    [attente] secondes après le dernier. [demande] : faux si rien ne doit être demandé au fournisseur, None si peu importe."""
    p = ou(127)
    if avant:
        avant()
    sh("input keyevent 126")
    time.sleep(0.8)
    n, t = len(plages()), time.time()
    vues, dernier = filmer(action or (lambda: rafale(*suite)))
    neuves = [round(d["heure"] - dernier, 1) for d in plages()[n:]]
    q = ou(127)
    ecoule = time.time() - t
    s, a, b, repart = arret(vues)
    planche(slug(nom), vues, a, b)
    ecran_entier(slug(nom), (a + b) // 2)
    dit(f"{moteur}, {nom} : de {hms(p)} à {hms(q)} (saut de {saut_} s)", True, saut_ - marge <= q - p <= saut_ + ecoule + marge)
    # (tablette simulée : le film de l'écran s'arrête parfois avant la reprise ; la position dit alors si la lecture est repartie)
    voulu = (duree_appuis(suite) if suite else duree) + attente
    dit(f"{moteur}, {nom} : image arrêtée {s} s (voulu {voulu:.1f} s, et le temps de charger), puis elle repart", True, voulu - 0.4 <= s <= voulu + 3 and (repart or q - p > saut_ + 1))
    if demande:  # (VLC fait plusieurs demandes pour un même saut)
        dit(f"{moteur}, {nom} : demandé au fournisseur {neuves[:6]} s après le dernier appui (voulu {attente} s)", True,
            bool(neuves) and attente - 0.45 <= min(neuves) <= attente + 1.6 and (len(neuves) <= 2 or moteur == "VLC"))
    elif demande is False:
        dit(f"{moteur}, {nom} : rien demandé au fournisseur", [], neuves)
    return q


def sur_la_barre():
    """Télécommande : sélectionne la barre de lecture depuis n'importe où dans les commandes."""
    for _ in range(6):
        ns = nodes()
        s = selected(ns)
        if s and s[0] == "Barre de lecture":
            return True
        b = next((b for _, d, b, _ in ns if d == "Barre de lecture"), None)
        key("down" if b is None or s is None or s[1][1] < b[1] else "up", wait=0.7)
    print("barre pas atteinte", flush=True)
    return False


def ouvrir_film(moteur):
    """Film de 2 h 09, dans ce lecteur, en pause. Commandes affichées 15 s : lire l'écran prend parfois plus de temps qu'elles ne restent."""
    global rond, cadre
    relancer(moteur_vod=moteur.lower(), masquage_s=15, saut_s=10)
    rond = cadre = None
    fiche_film("Edge of Tomorrow")
    lancer_lecture()
    for _ in range(6):  # VLC met parfois du temps à reprendre là où l'on s'était arrêté
        if ou(126) > 3:
            break
        time.sleep(2)
    return ou(127)


def barre_tele(moteur):
    p = ouvrir_film(moteur)
    if moteur == "EXO":
        dit("durée du film", hms(LONG), hms(bar()[1]) if bar() else "?")
        shot("barre_sans_selection", 0)
        # ▼ deux fois : la barre, avec son point rond ; ▲ et ▼ la quittent sans toucher au film
        key("down", wait=1)
        where("▼ une fois")
        key("down", wait=1)
        s = where("▼ deux fois")
        dit("▼ deux fois : la barre", "Barre de lecture", s and s[0])
        shot("barre_point_rond", 0)
        key("up", wait=0.8)
        s, y = where("▲ depuis la barre"), bar()[4]
        dit("▲ : retour aux boutons du milieu", True, bool(s) and s[1][3] < y - 100)
        key("down", "down", wait=0.8)
        s = where("▼ sous la barre")
        dit("▼ : boutons du bas", True, bool(s) and s[1][1] > y)
        key("up", wait=0.8)
        s = where("▲ depuis le bas")
        dit("▲ : la barre", "Barre de lecture", s and s[0])
        dit("▲ ▼ ne déplacent pas le film", p, bar()[0] if bar() else None)
    # Trois appuis au rythme de la vidéo de référence, puis touche maintenue : 1 appui et 32 répétitions, soit 33 minutes
    # (VLC garde plusieurs minutes d'avance de ce petit film : un saut de 3 minutes peut n'avoir rien à demander)
    essai_sauts("trois appuis sur la barre", 180, 2.0, ("right", 0.85), ("right", 0.85), ("right", 5), moteur=moteur, avant=sur_la_barre, demande=moteur == "EXO" or None)
    essai_sauts("touche maintenue 2 s", 33 * 60, 2.0, ("right", 5, 2.0), moteur=moteur, avant=sur_la_barre)
    if moteur == "EXO":
        essai_sauts("OK y va tout de suite", 120, 0.0, ("right", 0.4), ("right", 0.4), ("ok", 4), avant=sur_la_barre)
        essai_sauts("Retour annule", 0, 0.0, ("right", 0.5), ("right", 0.5), ("back", 3), demande=False, avant=sur_la_barre)
        s = where("après Retour")
        dit("Retour laisse la barre sélectionnée", "Barre de lecture", s and s[0])
        essai_sauts("aller et retour", 0, 2.0, ("right", 0.4), ("right", 0.4), ("left", 0.4), ("left", 4), demande=False, avant=sur_la_barre)
        # Pause demandée pendant le chargement qui suit un saut : le film arrive, et reste en pause
        p = ou(127)
        sur_la_barre()
        sh("input keyevent 126")
        rafale(("right", 0.3), ("ok", 0.15), ("ok", 5))
        q = bar()
        time.sleep(3)
        dit(f"pause pendant le chargement (de {p} s à {q and q[0]} s) : elle est gardée", True, bool(q) and p + 59 <= q[0] <= p + 66 and bar()[0] == q[0])
        # En pause, un saut laisse en pause
        p = ou(127)
        sur_la_barre()
        rafale(("left", 5))
        dit("saut pendant une pause : une minute en arrière", p - 60, bar()[0] if bar() else None)
        a = photo_film()
        time.sleep(2)
        dit("saut pendant une pause : la pause est gardée", True, photo_film() == a and bar()[0] == p - 60)
        # Boutons ronds : le saut choisi (10 s)
        essai_sauts("trois appuis sur le bouton rond", -30, 2.0, ("ok", 0.85), ("ok", 0.85), ("ok", 5), avant=lambda: go("Reculer de 10 secondes", exact=True, steps=6))
    # Commandes quittées : les flèches font les mêmes sauts que les boutons (30 s : déjà en mémoire)
    ou(127)
    key("back", wait=1.5)
    essai_sauts("trois flèches, sans les commandes", 30, 2.0, ("right", 0.85), ("right", 0.85), ("right", 4), demande=None, moteur=moteur)
    dit("plantage", False, crashed())


def photo_film():
    """Haut de l'image, loin des commandes."""
    im = Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True)))
    return im.crop((im.width // 10, im.height * 19 // 100, im.width * 9 // 10, im.height * 41 // 100)).tobytes()


def barre_doigt(moteur):
    ouvrir_film(moteur)
    if moteur == "EXO":
        dit("durée du film", hms(LONG), hms(bar()[1]) if bar() else "?")
        shot("barre_au_doigt", 0)
    x0, y0 = bouton_rond()
    essai_sauts("trois appuis sur le bouton rond", 30, 0.7, ((x0, y0), 0.45), ((x0, y0), 0.45), ((x0, y0), 3), demande=None, moteur=moteur)
    w, h = size()
    d = (int(w * 0.86), int(h * 0.36))
    essai_sauts("deux doubles appuis à droite", 20, 0.7, (d, 0.08), (d, 0.45), (d, 0.08), (d, 3), demande=None, moteur=moteur)
    # Glisser le long de la barre : le total suit le doigt, le film part dès qu'on lâche
    ou(127)
    p, _, x1, x2, y = bar()
    a, b = int(x1 + (x2 - x1) * 0.10), int(x1 + (x2 - x1) * 0.50)

    def glisser():
        sh(f"input swipe {a} {y} {b} {y} 3000", timeout=60)
        t = time.time()
        time.sleep(3)
        return t

    # (le dernier mouvement simulé s'arrête un peu avant le milieu)
    essai_sauts("doigt sur la barre jusqu'au milieu", LONG // 2 - p, 0.0, action=glisser, duree=2.6, moteur=moteur, marge=150)
    ou(127)
    p = bar()[0]
    essai_sauts("appui sur la barre au quart", LONG // 4 - p, 0.0, ((int(x1 + (x2 - x1) * 0.25), y), 4), moteur=moteur)
    if moteur == "EXO":  # très grande écriture : le temps et le total restent lisibles, les boutons à leur place
        sh("settings put system font_scale 1.3")
        time.sleep(8)  # l'écran est refait, et le film recharge là où il en était
        essai_sauts("grande écriture", 30, 0.7, ((x0, y0), 0.45), ((x0, y0), 0.45), ((x0, y0), 3), demande=None)
        sh("settings put system font_scale 1.0")
        time.sleep(2)
    dit("plantage", False, crashed())


def essai_barre():
    (barre_tele if TV else barre_doigt)("EXO")


def essai_barre_vlc():
    (barre_tele if TV else barre_doigt)("VLC")


def essai_barre_generiques():
    """Télécommande : la barre passe par-dessus un générique (de 1 à 2 min) et arrive dans les dernières secondes d'un épisode."""
    global rond, cadre
    relancer(moteur_vod="exo", masquage_s=15, saut_s=10, passer_generique=1)
    rond = cadre = None
    ouvrir_serie("essai des fins", "Le commencement")
    ou(127)
    # Trois appuis : la barre s'arrête un instant sur le générique, qui ne doit pas être « passé » pour autant
    essai_sauts("par-dessus le générique", 180, 2.0, ("right", 0.6), ("right", 0.6), ("right", 5), avant=sur_la_barre)
    # Deux en arrière : on arrive dedans, et là il est passé tout seul
    p = ou(127)
    sur_la_barre()
    sh("input keyevent 126")
    rafale(("left", 0.4), ("left", 6))
    q = ou(127)
    dit(f"arrivé dans le générique : passé tout seul (de {hms(p)} à {hms(q)})", True, 118 <= q <= 135)
    # Touche maintenue jusqu'au bout : 15 s avant la fin, et la carte « Épisode suivant » n'apparaît qu'une fois arrivé
    quitter()
    ouvrir_serie("essai des fins", "Amis pour la vie")
    ou(127)
    sur_la_barre()
    sh("input keyevent 126")
    time.sleep(0.8)
    # (l'écran est lu pendant le film : l'épisode suivant démarre dix secondes après l'apparition de la carte)
    vues, e = filmer(lambda: rafale(("right", 3.5, 7.0)) and ecran())
    s, a, b, _ = arret(vues)
    planche("jusqu_au_bout", vues, a, b)
    shot("barre_jusqu_au_bout", 0)
    dit("au bout : la carte de l'épisode suivant", "carte lire", e)
    print(f"image arrêtée {s} s", flush=True)
    dit("plantage", False, crashed())


def essai_barre_replay():
    """Télécommande : la même chose dans un replay. Le serveur ne repart que d'une minute entière : une demande par saut, pas plus."""
    global rond, cadre
    relancer(moteur_vod="exo", masquage_s=15, saut_s=10)
    rond = cadre = None
    ouvrir_liste()
    ouvrir_match()
    ou(127)
    for nom, saut_, suite in (("replay, trois appuis sur la barre", 180, (("right", 0.85), ("right", 0.85), ("right", 6))),
                              ("replay, touche maintenue 2 s", 33 * 60, (("right", 6, 2.0),)),
                              ("replay, une minute en arrière", -60, (("left", 6),))):
        n = len(demandes())
        q = essai_sauts(nom, saut_, 2.0, *suite, demande=None, avant=sur_la_barre, marge=40)
        dit(f"{nom} : demandes au fournisseur", 1, len(demandes()) - n)
        verifie(nom, q - 1, q + 5)
    dit("plantage", False, crashed())


def essai_barre_publiee():
    """La barre dans le fichier publié (code réduit), avec ses réglages d'origine."""
    installer_publiee()
    (tele_connexion if TV else connect_touch)()
    fiche_film("Edge of Tomorrow")
    lancer_lecture()
    time.sleep(3)
    ou(127)
    if TV:
        essai_sauts("fichier publié, trois appuis sur la barre", 180, 2.0, ("right", 0.85), ("right", 0.85), ("right", 5), avant=sur_la_barre)
        essai_sauts("fichier publié, touche maintenue 2 s", 33 * 60, 2.0, ("right", 5, 2.0), avant=sur_la_barre)
    else:
        x, y = bouton_rond()
        essai_sauts("fichier publié, trois appuis sur le bouton rond", 30, 0.7, ((x, y), 0.45), ((x, y), 0.45), ((x, y), 3), demande=None)
        ou(127)
        p, _, x1, x2, y = bar()
        essai_sauts("fichier publié, appui sur la barre au quart", LONG // 4 - p, 0.0, ((int(x1 + (x2 - x1) * 0.25), y), 4))
    dit("plantage", False, crashed())


def essai_barre_demo():
    """Petite vidéo à montrer (télécommande) : trois appuis sur le bouton rond, puis la barre qui défile, touche maintenue."""
    ouvrir_film("EXO")
    sur_la_barre()
    rafale(*[("right", 0.15)] * 11, ("ok", 4))  # onze minutes après le début
    sh("input keyevent 126")
    key("back", wait=5)
    filmer(lambda: rafale(("down", 1.7), ("left", 1.0), ("ok", 0.85), ("ok", 0.85), ("ok", 4.2), ("down", 1.3), ("right", 5.5, 2.2)), apres=0.5)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", "/tmp/barre/f.mp4", "-vf", "fps=25", "-c:v", "libx264", "-preset", "slow", "-crf", "25", "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart", f"{OUT}/{MODE}_demo.mp4"], check=False)
    dit("vidéo faite", True, os.path.exists(f"{OUT}/{MODE}_demo.mp4"))
