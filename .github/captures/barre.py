# ======================= Barre de lecture et sauts (à demander : PARTIE=barre) =======================
#
# Au premier appui l'image et le son s'arrêtent, le total des appuis s'affiche à côté du temps, et la vidéo n'est déplacée
# qu'une fois, un peu après le dernier. Sur la barre, un appui vaut une minute et la touche maintenue la fait défiler.
# Film d'essai de 2 h 09. Les photos prises pendant les appuis sont réunies en planches (barre_…), à regarder.
# Chargé par scenario.py.
import struct
import threading

LONG = 7768  # durée du film d'essai


def plages():
    """Morceaux du film demandés au faux fournisseur : un saut hors de la mémoire en fait une nouvelle."""
    return json.loads(urllib.request.urlopen("http://127.0.0.1:8080/plages", timeout=20).read())


def rafale(*suite):
    """Suite d'appuis au rythme voulu, envoyée par un seul programme de l'appareil : (touche ou point (x, y), secondes d'attente
    ensuite[, secondes pendant lesquelles la touche reste enfoncée]). Renvoie l'heure du dernier appui (celle où il est relâché)."""
    l = ["type= raw events", "count= 1", "speed= 1.0", "start data >>"]
    for quoi, apres, *tenue in suite:
        if isinstance(quoi, tuple):
            l.append(f"Tap({quoi[0]},{quoi[1]},50)")
        else:
            c = KEYS[quoi]
            l.append(f"DispatchKey(0,0,0,{c},0,0,0,0)")
            if tenue:  # comme Android : une répétition après 400 ms, puis toutes les 50 ms
                l.append("UserWait(400)")
                for k in range(1, int((tenue[0] - 0.4) / 0.05) + 1):
                    l += [f"DispatchKey(0,0,0,{c},{k},0,0,0)", "UserWait(50)"]
            else:
                l.append("UserWait(60)")
            l.append(f"DispatchKey(0,0,1,{c},0,0,0,0)")
        l.append(f"UserWait({int(apres * 1000)})")
    with open("/tmp/rafale.txt", "w") as f:
        f.write("\n".join(l) + "\n")
    adb("push", "/tmp/rafale.txt", "/data/local/tmp/rafale.txt")
    r = sh("monkey -f /data/local/tmp/rafale.txt 1 2>&1", timeout=90)
    if "injected" not in r:
        print("appuis non envoyés :", r.strip()[:200], flush=True)
    return time.time() - suite[-1][1]


def photo():
    b = adb("exec-out", "screencap", binary=True)  # sans compression : trois fois plus rapide
    w, h = struct.unpack("<II", b[:8])
    return Image.frombuffer("RGBA", (w, h), b[len(b) - w * h * 4:], "raw", "RGBA", 0, 1).convert("RGB")


def filmer(action, apres=4.0):
    """Lance [action] et prend des photos à la suite, jusqu'à [apres] secondes après sa fin. Renvoie (photos datées, son résultat)."""
    res, vues = [], []
    t = threading.Thread(target=lambda: res.append(action()))
    t.start()
    fin = None
    while fin is None or time.time() < fin:
        h = time.time()
        try:
            vues.append((h, photo()))
        except Exception as e:  # noqa: BLE001
            print("photo ratée :", type(e).__name__, flush=True)
        if fin is None and not t.is_alive():
            fin = time.time() + apres
    return vues, res[0]


