# ======================= Texte du bouton principal d'une fiche série (à demander : PARTIE=bouton) =======================
#
# « Épisode suivant · S22 É1089 » doit pouvoir se lire jusqu'au bout, quelle que soit la taille du texte : un peu trop long, il
# rétrécit ; bien trop long, il défile quand le bouton est sélectionné (toujours, au doigt). Le bouton est photographié plusieurs
# fois de suite, puis chaque photo est lue par tesseract ; les planches (bouton_…) sont à regarder. Chargé par scenario.py.

# Série : (dernier épisode regardé en entier, bouton attendu)
BOUTONS = {
    "court": ((3, 4), "Épisode suivant · S3 É5"),
    "moyen": ((3, 11), "Épisode suivant · S3 É12"),
    "long": ((22, 1088), "Épisode suivant · S22 É1089"),
}
# Ce qu'on attend à chaque taille de texte (tablette et télé, puis téléphone) : « entier » ou « défile »
ATTENDU = {
    "court": (("entier", "entier", "défile"), ("entier", "entier", "entier")),
    "moyen": (("entier", "entier", "défile"), ("entier", "entier", "entier")),
    "long": (("défile", "défile", "défile"), ("entier", "entier", "défile")),
}
TAILLES = (1.0, 1.15, 1.3)


def deja_vus():
    """Écrit le dernier épisode regardé de chaque série d'essai (appli fermée)."""
    l = json.loads(urllib.request.urlopen("http://127.0.0.1:8080/player_api.php?username=essai&password=secret&action=get_series", timeout=20).read())
    ids = {k: next(s["series_id"] for s in l if f"Zz bouton {k}" in s["name"]) for k in BOUTONS}
    x = "".join(f'<string name="dernier_ep:series:x:{i}">{i * 1000 + BOUTONS[k][0][0] * 100 + BOUTONS[k][0][1]}|1</string>' for k, i in ids.items())
    open("/tmp/reprises.xml", "w").write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>{x}</map>\n")
    adb("push", "/tmp/reprises.xml", "/data/local/tmp/reprises.xml")
    sh("chmod 644 /data/local/tmp/reprises.xml")
    print(sh(f"run-as {PKG} cp /data/local/tmp/reprises.xml shared_prefs/reprises.xml 2>&1").strip(), flush=True)


def photos_bouton(texte, n=8):
    """Le bouton photographié [n] fois de suite : [(secondes, image du texte, image du bouton)]."""
    f = find(texte, True)
    if not f:
        dit("bouton affiché", texte, principal())
        return []
    x1, y1, x2, y2 = min(f, key=lambda b: (b[2] - b[0]) * (b[3] - b[1]))
    m = y2 - y1
    vues, t0 = [], time.time()
    for _ in range(n):
        t = time.time() - t0
        im = Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
        vues.append((t, im.crop((x1, y1, x2, y2)), im.crop((x1 - 3 * m, y1 - m, x2 + 2 * m, y2 + m))))
        time.sleep(0.15)
    return vues


