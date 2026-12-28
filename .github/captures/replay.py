# ======================= Replays : avancer et reculer dans une émission passée (PARTIE=replay) =======================
#
# Le faux fournisseur envoie les replays comme les vrais : d'un trait, à partir d'une minute entière, sans durée et sans
# reprise possible. La minute et la seconde sont écrites dans l'image (archive.py) : l'essai compare ce que la barre annonce
# et ce qui est vraiment à l'écran. Chargé par scenario.py.

MATCH = 90 * 60  # durée de l'émission d'essai


def hms(s):
    return "?" if s is None else f"{s // 60}:{s % 60:02d}"


def demandes():
    return json.loads(urllib.request.urlopen("http://127.0.0.1:8080/replays", timeout=20).read())


def lire_image():
    """Seconde de l'émission écrite dans l'image affichée, None si elle est illisible."""
    try:
        im = Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("L")
    except Exception:  # noqa: BLE001
        return None
    larg, haut = im.size
    w = min(larg, haut * 16 // 9)
    h = w * 9 // 16
    x0, y0, r = (larg - w) // 2, (haut - h) // 2, max(2, w // 120)

    def carre(i):
        x, y = x0 + (16 + i * 28 + 12) * w // 480, y0 + 92 * h // 270
        z = im.crop((x - r, y - r, x + r, y + r))
        p = list(z.getdata())
        return sum(p) / len(p)

    v = [carre(i) for i in range(16)]
    blanc, noir = min(v[0], v[15]), v[1]
    if blanc - noir < 40:
        return None
    bits = "".join("1" if x > (blanc + noir) / 2 else "0" for x in v[2:15])
    return int(bits[:7], 2) * 60 + int(bits[7:], 2)


def point(lecture=True):
    """Met en pause : position et durée affichées par la barre, et seconde écrite dans l'image. Puis relance, sauf si [lecture] est faux."""
    p = c = None
    for _ in range(4):
        sh("input keyevent 127")
        time.sleep(1.2)
        p, c = bar(), lire_image()
        if p and c is not None:
            break
        time.sleep(1)
    if lecture:
        sh("input keyevent 126")
    return (p[0] if p else None), (p[1] if p else None), c


def verifie(nom, de, a, lecture=True):
    """La barre et l'image sont-elles d'accord, entre ces deux secondes de l'émission ? Renvoie la position."""
    aff, _, img = point(lecture)
    bon = aff is not None and img is not None and de <= aff <= a and abs(aff - img) <= 3
    dit(f"{nom} : barre {hms(aff)}, image {hms(img)} (voulu {hms(de)} à {hms(a)})", True, bon)
    return aff if aff is not None else de


def aller_minute(minute, lecture=True):
    """Va à cette minute : au doigt sur la barre, ou avec ▶ ◀ à la télécommande (sauts d'une minute). Relance la lecture ensuite, sauf si [lecture] est faux."""
    if TV:
        sh("input keyevent 127")
        time.sleep(1)
        p = bar()
        n = round((minute * 60 - (p[0] if p else 0)) / 60)
        code = " 22" if n > 0 else " 21"
        n = abs(n)
        while n > 0:
            k = min(n, 60)  # d'un seul coup : l'appli additionne les appuis rapprochés
            sh("input keyevent" + code * k, timeout=120)
            n -= k
        time.sleep(0.8)
        if lecture:
            sh("input keyevent 126")
    elif lecture:
        seek(minute * 60 / MATCH)
    else:
        sh("input keyevent 127")
        time.sleep(1)
        b = bar()
        if b:
            sh(f"input tap {int(b[2] + 42 + (b[3] - b[2] - 84) * minute * 60 / MATCH)} {b[4]}")


def bouton_lecteur(nom, wait):
    """Appuie sur un bouton du lecteur pendant la lecture (les commandes se masquent toutes seules)."""
    sh("input keyevent 126")
    for _ in range(4):
        time.sleep(0.6)
        show_controls()
        if tap(nom, exact=True, wait=wait, required=False):
            return
    print("introuvable :", nom, flush=True)


def centre(nom):
    """Milieu d'un bouton du lecteur, pour appuyer dessus plusieurs fois de suite sans relire l'écran."""
    show_controls()
    x1, y1, x2, y2 = (find(nom, True) or [(0, 0, 2, 2)])[0]
    sh("input keyevent 126")  # rappelle les commandes : lire l'écran a pu prendre plus de temps qu'elles ne restent
    time.sleep(0.5)
    return (x1 + x2) // 2, (y1 + y2) // 2


def ouvrir_liste():
    ouvrir("TV en direct")
    if TV:
        key("right")
    choisir("Replay de la chaîne", exact=True, wait=4)
    if not vu("Match d'essai", True, essais=2):
        choisir("Hier", exact=True, wait=2)  # essai lancé un peu après minuit


def ouvrir_match(wait=9):
    choisir("Match d'essai", exact=True, wait=wait)


def fermer_replay():
    for _ in range(5):
        if vu("Match d'essai", True) or vu("Match en cours", True) and vu("Aujourd'hui", True):
            return
        key("back", wait=1.5)


def relancer(**reglages_):
    fermer_appli()
    regler(**reglages_)
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
        time.sleep(1)


def essai_replay():
    relancer(saut_s=60 if TV else 10)
    ouvrir_liste()
    shot("re_liste", 0)
    ouvrir_match()
    # Durée de l'émission, et non « --:-- »
    aff, duree, img = point()
    dit("durée affichée", hms(MATCH), hms(duree))
    dit(f"au début : barre {hms(aff)}, image {hms(img)}", True, aff is not None and img is not None and aff < 45 and abs(aff - img) <= 3)
    shot("re_debut", 0)

    # La demande de l'utilisateur : de la 1re à la 35e minute
    n = len(demandes())
    aller_minute(35)
    time.sleep(6)
    verifie("à la 35e minute", 34 * 60 + 25, 36 * 60)
    shot("re_35", 0)
    d = demandes()
    dit("une seule demande au serveur, à la bonne minute", (1, True), (len(d) - n, d[-1]["minute"] in (34, 35, 36)))
    dit("durée demandée : jusqu'à la fin de l'émission", 90 - d[-1]["minute"], d[-1]["duree"])

    if not TV:
        # Petits sauts, dans ce qui est déjà en mémoire : rien n'est redemandé
        time.sleep(22)
        n = len(demandes())
        p = verifie("un peu plus tard", 34 * 60 + 40, 37 * 60, lecture=False)
        tap("Avancer de 10 secondes", exact=True, wait=2)
        q = verifie("avancer de 10 s", p + 9, p + 12, lecture=False)
        tap("Reculer de 10 secondes", exact=True, wait=2)
        q = verifie("reculer de 10 s", q - 11, q - 9, lecture=False)
        tap("Reculer de 10 secondes", exact=True, wait=2)
        verifie("encore 10 s", q - 11, q - 9)
        dit("rien redemandé au serveur", 0, len(demandes()) - n)
        # Un petit saut juste après un grand : hors de la mémoire, et pourtant juste
        aller_minute(60)
        time.sleep(4)
        p = verifie("à la 60e minute", 59 * 60 + 25, 61 * 60, lecture=False)
        tap("Reculer de 10 secondes", exact=True, wait=6)
        q = verifie("reculer de 10 s tout de suite après", p - 12, p - 8, lecture=False)
        time.sleep(3)
        verifie("toujours en pause", q, q)
        # En pause, un grand saut laisse en pause
        aller_minute(20, lecture=False)
        time.sleep(6)
        p = verifie("saut pendant une pause", 19 * 60 + 25, 21 * 60, lecture=False)
        time.sleep(4)
        verifie("la pause est gardée", p, p)
    else:
        aller_minute(33)
        time.sleep(5)
        verifie("deux minutes en arrière", 32 * 60 + 25, 34 * 60)

    # Retour au début
    aller_minute(0) if not TV else sh("input keyevent 88")
    time.sleep(5)
    verifie("retour au début", 0, 30)

    # Passage que le fournisseur n'a pas : on reste où on en était
    aller_minute(25)
    time.sleep(6)
    p = verifie("à la 25e minute", 24 * 60 + 25, 26 * 60)
    fournisseur(replay_manque=50)
    aller_minute(55, lecture=False)
    shot("re_absent", 1)
    message = any(any("n'a pas ce passage" in x for x in textes()) for _ in range(5))
    time.sleep(3)
    verifie("passage absent : retour où on en était", p - 5, p + 15)
    print("passage absent, message lu à temps (3,5 s) :", message, "- sinon, voir la photo re_absent", flush=True)
    fournisseur(replay_manque=0)

    # Connexion coupée en route : reprise au même endroit
    fournisseur(replay_coupe=25)
    aller_minute(12)
    time.sleep(38)
    verifie("après une coupure", 11 * 60 + 50, 13 * 60 + 5)
    dit("pas de message d'erreur", False, vu("Réessayer", True))

    # Fournisseurs différents : une seule connexion à la fois ; reprise possible (« Range »)
    fournisseur(replay_unique=1)
    aller_minute(40)
    time.sleep(9)
    verifie("une seule connexion permise", 39 * 60 + 25, 41 * 60)
    fournisseur(replay_unique=0, replay_plage=1)
    aller_minute(47)
    time.sleep(6)
    verifie("serveur qui accepte les reprises", 46 * 60 + 25, 48 * 60)
    fournisseur(replay_plage=0)

    # Débit courant (6 fois la vitesse de lecture) : un petit saut hors de la mémoire ne fait pas attendre longtemps
    if not TV:
        fournisseur(replay_lent=60)
        aller_minute(30)
        time.sleep(5)
        p = verifie("débit courant", 29 * 60 + 25, 31 * 60, lecture=False)
        n = len(demandes())
        x, y = centre("Reculer de 10 secondes")
        for k in range(3):
            sh(f"input tap {x} {y}")
            time.sleep(0.5)  # assez espacés pour faire trois sauts
        time.sleep(7)
        verifie("débit courant : trois fois 10 s en arrière", p - 45, p - 25)
        dit("une seule demande pour les trois", [29], [d["minute"] for d in demandes()[n:]])
        # Un petit saut juste après un grand : la suite arrive, rien à redemander
        n = len(demandes())
        aller_minute(45)
        x, y = centre("Avancer de 10 secondes")
        sh(f"input tap {x} {y}")
        time.sleep(0.5)
        sh(f"input tap {x} {y}")
        time.sleep(5)
        verifie("débit courant : 20 s plus loin juste après un grand saut", 45 * 60 + 18, 45 * 60 + 35)
        dit("une seule demande là aussi", [45], [d["minute"] for d in demandes()[n:]])
    # Serveur à peine plus rapide que la lecture : on avance quand même
    fournisseur(replay_lent=12)
    aller_minute(70)
    time.sleep(8)
    p = verifie("serveur lent", 69 * 60 + 25, 71 * 60)
    if not TV:
        for k in range(2):
            bouton_lecteur("Avancer de 10 secondes", 9)
            p = verifie(f"serveur lent, avancer de 10 s ({k + 1})", p + 5, p + 95)
    fournisseur(replay_lent=0)

    # Fin de l'émission : retour à la liste
    aller_minute(89)
    time.sleep(5)
    verifie("dernière minute", 88 * 60 + 25, 90 * 60)
    fini = any(vu("Match d'essai", True) or time.sleep(6) for _ in range(14))
    dit("fin de l'émission : retour à la liste", True, bool(fini))

    # Serveur qui ne donne qu'une minute à la fois (comme une émission en cours) : la suite est demandée toute seule
    fournisseur(replay_morceau=1)
    ouvrir_match(wait=70)
    verifie("suite demandée toute seule", 55, 110)
    dit("pas de message d'erreur", False, vu("Réessayer", True))
    fournisseur(replay_morceau=0)
    fermer_replay()

    # Émission en cours, depuis le début, puis au-delà du direct
    if vu("Hier", True) and not vu("Match en cours", True):
        choisir("Aujourd'hui", exact=True, wait=2)
    choisir("Match en cours", exact=True, wait=2)
    choisir("Revoir depuis le début", exact=True, wait=9)
    verifie("émission en cours, depuis le début", 0, 45)
    aller_minute(12)
    time.sleep(6)
    verifie("émission en cours, à la 12e minute", 11 * 60 + 25, 13 * 60)
    shot("re_en_cours", 0)
    aller_minute(86)
    time.sleep(8)
    if TV:
        key("down", wait=1)
    else:
        show_controls()
    dit("après le direct : la chaîne reprend", True, vu("Chaîne suivante", True, essais=2))
    shot("re_direct", 0)
    dit("plantage", False, crashed())

    # Avec VLC
    relancer(moteur_vod="vlc", saut_s=60 if TV else 10)
    ouvrir_liste()
    ouvrir_match(wait=12)
    verifie("VLC, au début", 0, 60)
    aller_minute(35)
    time.sleep(8)
    p = verifie("VLC, à la 35e minute", 34 * 60 + 25, 36 * 60 + 10)
    shot("re_vlc", 0)
    if not TV:
        bouton_lecteur("Avancer de 10 secondes", 8)
        p = verifie("VLC, avancer de 10 s", p + 5, p + 95)
        bouton_lecteur("Reculer de 10 secondes", 8)
        verifie("VLC, reculer de 10 s", p - 95, p + 15)
    else:
        relancer(moteur_vod="exo", saut_s=10)
        ouvrir_liste()
        ouvrir_match(wait=40)
        n = len(demandes())
        p = verifie("sauts de 10 s, au départ", 15, 75, lecture=False)
        sh("input keyevent 22")
        time.sleep(2)
        q = verifie("▶ : 10 s plus loin", p + 9, p + 12, lecture=False)
        sh("input keyevent 21")
        time.sleep(2)
        verifie("◀ : 10 s en arrière", q - 11, q - 9)
        dit("rien redemandé au serveur", 0, len(demandes()) - n)
    dit("plantage", False, crashed())


def installer_publiee():
    """Remplace la version d'essai par celle qui est publiée."""
    api = "https://api.github.com/repos/RazHalpox/iptv-tablette/releases/latest"
    t = json.loads(urllib.request.urlopen(urllib.request.Request(api, headers={"User-Agent": "essais"}), timeout=30).read())["tag_name"]
    subprocess.run(["curl", "-sL", "-o", "/tmp/avant.apk", f"https://github.com/RazHalpox/iptv-tablette/releases/download/{t}/Nexora.apk"], check=True)
    adb("uninstall", PKG)
    print(t, adb("install", "-g", "/tmp/avant.apk", timeout=180).strip(), flush=True)
    start()


def essai_replay_avant():
    """Le même replay avec la version publiée : montre un défaut signalé."""
    installer_publiee()
    (tele_connexion if TV else connect_touch)()
    ouvrir_liste()
    ouvrir_match(wait=12)
    sh("input keyevent 127")
    time.sleep(1)
    print("AVANT, au début :", [x for x in textes() if re.search(r"\d:\d\d|--", x)], "image", hms(lire_image()), flush=True)
    shot("av_debut", 0)
    if TV:
        sh("input keyevent" + " 22" * 6)
    else:
        for _ in range(6):
            tap("Avancer de 10 secondes", exact=True, wait=0.1)
    time.sleep(5)
    sh("input keyevent 127")
    time.sleep(1)
    print("AVANT, après une minute d'avance :", [x for x in textes() if re.search(r"\d:\d\d|--", x)], "image", hms(lire_image()), flush=True)
    shot("av_apres", 0)