def arrets(vues):
    """Pour chaque photo sauf la première : l'image a-t-elle changé depuis la précédente ? (haut de l'image, loin des commandes)"""
    from PIL import ImageChops, ImageStat
    w, h = vues[0][1].size
    z = (w // 10, h * 19 // 100, w * 9 // 10, h * 41 // 100)
    v = [im.crop(z).convert("L").resize((400, 110)) for _, im in vues]
    return [ImageStat.Stat(ImageChops.difference(a, b)).mean[0] > 0.15 for a, b in zip(v, v[1:])]


def figee(vues):
    """Durée du plus long arrêt de l'image, en secondes, et bouge-t-elle à la fin ?"""
    b, plus_long, debut = arrets(vues), 0.0, None
    for i, bouge in enumerate(b):
        if bouge:
            debut = None
        else:
            debut = vues[i][0] if debut is None else debut
            plus_long = max(plus_long, vues[i + 1][0] - debut)
    return round(plus_long, 1), any(b[-4:])


def planche(nom, vues, t0):
    """Bas gauche de l'écran sur chaque photo (barre et temps), avec les secondes écoulées depuis [t0]."""
    from PIL import ImageDraw, ImageFont
    w, h = vues[0][1].size
    haut = 0.80 if MODE != "telephone" else 0.72
    larg, police = 620, ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 18)
    l = [(t, im.crop((0, int(h * haut), int(w * 0.62), h))) for t, im in vues[:40]]
    k = round(l[0][1].height * larg / l[0][1].width)
    s = Image.new("RGB", (larg * 2 + 10, (k + 26) * ((len(l) + 1) // 2)))
    d = ImageDraw.Draw(s)
    for i, (t, im) in enumerate(l):
        x, y = (i % 2) * (larg + 10), (i // 2) * (k + 26)
        s.paste(im.resize((larg, k), Image.LANCZOS), (x, y + 24))
        d.text((x + 6, y + 2), f"{t - t0:+.1f} s", fill=(255, 220, 0), font=police)
    global n_shot
    n_shot += 1
    s.save(f"{OUT}/{MODE}_{n_shot:02d}_barre_{nom}.jpg", quality=70, optimize=True)
    print("capture", n_shot, "barre_" + nom, flush=True)


def essai_sauts(nom, saut_, attente, *suite, action=None, moteur="EXO", avant=None):
    """Film en lecture, puis cette suite d'appuis : un seul déplacement, de [saut_] secondes, [attente] secondes après le dernier."""
    p = ou(127)
    if avant:
        avant()
    sh("input keyevent 126")
    time.sleep(1.0)
    n, t = len(plages()), time.time()
    vues, dernier = filmer(action or (lambda: rafale(*suite)))
    neuves = plages()[n:]
    q = ou(127)
    ecoule = time.time() - t
    planche(slug(nom), vues, dernier)
    dit(f"{moteur}, {nom} : de {hms(p)} à {hms(q)} (saut de {saut_} s)", True, saut_ - 3 <= q - p <= saut_ + ecoule + 3)
    arret, bouge = figee(vues)
    dit(f"{moteur}, {nom} : image arrêtée {arret} s, puis elle repart", True, arret >= (attente or 0) - 0.6 and bouge)
    if attente is not None:
        # (VLC fait plusieurs demandes pour un même saut)
        delais = [round(d["heure"] - dernier, 1) for d in neuves]
        dit(f"{moteur}, {nom} : demandé au fournisseur {delais[:6]} s après le dernier appui (voulu {attente} s)", True,
            bool(delais) and attente - 0.45 <= min(delais) <= attente + 1.6 and (len(delais) <= 2 or moteur == "VLC"))
    else:
        dit(f"{moteur}, {nom} : rien demandé au fournisseur", 0, len(neuves))
    return q


def sur_la_barre():
    """Télécommande : sélectionne la barre de lecture depuis n'importe où dans les commandes."""
    for _ in range(6):
        s = selected()
        if s and s[0] == "Barre de lecture":
            return True
        y = s[1][1] if s else 0
        b = next((b for _, d, b, _ in nodes() if d == "Barre de lecture"), None)
        key("down" if b is None or y < b[1] else "up", wait=0.7)
    print("barre pas atteinte", flush=True)
    return False


def barre_tele(moteur):
    fiche_film("Edge of Tomorrow")
    lancer_lecture()
    time.sleep(3)
    p = ou(127)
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
        s = where("▲ depuis la barre")
        dit("▲ : retour aux boutons du milieu", True, bool(s) and s[0] in ("Lecture/Pause", "Avancer de 10 secondes", "Reculer de 10 secondes"))
        key("down", "down", wait=0.8)
        s = where("▼ sous la barre")
        dit("▼ : boutons du bas", True, bool(s) and s[0] != "Barre de lecture")
        key("up", wait=0.8)
        s = where("▲ depuis le bas")
        dit("▲ : la barre", "Barre de lecture", s and s[0])
        dit("▲ ▼ ne déplacent pas le film", p, bar()[0] if bar() else None)
    # Trois appuis au rythme de la vidéo de référence, puis touche maintenue
    essai_sauts("trois appuis sur la barre", 180, 2.0, ("right", 0.85), ("right", 0.85), ("right", 4.5), moteur=moteur, avant=sur_la_barre)
    # 2 s enfoncée : 1 appui et 32 répétitions, soit 33 minutes
    essai_sauts("touche maintenue 2 s", 33 * 60, 2.0, ("right", 4.5, 2.0), moteur=moteur, avant=sur_la_barre)
    if moteur == "EXO":
        essai_sauts("OK y va tout de suite", 120, 0.0, ("right", 0.4), ("right", 0.4), ("ok", 3.5), avant=sur_la_barre)
        essai_sauts("Retour annule", 0, None, ("right", 0.5), ("right", 0.5), ("back", 3.5), avant=sur_la_barre)
        s = where("après Retour")
        dit("Retour laisse la barre sélectionnée", "Barre de lecture", s and s[0])
        essai_sauts("aller et retour sur la barre", 0, None, ("right", 0.4), ("right", 0.4), ("left", 0.4), ("left", 4.0), avant=sur_la_barre)
        # En pause, un saut laisse en pause
        p = ou(127)
        sur_la_barre()
        vues, dernier = filmer(lambda: rafale(("left", 4.5)))
        dit("saut pendant une pause : l'image change une fois, puis plus rien", (True, False), (any(arrets(vues)), any(arrets(vues)[-3:])))
        dit("saut pendant une pause : une minute en arrière", p - 60, bar()[0] if bar() else None)
        # Boutons ronds : le saut choisi (10 s)
        key("up", wait=0.8)
        go("Reculer de 10 secondes", exact=True, steps=6)
        essai_sauts("trois appuis sur le bouton rond", -30, 2.0, ("ok", 0.85), ("ok", 0.85), ("ok", 4.5), avant=lambda: go("Reculer de 10 secondes", exact=True, steps=6))
    # Commandes quittées : les flèches font les mêmes sauts que les boutons
    ou(127)
    key("back", wait=1.5)
    essai_sauts("trois flèches, sans les commandes", 30, 2.0, ("right", 0.85), ("right", 0.85), ("right", 4.5), moteur=moteur)
    dit("plantage", False, crashed())


def barre_doigt(moteur):
    fiche_film("Edge of Tomorrow")
    lancer_lecture()
    time.sleep(3)
    ou(127)
    if moteur == "EXO":
        dit("durée du film", hms(LONG), hms(bar()[1]) if bar() else "?")
        shot("barre_au_doigt", 0)
    x, y = bouton_rond()
    essai_sauts("trois appuis sur le bouton rond", 30, 0.7, ((x, y), 0.45), ((x, y), 0.45), ((x, y), 3.5), moteur=moteur)
    w, h = size()
    d = (int(w * 0.86), int(h * 0.36))
    essai_sauts("deux doubles appuis à droite", 20, 0.7, (d, 0.08), (d, 0.45), (d, 0.08), (d, 3.5), moteur=moteur)
    # Glisser le long de la barre : le total suit le doigt, le film part dès qu'on lâche
    ou(127)
    _, _, x1, x2, y = bar()
    a, b = int(x1 + (x2 - x1) * 0.10), int(x1 + (x2 - x1) * 0.50)

    def glisser():
        sh(f"input swipe {a} {y} {b} {y} 3000", timeout=60)
        return time.time()

    p = bar()[0]
    essai_sauts("doigt sur la barre jusqu'au milieu", LONG // 2 - p, 0.0, action=glisser, moteur=moteur)
    ou(127)
    p = bar()[0]
    essai_sauts("appui sur la barre au quart", LONG // 4 - p, 0.0, ((int(x1 + (x2 - x1) * 0.25), y), 3.5), moteur=moteur)
    dit("plantage", False, crashed())


def essai_barre():
    global rond
    for moteur in ("EXO", "VLC"):
        # Commandes affichées 15 s : lire l'écran prend parfois plus de temps qu'elles ne restent
        relancer(moteur_vod=moteur.lower(), masquage_s=15, saut_s=10)
        rond = None
        (barre_tele if TV else barre_doigt)(moteur)