def lu(im):
    """Texte qu'on peut lire sur cette image."""
    from PIL import ImageOps
    g = ImageOps.autocontrast(ImageOps.invert(im.convert("L")))
    g = ImageOps.expand(g.resize((im.width * 90 // im.height, 90), Image.LANCZOS), 30, fill=255)
    g.save("/tmp/ligne.png")
    r = subprocess.run(["tesseract", "/tmp/ligne.png", "-", "-l", "fra", "--psm", "7"], capture_output=True, text=True)
    return " ".join(r.stdout.split())


def planche_bouton(nom, vues):
    global n_shot
    from PIL import ImageDraw, ImageFont
    police = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 16)
    larg = 520
    h = round(vues[0][2].height * larg / vues[0][2].width)
    s = Image.new("RGB", (larg * 2 + 10, (h + 22) * ((len(vues) + 1) // 2)))
    d = ImageDraw.Draw(s)
    for n, (t, _, im) in enumerate(vues):
        x, y = (n % 2) * (larg + 10), (n // 2) * (h + 22)
        s.paste(im.resize((larg, h), Image.LANCZOS), (x, y + 20))
        d.text((x + 6, y), f"{t:.1f} s", fill=(255, 220, 0), font=police)
    n_shot += 1
    s.save(f"{OUT}/{MODE}_{n_shot:02d}_bouton_{nom}.jpg", quality=78, optimize=True)
    print("capture", n_shot, "bouton_" + nom, flush=True)


def comportement(cas, nom, texte, n=8):
    """« entier » : tout se lit et rien ne bouge ; « défile » : le début se lit, puis la fin ; sinon ce qui se passe."""
    from PIL import ImageChops, ImageStat
    vues = photos_bouton(texte, n)
    if not vues:
        return "absent"
    planche_bouton(nom, vues)
    lus = [lu(im) for _, im, _ in vues]
    fin = re.search(r"(\d+)$", texte).group(1)
    debut = [bool(re.match(r"\W*[ÉEé]?pisode", x)) for x in lus]
    bout = [bool(re.search(rf"\D{fin}\W*$", x)) for x in lus]
    gris = [im.convert("L") for _, im, _ in vues]
    bouge = max(ImageStat.Stat(ImageChops.difference(gris[0], g)).mean[0] for g in gris[1:]) > 2
    print("lu |", cas, "|", " / ".join(dict.fromkeys(lus)), "| bouge" if bouge else "| immobile", flush=True)
    if not bouge:
        return "entier" if debut[0] and bout[0] else "coupé"
    return "défile" if any(debut) and any(bout) else "bouge, sans montrer " + ("la fin" if any(debut) else "le début")


def film_bouton(nom, secs=9):
    """Télé : le bouton et ceux d'en dessous, filmés à la taille de l'écran."""
    global n_shot
    f = "/sdcard/bouton.mp4"
    sh(f"rm -f {f}; screenrecord --size 1920x1080 --bit-rate 16000000 --time-limit {secs} {f}", timeout=secs + 40)
    adb("pull", f, "/tmp/bouton.mp4")
    n_shot += 1
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", "/tmp/bouton.mp4", "-vf", "crop=520:300:0:640,fps=30", "-an", "-c:v", "libx264", "-crf", "14", "-pix_fmt", "yuv420p",
                    f"{OUT}/{MODE}_{n_shot:02d}_film_bouton_{nom}.mp4"], check=False)


def essai_bouton():
    fermer_appli()
    deja_vus()
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
        time.sleep(1)
    for k, (_, texte) in BOUTONS.items():
        ouvrir("Séries")
        loupe("Chercher dans Séries")
        chercher(f"zz bouton {k}")
        ouvrir_carte(f"Zz bouton {k}", wait=6)
        for i, taille in enumerate(TAILLES):
            sh(f"settings put system font_scale {taille}")
            time.sleep(5)  # l'écran est refait
            cas = f"{texte}, texte x{taille}"
            if TV:
                s = selected()
                dit(cas + " : sélectionné en arrivant", True, bool(s) and any(s[1][0] <= b[0] and b[2] <= s[1][2] and s[1][1] <= b[1] and b[3] <= s[1][3] for b in find(texte, True)))
            attendu = ATTENDU[k][1 if PHONE else 0][i]
            dit(cas, attendu, comportement(cas, f"{k}_{round(taille * 100)}", texte, 16 if attendu == "défile" else 8))  # un aller-retour entier
            if TV:  # une autre case sélectionnée : plus rien ne bouge
                key("down", wait=1)
                r = comportement(cas + ", pas sélectionné", f"{k}_{round(taille * 100)}_repos", texte, 5)
                dit(cas + ", pas sélectionné", "entier" if attendu == "entier" else "coupé", r)
                key("up", wait=1)
            if i == 1:
                shot(f"bouton_page_{k}", 0)
                if TV and THEME:
                    film_bouton(k)
        sh("settings put system font_scale 1.0")
        time.sleep(4)
        key("back", wait=2)
        fermer_recherche()
    # Le bouton lance toujours le bon épisode
    ouvrir("Séries")
    loupe("Chercher dans Séries")
    chercher("zz bouton long")
    ouvrir_carte("Zz bouton long", wait=6)
    choisir(BOUTONS["long"][1], exact=True, wait=9)
    if not TV:
        show_controls()
    else:
        key("down", wait=0.6)
    shot("bouton_lecture", 0)
    dit("épisode lancé", True, vu("Épisode 1089", essais=3))
    dit("plantage", False, crashed())
