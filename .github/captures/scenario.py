#!/usr/bin/env python3
"""Parcourt l'appli sur un appareil simulé et photographie chaque écran.

Utilisation : scenario.py tablette|tele|telephone
PARTIE (variable, facultative) : ne rejoue que ces morceaux, ex. « films,series » ou « reglages ».
Les images (JPEG réduites) vont dans $SORTIE ; elles sont ensuite recopiées dans le journal du workflow.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from io import BytesIO

from PIL import Image

MODE = sys.argv[1]
OUT = os.environ.get("SORTIE", "/tmp/captures")
PKG = "com.razhalpox.iptvtablette"
PARTS = [x for x in os.environ.get("PARTIE", "").replace(" ", "").split(",") if x]
# « theme9 », « theme10 »… : les mêmes morceaux dans ce thème (numéro : sa place dans ACCENTS, voir Theme.kt), choisi dans les réglages
THEMES = {"theme0": "Cyan", "theme6": "Cosmos", "theme7": "Azur", "theme8": "Miel", "theme9": "Noir violet", "theme10": "Noir bleu"}
THEME = next((x for x in PARTS if x in THEMES), None)
PARTS = [x for x in PARTS if x not in THEMES]
# « texte115 », « texte130 » : les mêmes morceaux avec l'écriture agrandie (même effet que « Taille du texte » dans l'appli)
TEXTE = next((x for x in PARTS if re.fullmatch(r"texte\d{3}", x)), "texte100")
PARTS = [x for x in PARTS if x != TEXTE]
os.makedirs(OUT, exist_ok=True)
n_shot = 0


def adb(*a, binary=False, timeout=60):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return b"" if binary else ""
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def sh(cmd, **k):
    return adb("shell", cmd, **k)


def shot(name, wait=1.2):
    global n_shot
    time.sleep(wait)
    raw = adb("exec-out", "screencap", "-p", binary=True)
    n_shot += 1
    try:
        im = Image.open(BytesIO(raw)).convert("RGB")
    except Exception as e:  # noqa: BLE001
        print("capture ratée :", name, type(e).__name__, flush=True)
        return
    w = {"tablette": 1500, "tele": 1280, "telephone": 560}[MODE]
    if im.width > im.height and MODE == "telephone":
        w = 1100
    im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)
    im.save(f"{OUT}/{MODE}_{n_shot:02d}_{name}.jpg", quality=62, optimize=True)
    print("capture", n_shot, name, flush=True)


def nodes():
    """Éléments affichés : (texte, description, (x1, y1, x2, y2), sélectionné à la télécommande)."""
    for k in range(4):
        said = sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml 2>&1", timeout=40)
        x = adb("exec-out", "cat", "/sdcard/u.xml", binary=True)
        if x.startswith(b"<?xml"):
            out = []
            for n in ET.fromstring(x).iter("node"):
                b = tuple(int(v) for v in re.findall(r"-?\d+", n.get("bounds", "")))
                # espaces insécables (« … », « ? ») : ramenés à des espaces simples pour la recherche
                t, d = (n.get(k, "").replace("\u00a0", " ") for k in ("text", "content-desc"))
                out.append((t, d, b, n.get("focused") == "true"))
            # Fenêtre système « … ne répond pas » (appareil simulé trop lent) : on la ferme et on relit l'écran
            close = [n for n in out if n[0] in ("Close app", "Wait")]
            if len(close) == 2:
                x1, y1, x2, y2 = close[0][2]
                sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(2)
                continue
            return out
        # L'outil d'Android qui lit l'écran a planté ou est resté bloqué : on l'arrête, sinon il refuse toutes les lectures suivantes
        if k == 0:
            print("écran illisible :", said.strip().replace("\n", " / ")[:300], flush=True)
        sh("pkill -9 -f '[c]ommands.uiautomator'")
        if k and "idle state" in said:
            break  # Android 9, champ de texte sélectionné : l'écran ne sera pas plus lisible au coup suivant
        time.sleep(1.5)
    return []


def find(label, exact=False):
    label = label.lower()
    ok = []
    for t, d, b, _ in nodes():
        for s in (t, d):
            s = s.lower()
            if s and (s == label if exact else label in s) and len(b) == 4 and b[2] > b[0] and b[3] > b[1]:
                ok.append(b)
                break
    return ok


def tap(label, exact=False, index=0, wait=1.0, required=True, long=False):
    for _ in range(3):
        f = find(label, exact)
        if len(f) > (index if index >= 0 else 0):
            x1, y1, x2, y2 = f[index]
            x, y = (x1 + x2) // 2, (y1 + y2) // 2
            sh(f"input swipe {x} {y} {x} {y} 900" if long else f"input tap {x} {y}")
            time.sleep(wait)
            return True
        time.sleep(1.2)
    if required:
        print("introuvable :", label, flush=True)
    return False


def wait_for(label, secs=60):
    t = time.time()
    while time.time() - t < secs:
        if find(label):
            return True
        time.sleep(1.5)
    print("pas apparu :", label, flush=True)
    return False


KEYS = dict(up=19, down=20, left=21, right=22, ok=23, back=4, menu=82, home=3, info=165, guide=172, chup=166, chdown=167)


def key(*names, wait=0.45):
    for k in names:
        sh(f"input keyevent {KEYS[k]}")
        time.sleep(wait)


# Petite télécommande simulée : une seule touche, OK (« Menu Pick » d'une vraie télécommande Bluetooth ou USB)
TELECOMMANDE = [0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01, 0x15, 0x00, 0x25, 0x01, 0x09, 0x41, 0x75, 0x01, 0x95, 0x01, 0x81, 0x02, 0x75, 0x07, 0x95, 0x01, 0x81, 0x03, 0xC0]
api = None


def ok_long(tenu=0.9):
    """Appui long sur OK, la touche restant vraiment enfoncée. (« input --longpress » la relâche trop tôt : il cachait un défaut.)"""
    global api
    premiere = api is None
    if premiere:
        api = int(sh("getprop ro.build.version.sdk").strip() or 34)
    if api < 30:
        adb("emu", "event", "send", "EV_KEY:232:1")
        time.sleep(tenu)
        adb("emu", "event", "send", "EV_KEY:232:0")
        return
    import json
    suite = [dict(id=1, command="register", name="Telecommande", vid=0x18D1, pid=0x0100, bus="bluetooth", descriptor=TELECOMMANDE),
             dict(id=1, command="delay", duration=2500), dict(id=1, command="report", report=[1]), dict(id=1, command="delay", duration=int(tenu * 1000)),
             dict(id=1, command="report", report=[0]), dict(id=1, command="delay", duration=400)]
    open("/tmp/ok.json", "w").write("\n".join(json.dumps(e) for e in suite))
    adb("push", "/tmp/ok.json", "/data/local/tmp/ok.json")
    r = sh("hid /data/local/tmp/ok.json 2>&1", timeout=30)
    if premiere:
        print("télécommande simulée :", r.strip()[:400] or "prête", flush=True)


def size():
    # Taille réelle de l'écran dans son orientation actuelle
    im = Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True)))
    return im.width, im.height


def scroll(frac=0.5, x=0.6, wait=0.9):
    w, h = size()
    sh(f"input swipe {int(w * x)} {int(h * (0.5 + frac / 2))} {int(w * x)} {int(h * (0.5 - frac / 2))} 450")
    time.sleep(wait)


def type_text(t):
    sh("input text '" + t.replace(" ", "%s") + "'")
    time.sleep(0.6)


def slug(t):
    t = t.lower()
    for x, y in (("é", "e"), ("è", "e"), ("ê", "e"), ("à", "a"), ("ô", "o"), ("ç", "c")):
        t = t.replace(x, y)
    return re.sub(r"[^a-z0-9]+", "_", t).strip("_")


def crashed():
    log = sh("logcat -d -b crash -t 200")
    if PKG in log:
        print("!!! PLANTAGE\n" + log[-6000:], flush=True)
        return True
    return False


def start():
    sh("settings put secure immersive_mode_confirmations confirmed")
    sh("settings put global window_animation_scale 0")
    sh(f"settings put system font_scale {int(TEXTE[5:]) / 100}")
    sh(f"am start -n {PKG}/.MainActivity")
    wait_for("Lunar", 40)
    time.sleep(3)


def choisir_theme():
    """Choisit le thème demandé dans Réglages → Apparence, comme l'utilisateur."""
    nom = THEMES[THEME]
    if MODE == "tele":
        rail("Réglages", wait=1.5)
        go("Apparence", exact=True, ok=True)
        key("right")
        shot("theme_avant", 1)
        go(nom, exact=True, ok=True)
        where("pastille du thème")
        shot("theme_choisi", 1)
    else:
        phone = MODE == "telephone"
        rubric("Réglages", phone, wait=1.5)
        f = find("Général", True)
        for _ in range(5):  # téléphone : les rubriques des réglages défilent en haut
            if find("Apparence", True) or not phone or not f:
                break
            w, y = size()[0], (f[0][1] + f[0][3]) // 2
            sh(f"input swipe {int(w * 0.85)} {y} {int(w * 0.3)} {y} 400")
            time.sleep(0.7)
        tap("Apparence", exact=True)
        shot("theme_avant", 1)
        for _ in range(4):
            if find(nom, True):
                break
            scroll(0.4)
        tap(nom, exact=True)
        shot("theme_choisi", 1)
    n = re.search(r'name="couleur_theme" value="(\d+)"', sh(f"run-as {PKG} cat shared_prefs/reglages.xml"))
    dit("thème enregistré", THEME, "theme" + (n.group(1) if n else "?"))
    # Rouverte, l'appli garde ce thème
    relance()
    if wait_for("Plus tard", 40):
        shot("theme_fenetre_maj", 1.5)
        go("Plus tard", exact=True, ok=True) if MODE == "tele" else tap("Plus tard", exact=True)
    wait_for("Top 10", 40)
    time.sleep(4)
    shot("theme_accueil", 1)


# ======================= Tablette et téléphone (tactile) =======================

def connect_touch():
    wait_for("Plus tard", 45)
    shot("fenetre_mise_a_jour", 2)
    tap("Plus tard", required=False)
    shot("ajout_playlist")
    tap("Adresse du serveur")
    shot("ajout_playlist_clavier", 2)
    type_text("10.0.2.2:8080")
    key("back")
    tap("Nom d'utilisateur")
    type_text("essai")
    key("back")
    tap("Mot de passe", exact=True)
    type_text("faux")
    key("back")
    tap("Se connecter")
    shot("identifiants_refuses", 3)
    tap("Mot de passe", exact=True)
    sh("input keyevent 123 67 67 67 67 67 67")
    type_text("secret")
    key("back")
    tap("Se connecter", wait=0.3)
    shot("connexion_en_cours", 0.1)
    wait_for("Trier maintenant", 90)
    shot("bilan_playlist", 2)
    tap("Trier maintenant")
    shot("tri_tv", 2)
    tap("Filtrer")
    type_text("FR")
    key("back")
    shot("tri_tv_filtre")
    tap("Garder uniquement")
    tap("Suivant")
    shot("tri_films", 1.5)
    tap("Suivant")
    tap("Terminé")
    wait_for("Top 10", 45)
    time.sleep(4)
    if THEME:
        choisir_theme()


def rubric(label, phone, wait=3):
    """Revient à l'écran principal si besoin, puis ouvre une rubrique du menu."""
    for _ in range(4):
        if find("Réglages", True) or find("Menu principal", True):
            break
        key("back", wait=1.5)
    if not phone and not find("Réglages", True):
        tap("Menu principal", exact=True)
    tap(label, exact=True, wait=wait)


def show_controls():
    """Lecteur : fait apparaître les commandes si elles sont masquées."""
    w, h = size()
    if not find("Infos techniques"):
        sh(f"input tap {w // 2} {int(h * 0.3)}")
        time.sleep(0.7)


def bar():
    """Barre de lecture : (position en s, durée en s, x de début, x de fin, y), ou None si elle n'est pas affichée."""
    def secs(tx):
        v = 0
        for q in tx.split(":"):
            v = v * 60 + int(q)
        return v

    ns = nodes()
    b = next((b for _, d, b, _ in ns if d == "Barre de lecture"), None)
    m = next((m for m in (re.fullmatch(r"([\d:]+) / ([\d:]+)", tx) for tx, _, _, _ in ns) if m), None)
    if b and m:
        return secs(m.group(1)), secs(m.group(2)), b[0], b[2], (b[1] + b[3]) // 2
    # Jusqu'à la version 112 (essais « migration », « replay_avant »…) : un temps de chaque côté de la barre
    t = [(b, tx) for tx, _, b, _ in ns if re.fullmatch(r"(\d+:)?\d?\d:\d\d", tx)]
    y = max((b[1] for b, _ in t), default=0)
    low = sorted((b, tx) for b, tx in t if abs(b[1] - y) < 40)
    if len(low) < 2:
        return None
    b1, b2 = low[0][0], low[-1][0]
    return secs(low[0][1]), secs(low[-1][1]), b1[2] + 42, b2[0] - 42, (b1[1] + b1[3]) // 2  # 42 : marges de la barre


def seek(frac):
    """Lecteur : appuie sur la barre de lecture à cet endroit (0 = début, 1 = fin)."""
    sh("input keyevent 127")  # en pause, les commandes restent affichées le temps de les lire
    time.sleep(1)
    show_controls()
    p = bar()
    if p is None:
        print("barre de lecture introuvable", flush=True)
    else:
        _, _, x1, x2, y = p
        sh(f"input tap {int(x1 + (x2 - x1) * frac)} {y}")
        time.sleep(0.8)
    sh("input keyevent 126")  # lecture


def seek_keys(margin):
    """Lecteur, à la télécommande : avance rapide (pas de 10 s) jusqu'à [margin] secondes de la fin."""
    sh("input keyevent 127")
    time.sleep(1)
    p = bar()
    if p is None:
        print("barre de lecture introuvable", flush=True)
    else:
        n = max(0, (p[1] - p[0] - margin) // 10)
        print(f"avance rapide : {n} appuis depuis {p[0]} s sur {p[1]} s", flush=True)
        while n > 0:
            k = min(n, 30)
            sh("input keyevent" + " 90" * k, timeout=120)
            n -= k
    time.sleep(1)
    sh("input keyevent 126")


def player_button(label, opened):
    """Lecteur : appuie sur un bouton des commandes, en recommençant si elles se sont masquées entre-temps."""
    for _ in range(4):
        show_controls()
        f = find(label, True)
        if f:
            x1, y1, x2, y2 = f[0]
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(1.5)
            if find(opened):
                return True
    print("bouton du lecteur sans effet :", label, flush=True)
    return False


def touch_accueil(phone):
    shot("accueil", 2)
    for i in range(3):
        scroll(0.75)
        shot(f"accueil_{i + 2}", 1.5)


def touch_tv(phone):
    # TV en direct
    rubric("TV" if phone else "TV en direct", phone)
    shot("tv_liste")
    tap("Affichage en vignettes")
    shot("tv_vignettes", 1.5)
    tap("Affichage en liste")
    tap("Une FHD", long=True)
    shot("menu_chaine")
    tap("Nouveau groupe avec")
    shot("nouveau_groupe", 1.5)
    type_text("Mes chaines")
    sh("input keyevent 66")
    shot("groupe_cree", 1.5)
    if phone:
        tap("Choisir la catégorie")
        shot("categories")
        key("back")
    # Lecteur en direct
    tap("Une FHD", wait=5)
    show_controls()
    shot("lecteur_direct", 0.3)
    player_button("Liste des chaînes", "Chaînes")
    shot("lecteur_liste_chaines", 0.5)
    key("back", wait=1)
    player_button("Guide TV", "Retour à la chaîne")
    shot("lecteur_guide", 1)
    w, h = size()
    sh(f"input swipe {int(w * 0.8)} {int(h * 0.8)} {int(w * 0.45)} {int(h * 0.8)} 500")
    shot("lecteur_guide_plus_tard", 1)
    key("back", wait=1.5)
    # Chaîne en panne : message et boutons
    rubric("TV" if phone else "TV en direct", phone, wait=2)
    for _ in range(4):
        if find("Neuf HD"):
            break
        scroll(0.35)
    if tap("Neuf HD", required=False):
        time.sleep(58)
        shot("lecteur_erreur", 0.3)
        tap("Réessayer", required=False, wait=2)
        shot("lecteur_reessayer", 0.3)


def touch_sport(phone):
    # Sport
    rubric("Sport", phone)
    shot("sport")
    tap("En direct (")
    shot("sport_direct")
    if tap("(+", required=False):
        shot("sport_choix_chaine", 1.5)
        key("back", wait=1)


def touch_films(phone):
    # Films
    rubric("Films", phone)
    shot("films", 1)
    w, h = size()
    sh(f"input tap {int(w * (0.18 if phone else 0.42))} {int(h * 0.42)}")
    time.sleep(5)
    shot("fiche_film", 1)
    scroll(0.6)
    shot("fiche_film_bas")
    scroll(-0.6)
    if tap("Films similaires", required=False, wait=6):
        shot("films_similaires")
        key("back", wait=2)
    tap("Lecture", exact=True, wait=7)
    show_controls()
    shot("lecteur_film", 0.3)
    player_button("Audio et sous-titres", "Désactivés")
    shot("pistes", 0.5)
    tap("Style des sous-titres", required=False)
    shot("style_sous_titres")
    key("back", wait=1)
    # Avance au quart du film puis retour : la fiche propose de reprendre
    seek(0.25)
    time.sleep(5)
    show_controls()
    shot("lecteur_film_plus_loin", 0.3)
    time.sleep(8)
    for _ in range(3):
        if find("Casting") or find("Bande-annonce"):
            break
        key("back", wait=2)
    shot("retour_fiche_film", 1)
    # Fin du film : retour automatique à la fiche
    if tap("Reprendre à", required=False, wait=7):
        shot("lecteur_reprise", 0.3)
        seek(0.985)
        time.sleep(4)
        shot("fin_du_film_bientot", 0.3)
        time.sleep(28)
        shot("fin_du_film", 0.3)
        if not (find("Casting") or find("Bande-annonce")):
            key("back", wait=2)


def touch_series(phone):
    # Séries
    rubric("Séries", phone)
    shot("series", 1)
    w, h = size()
    sh(f"input tap {int(w * (0.18 if phone else 0.42))} {int(h * 0.42)}")
    time.sleep(6)
    shot("fiche_serie", 1)
    tap("Saison 2", exact=True, required=False)
    scroll(0.6)
    shot("fiche_serie_saison_2")
    # (« Épisode 4 » tout court : sa coche porte aussi son nom)
    if tap("Épisode 4", exact=True, required=False, wait=8) or tap("4. ", required=False, wait=8):
        show_controls()
        shot("lecteur_episode", 0.3)
        seek(0.3)
        time.sleep(4)
        player_button("Épisodes", "Épisode 5")
        shot("panneau_episodes", 0.5)
        tap("Épisode 6", exact=True, required=False, wait=8)
        show_controls()
        shot("lecteur_episode_6", 0.3)
        # Fin de l'épisode : carte « Épisode suivant », compte à rebours, puis lancement
        seek(0.99)
        time.sleep(2.5)
        shot("episode_suivant", 0.2)
        time.sleep(16)
        show_controls()
        shot("episode_7", 0.3)
        for _ in range(3):  # quitter le lecteur (la fiche s'ouvre sur le dernier épisode regardé)
            if find("Épisode 7") and not find("Audio et sous-titres") and not find("Avancer de"):
                break
            key("back", wait=2.5)
        shot("retour_fiche_serie", 1)
    scroll(-0.8)
    scroll(-0.8)
    f = find("Casting")
    if f:
        x1, y1, x2, y2 = f[0]
        d = 170 if phone else 150
        sh(f"input tap {x1 + d // 2} {y2 + d}")
        time.sleep(6)
        shot("acteur")
        key("back", wait=2)


def touch_reprendre(phone):
    # Accueil : rangée « Reprendre la lecture »
    rubric("Accueil", phone)
    for _ in range(12):  # l'accueil est resté là où on l'avait laissé : retour en haut
        scroll(-0.55, wait=0.3)
    for _ in range(7):
        if find("Reprendre la lecture"):
            break
        scroll(0.45)
    shot("accueil_reprendre")
    if tap("Retirer", exact=True, required=False):
        shot("accueil_retirer", 1.5)
        key("back", wait=1)


def touch_recherche(phone):
    # Favoris, recherche
    rubric("Favoris", phone, wait=1.5)
    shot("favoris")
    rubric("Chercher" if phone else "Recherche", phone, wait=1.5)
    shot("recherche_vide")
    tap("Chaîne, film" if phone else "Chercher une")
    type_text("le")
    sh("input keyevent 66")
    shot("recherche_resultats", 2.5)


def touch_reglages(phone):
    # Réglages
    rubric("Réglages", phone, wait=1.5)
    shot("reglages_general")
    for s in ["Listes de lecture", "Guide TV (EPG)", "Apparence", "Lecteur", "Commandes", "Contrôle parental", "Paramètres avancés", "À propos"]:
        if phone:
            f = find("Général", True) or find("Lecteur", True) or find("Commandes", True) or find("Contrôle parental", True)
            for _ in range(5):
                if find(s, True):
                    break
                w, h = size()
                y = (f[0][1] + f[0][3]) // 2 if f else int(h * 0.13)
                sh(f"input swipe {int(w * 0.85)} {y} {int(w * 0.3)} {y} 400")
                time.sleep(0.7)
        tap(s, exact=True)
        shot("reglages_" + slug(s), 1)
        if s in ("Apparence", "Lecteur", "À propos"):
            for k in range(4 if s == "Lecteur" else 1):
                scroll(0.75)
                shot(f"reglages_{slug(s)}_bas{k + 1}")
        if s == "Contrôle parental":
            tap("Créer un code")
            shot("code_parental", 1.5)
            type_text("1234")
            sh("input keyevent 66")
            shot("parental_categories", 1.5)
    if not phone:
        # Les thèmes à deux couleurs sur l'accueil
        for th in ("Azur", "Miel"):
            tap("Apparence", exact=True)
            tap(th, exact=True)
            tap("Accueil", exact=True)
            shot("theme_" + th.lower(), 2.5)
            tap("Réglages", exact=True, index=-1)
        # Texte très grand : rien ne doit être coupé
        tap("Apparence", exact=True)
        tap("Très grande", exact=True)
        shot("tres_grand_reglages", 1)
        rubric("Films", phone)
        shot("tres_grand_films")
        w, h = size()
        sh(f"input tap {int(w * 0.42)} {int(h * 0.42)}")
        time.sleep(5)
        shot("tres_grand_fiche")


def touch_coupure(phone):
    # Réseau coupé pendant un film, puis rétabli : la lecture doit reprendre au même endroit (à demander : PARTIE=coupure)
    rubric("Films", phone)
    w, h = size()
    sh(f"input tap {int(w * (0.18 if phone else 0.42))} {int(h * 0.42)}")
    time.sleep(5)
    tap("Lecture", exact=True, wait=7)
    seek(0.3)
    time.sleep(6)
    show_controls()
    shot("coupure_avant", 0.3)
    sh("svc wifi disable; svc data disable")
    for k in range(12):
        time.sleep(11)
        shot(f"coupure_{k + 1}", 0)
        if k == 6:
            sh("svc wifi enable; svc data enable")
            print("réseau rétabli", flush=True)
    show_controls()
    shot("coupure_apres", 0.3)
    print("position après la coupure :", bar(), flush=True)


def touch_common(phone):
    if "coupure" in PARTS:
        touch_coupure(phone)
    for part in (touch_accueil, touch_tv, touch_sport, touch_films, touch_series, touch_reprendre, touch_recherche, touch_reglages):
        if not PARTS or part.__name__.removeprefix("touch_") in PARTS:
            part(phone)


# ======================= Boîtier TV (télécommande) =======================
# Rien que des touches, comme avec une vraie télécommande : un appui à l'écran ferait perdre la sélection.

def selected(ns=None):
    """Plus petit élément sélectionné : (texte, rectangle), ou None si on ne sait pas où est la télécommande."""
    f = [(t or d, b) for t, d, b, foc in (nodes() if ns is None else ns) if foc and len(b) == 4 and b[2] > b[0]]
    return min(f, key=lambda n: (n[1][2] - n[1][0]) * (n[1][3] - n[1][1])) if f else None


def where(tag):
    """Écrit dans le journal l'élément sélectionné à cet endroit du parcours."""
    s = selected()
    print(f"selection {tag} :", "AUCUNE" if s is None else (s[0][:70].replace("\n", " / ") or "(sans texte)", s[1]), flush=True)
    return s


def go(label, exact=False, index=0, steps=26, ok=False, wait=0.8, quiet=False):
    """Déplace la sélection avec les flèches jusqu'à l'élément voulu."""
    last, f, lab = None, None, label.lower()
    for _ in range(steps):
        ns = nodes()
        t = [b for tx, d, b, _ in ns if len(b) == 4 and b[2] > b[0] and b[3] > b[1]
             and any((v.lower() == lab if exact else lab in v.lower()) for v in (tx, d) if v)]
        f = selected(ns)
        if f is None or not t:
            # Écran illisible (Android 9, champ de texte sélectionné) : on continue dans le même sens, sinon on fait des allers-retours
            key(last[1] if last and not ns else "down")
            continue
        x1, y1, x2, y2 = f[1]
        b = t[index if -len(t) <= index < len(t) else 0]
        cx, cy = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
        if x1 - 6 <= cx <= x2 + 6 and y1 - 6 <= cy <= y2 + 6:
            if ok:
                key("ok")
                time.sleep(wait)
            return True
        dx = 0 if x1 <= cx <= x2 else cx - (x1 + x2) / 2
        dy = 0 if y1 <= cy <= y2 else cy - (y1 + y2) / 2
        order = ([("down" if dy > 0 else "up")] if dy else []) + ([("right" if dx > 0 else "left")] if dx else [])
        if last == (f[1], order[0]) and len(order) > 1:
            order.reverse()  # cette flèche ne menait nulle part : l'autre
        key(order[0])
        last = (f[1], order[0])
    if not quiet:
        print("pas atteint :", label, "| sélection :", f, flush=True)
    return False


def keyboard():
    """Le clavier est-il affiché ?"""
    return "mInputShown=true" in sh("dumpsys input_method")


def field(t):
    """Saisit un texte dans le champ sélectionné, puis referme le clavier s'il s'est ouvert."""
    type_text(t)
    if keyboard():
        key("back", wait=1)


def foreground():
    """Relance l'appli si on en est sorti (un « Retour » de trop sur l'accueil)."""
    if PKG not in sh("dumpsys window | grep mCurrentFocus"):
        print("appli relancée", flush=True)
        sh(f"am start -n {PKG}/.MainActivity")
        time.sleep(4)


def rail(label, wait=3):
    """Ouvre une rubrique du menu de gauche (Retour le fait revenir quand il est effacé)."""
    for _ in range(4):
        foreground()
        if find("Réglages", True) and find("Recherche", True):
            break
        key("back", wait=1.2)
    for _ in range(12):  # ◀ jusqu'au menu, puis ▲▼
        f = selected()
        if f and f[1][2] <= 260:
            break
        key("left")
    # « Films » est aussi le titre de la rubrique ouverte : c'est celui du menu qu'il faut viser
    i = next((k for k, b in enumerate(find(label, True)) if b[2] <= 260), 0)
    go(label, exact=True, ok=True, wait=wait, index=i)


def tele_connexion():
    if wait_for("Plus tard", 45):  # la vérification peut prendre un moment juste après l'allumage ; rien si c'est la dernière version
        shot("fenetre_mise_a_jour", 2)
        where("fenêtre de mise à jour")
        key("left")
        shot("fenetre_mise_a_jour_plus_tard", 0.6)
        where("après gauche")
        go("Plus tard", ok=True)
    # Ajout d'une playlist : type, nom, adresse, utilisateur, mot de passe, de haut en bas
    shot("ajout_playlist")
    where("ajout de playlist")
    key("down", "down")
    where("adresse")
    field("10.0.2.2:8080")
    shot("ajout_playlist_champ")
    key("down")
    print("clavier en arrivant sur le champ :", keyboard(), flush=True)
    key("ok")
    shot("ajout_playlist_clavier", 2.5)
    where("champ après OK")
    field("essai")
    key("down")
    where("mot de passe")
    field("faux")
    go("Se connecter", ok=True)
    shot("identifiants_refuses", 4)
    where("après refus")
    key("up", "up", "up")
    where("retour au mot de passe")
    sh("input keyevent 123 67 67 67 67 67 67")
    field("secret")
    go("Se connecter")
    shot("ajout_playlist_bouton")
    key("ok")
    shot("connexion_en_cours", 0.3)
    wait_for("Trier maintenant", 90)
    shot("bilan_playlist", 2)
    where("bilan")
    key("ok")
    shot("tri_tv", 2)
    print("clavier en arrivant sur le tri :", keyboard(), flush=True)
    where("tri")
    field("FR")
    shot("tri_tv_filtre")
    go("Garder uniquement ces résultats", exact=True)
    shot("tri_tv_boutons")
    key("ok")
    go("Suivant", ok=True, wait=2)
    where("tri des films")
    shot("tri_films")
    key("down", "right", "right")
    shot("tri_ligne")
    where("ligne du tri")
    go("Suivant", ok=True, wait=2)
    go("Terminé", ok=True, wait=2)
    wait_for("Top 10", 45)
    time.sleep(4)
    if THEME:
        choisir_theme()


def tele_accueil():
    # Accueil
    shot("accueil", 2)
    where("accueil")
    key("right")
    shot("accueil_bandeau")
    where("bandeau")
    key("right")
    key("ok")
    time.sleep(5)
    shot("fiche_depuis_bandeau")
    where("fiche depuis le bandeau")
    key("back")
    time.sleep(2.5)
    shot("accueil_retour", 0.3)
    where("retour du bandeau")
    key("down")
    shot("accueil_top10", 1.5)
    where("top 10")
    key("right", "ok")
    time.sleep(5)
    key("back")
    time.sleep(2.5)
    shot("accueil_top10_retour", 0.3)
    where("retour du top 10")
    key("down", "down")
    shot("accueil_rangees", 1.5)


def tele_tv():
    # TV en direct
    rail("TV en direct")
    shot("tv_categories", 1)
    where("catégories TV")
    key("right")
    shot("tv_liste")
    where("liste des chaînes")
    key("down", "down")
    ok_long()
    shot("menu_chaine", 1.5)
    where("menu de la chaîne")
    key("back", wait=1)
    where("après le menu")
    key("ok")
    time.sleep(7)
    shot("lecteur_direct", 0.3)
    key("down")
    shot("lecteur_direct_commandes")
    where("commandes du direct")
    key("back")
    key("ok")
    shot("lecteur_guide", 2)
    key("down", "right")
    shot("lecteur_guide_2")
    key("back", wait=1)
    key("left")
    shot("lecteur_liste", 1.5)
    where("liste dans le lecteur")
    key("down", "down", "ok")
    time.sleep(5)
    for _ in range(3):
        if find("Catégories") or find("Réglages", True):
            break
        key("back", wait=1.5)
    time.sleep(1)
    shot("tv_retour", 0.3)
    where("retour du lecteur (dernière chaîne regardée)")
    # Chaîne en panne : message et boutons
    if go("Neuf HD", steps=14, quiet=True):
        key("ok")
        time.sleep(56)
        shot("lecteur_erreur", 0.3)
        where("panneau d'erreur")
        for _ in range(3):
            if find("Catégories") or find("Réglages", True):
                break
            key("back", wait=1.5)


def tele_sport():
    # Sport
    rail("Sport")
    shot("sport", 1)
    where("sport")
    key("down", "right")
    shot("sport_tuile")
    where("tuile de sport")
    key("ok")
    shot("sport_choix", 2)
    where("choix de la chaîne")
    key("back", wait=1.5)
    if not find("Réglages", True):
        key("back", wait=1.5)


def tele_films():
    # Films
    rail("Films")
    shot("films", 1)
    where("films")
    key("right", "down")
    shot("films_affiche")
    where("affiche")
    key("ok")
    time.sleep(6)
    shot("fiche_film")
    where("fiche film")
    key("down")
    shot("fiche_film_bas")
    where("sous les boutons")
    key("down")
    shot("fiche_film_casting")
    key("back")
    time.sleep(2.5)
    shot("films_retour", 0.3)
    where("retour sur l'affiche")


def tele_series():
    # Séries
    rail("Séries")
    key("right", "down", "ok")
    time.sleep(7)
    shot("fiche_serie")
    where("fiche série")
    key("down", "down", "down")
    shot("fiche_serie_boutons_bas")
    where("bas de la colonne")
    go("S1", ok=True, wait=9)
    key("down")
    shot("lecteur_episode", 0.4)
    where("commandes de l'épisode")
    if go("Épisodes", exact=True, steps=12):
        key("ok")
        shot("panneau_episodes", 1.8)
        where("panneau des épisodes")
        key("up", "up")
        shot("panneau_episodes_saisons")
        where("saisons du panneau")
        key("back", wait=1)
        where("panneau refermé")
    key("down")
    if go("Audio et sous-titres", steps=12):
        key("ok")
        shot("pistes", 1.8)
        where("pistes")
        key("right", "down", "down", "down", "down", "down", "down", "down", "down")
        shot("pistes_2")
        where("pistes plus bas")
        if go("Style des sous-titres", steps=30, quiet=True):
            key("ok")
            shot("style_sous_titres", 1.5)
            where("style")
        key("back", wait=1)
    # Fin de l'épisode : la carte « Épisode suivant » s'affiche, puis l'épisode 2 démarre tout seul
    seek_keys(17)
    time.sleep(3.5)
    shot("episode_suivant", 0.2)
    where("carte de l'épisode suivant")
    time.sleep(12)
    key("down")
    shot("episode_enchaine", 0.4)
    sh("input keyevent" + " 90" * 14, timeout=60)  # assez loin pour être proposé dans « Reprendre la lecture »
    time.sleep(3)
    for _ in range(4):
        if find("Casting") or find("Séries similaires"):
            break
        key("back", wait=1.5)
    time.sleep(1.5)
    shot("retour_fiche_serie", 0.3)
    where("retour sur la fiche série")
    key("right")
    where("à droite des boutons")
    key("back", wait=2)


def tele_reprendre():
    # Accueil : rangée « Reprendre la lecture », puis appui long sur OK pour en retirer une vidéo
    rail("Accueil", wait=1.5)
    key("right")
    for _ in range(8):
        f = [b for t, _, b, _ in nodes() if t == "Reprendre la lecture"]
        s = selected()
        if f and s and 0 < s[1][1] - f[0][1] < 200:
            break
        key("down")
    shot("accueil_reprendre")
    where("rangée Reprendre")
    ok_long()
    shot("accueil_retirer", 1.5)
    where("fenêtre Retirer")
    key("ok")
    shot("accueil_retire", 1.5)
    where("après avoir retiré")


def tele_recherche():
    # Recherche
    rail("Recherche", wait=1.5)
    where("recherche")
    shot("recherche")
    key("ok")
    shot("recherche_clavier", 2.5)
    field("le")
    time.sleep(1.5)
    shot("recherche_resultats")
    key("down")
    where("premier résultat")
    # Favoris
    rail("Favoris", wait=1.5)
    shot("favoris")
    where("favoris")


def tele_reglages():
    # Réglages
    rail("Réglages", wait=1.5)
    where("réglages")
    for sec in ["Général", "Listes de lecture", "Guide TV (EPG)", "Apparence", "Lecteur", "Commandes", "Contrôle parental", "Paramètres avancés", "À propos"]:
        go(sec, exact=True, ok=True)
        key("right")
        n = slug(sec)
        shot("reglages_" + n, 1)
        where("réglages " + sec)
        key("down", "down", "down")
        shot("reglages_" + n + "_2")
        where("réglages " + sec + " plus bas")
        if sec == "Contrôle parental":
            if go("Créer un code", steps=6):
                key("ok")
                shot("code_parental", 1.5)
                where("code parental")
                key("back", wait=1)
        for _ in range(8):  # retour aux rubriques
            f = selected()
            if f and f[1][0] < 700:
                break
            key("left")


def tele():
    tele_connexion()
    for part in (tele_accueil, tele_tv, tele_sport, tele_films, tele_series, tele_reprendre, tele_recherche, tele_reglages):
        if not PARTS or part.__name__.removeprefix("tele_") in PARTS:
            part()


# ======================= Mise à jour de l'appli =======================

def relance():
    """Ferme complètement l'appli puis la rouvre."""
    sh(f"am force-stop {PKG}")
    time.sleep(1)
    sh(f"am start -n {PKG}/.MainActivity")


def maj_proposee(cas, secs=40):
    ok = wait_for("Nouvelle version", secs)
    print(f"MISE A JOUR | {cas} : {'proposée' if ok else 'NON PROPOSÉE'}", flush=True)
    shot("maj_" + slug(cas), 0.5)
    return ok


def maj():
    # À demander : PARTIE=maj. La version d'essai a un petit numéro : la dernière version publiée doit être proposée.
    maj_proposee("premier lancement")
    relance()
    maj_proposee("relancée tout de suite")
    # Appareil qui se réveille avant le Wi-Fi
    sh(f"pm clear {PKG}")
    sh("svc wifi disable; svc data disable")
    time.sleep(4)
    relance()
    time.sleep(25)
    shot("maj_sans_reseau", 0)
    sh("svc wifi enable; svc data enable")
    maj_proposee("réseau arrivé après l'ouverture", 100)
    # Ancien jeton GitHub périmé, resté enregistré par une vieille version
    sh(f"am force-stop {PKG}")
    sh(f"pm clear {PKG}")
    prefs = "<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\"?><map><string name=\\\"jeton_github\\\">ghp_perime</string></map>"
    sh(f"run-as {PKG} sh -c 'mkdir -p shared_prefs; echo \"{prefs}\" > shared_prefs/reglages.xml'")
    print("réglages préparés :", sh(f"run-as {PKG} cat shared_prefs/reglages.xml").strip(), flush=True)
    relance()
    if not maj_proposee("ancien jeton périmé"):
        return
    # Téléchargement jusqu'au bout (l'installation elle-même est refusée : la version d'essai n'a pas la même signature)
    if MODE == "tele":
        go("Installer", exact=True, ok=True, wait=2)
    else:
        tap("Installer", exact=True, wait=2)
    shot("maj_telechargement", 0)
    for _ in range(40):
        ici = sh("dumpsys activity activities | grep -m1 -i resumedactivity")
        if PKG + "/" not in ici or find("Prête à installer"):
            break
        time.sleep(3)
    print("MISE A JOUR | après le téléchargement :", ici.strip(), flush=True)
    shot("maj_installation", 1)


# ======================= Génériques de fin =======================
# À demander : PARTIE=fins. Deux séries d'essai (voir serveur.py) ; la vidéo dure 1420 s.

def dit(cas, attendu, vu):
    print(f"TEST | {'ok   ' if attendu == vu else 'ECART'} | {cas} : {vu}" + ("" if attendu == vu else f" (attendu : {attendu})"), flush=True)


def ecran():
    """Ce que le lecteur propose : « carte passer », « carte lire », « bouton », ou « rien »."""
    ns = [t for t, _, _, _ in nodes()]
    carte = any("Épisode suivant dans" in t for t in ns)
    passer = any("Passer le générique" in t for t in ns)
    return ("carte " + ("passer" if passer else "lire")) if carte else ("bouton" if passer else "rien")


def attendre(cas, attendu, secs=25):
    t, vu = time.time(), None
    while time.time() - t < secs:
        vu = ecran()
        if vu == attendu:
            break
        time.sleep(0.7)
    dit(cas, attendu, vu)
    return vu == attendu


def commandes():
    """Affiche les commandes du lecteur et renvoie (textes affichés, position en s)."""
    if MODE == "tele":
        key("down", wait=0.8)
    else:
        show_controls()
    ns = nodes()
    p = bar()
    return " | ".join(t for t, _, _, _ in ns if t), (p[0] if p else -1)


def episode_en_cours(cas, n, secs=25):
    t, vu = time.time(), ""
    while time.time() - t < secs:
        m = re.search(r"Épisode (\d+)", commandes()[0])
        vu = m.group(1) if m else ""
        if vu == str(n):
            break
        time.sleep(1)
    dit(cas, str(n), vu)
    if MODE == "tele":
        time.sleep(6)  # les commandes se masquent (un « Retour » de trop quitterait le lecteur)


def aller(sec):
    """Avance jusqu'à [sec] secondes, juste avant ce qu'on veut voir."""
    if MODE == "tele":
        seek_keys(1420 - sec)
        key("back", wait=0.6)  # commandes masquées : OK agit sur la proposition
    else:
        seek(sec / 1420)
        time.sleep(0.5)


def infos(cas, attendu):
    """Ligne « Génériques » des infos techniques."""
    if MODE == "tele":
        key("down", wait=0.6)
        go("Infos techniques", exact=True, steps=14, ok=True, wait=1.2)
    else:
        show_controls()
        tap("Infos techniques", exact=True, wait=1.2)
    t = " ".join(t for t, _, _, _ in nodes())
    m = re.search(r"Génériques : (.*?)(?:\n|$| {2})", t)
    dit(cas, True, bool(m and attendu in m.group(1)))
    print("       ", m.group(1)[:90] if m else "pas de ligne « Génériques »", flush=True)
    shot("infos_" + slug(cas), 0)
    if MODE == "tele":
        time.sleep(6)
    else:
        show_controls()
        tap("Infos techniques", exact=True, wait=0.5)


def valider(texte):
    """Accepte la proposition affichée."""
    if MODE == "tele":
        key("ok")
    else:
        tap(texte, wait=0.3)


def ouvrir_serie(nom, episode):
    phone = MODE == "telephone"
    if MODE == "tele":
        rail("Recherche", wait=1.5)
        if not find(nom):
            key("ok", wait=2)
            field("zz")
            time.sleep(1.5)
        go(nom, ok=True, wait=6)
        shot("fiche_" + slug(nom), 0)
        f = selected(nodes())
        if not f or f[1][0] < 500:  # série déjà vue : la sélection est tout de suite sur le premier épisode
            key("right")
        where("colonne de droite")
        go(episode, steps=30, ok=True, wait=9)
    else:
        rubric("Chercher" if phone else "Recherche", phone, wait=1.5)
        if not find(nom):
            tap("Chaîne, film" if phone else "Chercher une")
            type_text("zz")
            sh("input keyevent 66")
            time.sleep(2.5)
        tap(nom, wait=6)
        for _ in range(5):
            if find(episode):
                break
            scroll(0.5)
        tap(episode, wait=9)


def reglage(xml):
    """Change un réglage directement dans le fichier de l'appli (version d'essai), appli fermée."""
    key("home", wait=4)
    sh(f"am force-stop {PKG}")
    nom = re.search(r'name="(\w+)"', xml).group(1)
    f = "shared_prefs/reglages.xml"
    sh(f"run-as {PKG} sed -i '/name=\"{nom}\"/d' {f}")
    x = xml.replace("/", "\\/")
    sh(f"run-as {PKG} sed -i 's/<\\/map>/{x}<\\/map>/' {f}")
    print("réglage :", sh(f"run-as {PKG} grep {nom} {f}").strip()[-90:], flush=True)
    sh(f"am start -n {PKG}/.MainActivity")
    wait_for("Plus tard", 25)
    if MODE == "tele":
        go("Plus tard", ok=True, wait=2)
    else:
        tap("Plus tard", required=False, wait=2)


def fins():
    # 1. Fin connue de la première base : la carte propose de passer le générique, puis l'épisode 2 démarre seul
    ouvrir_serie("essai des fins", "Le commencement")
    infos("minutage S1E1", "début, fin")
    aller(1277)
    attendre("E1, avant le générique", "rien", 1)
    attendre("E1, générique de fin", "carte passer")
    shot("e1_generique", 0)
    time.sleep(9)
    episode_en_cours("E1, suite automatique", 2)
    # 2. Scène après le générique : un bouton, qui mène à la scène ; l'épisode va jusqu'au bout
    aller(1174)
    attendre("E2, générique suivi d'une scène", "bouton")
    shot("e2_bouton", 0)
    valider("Passer le générique")
    time.sleep(1.5)
    _, p = commandes()
    dit("E2, arrivée sur la scène", True, 1286 <= p <= 1312)
    shot("e2_scene", 0)
    aller(1396)
    attendre("E2, pendant la scène", "rien", 1)
    attendre("E2, toute fin de la scène", "carte lire")
    shot("e2_fin", 0)
    time.sleep(10)
    # 3. Fin connue de la seconde base seulement
    episode_en_cours("E2, suite automatique", 3)
    infos("minutage S1E3", "fin")
    aller(1294)
    attendre("E3, seconde base", "carte passer")
    shot("e3_seconde_base", 0)
    valider("Passer le générique")
    episode_en_cours("E3, on passe", 4)
    # 4. Vidéo à 25 images/s : générique attendu à 1371 s au lieu de 1430
    aller(1360)
    attendre("E4, avant le générique", "rien", 1)
    attendre("E4, vidéo plus rapide", "carte passer")
    shot("e4_25_images", 0)
    if MODE == "tele":
        key("back", wait=1)
    else:
        tap("Annuler", wait=1)
    attendre("E4, carte refusée", "rien", 3)
    # 5. Bouton « Épisode suivant » des commandes
    if MODE == "tele":
        key("down", wait=0.6)
        go("Épisode suivant", exact=True, steps=14, ok=True, wait=6)  # OK tout de suite, avant que les commandes se masquent
    else:
        pause()  # sinon les commandes se masquent (et l'épisode finit) avant l'appui, sur une tablette simulée un peu lente
        show_controls()
        shot("e4_bouton_suivant", 0)
        tap("Épisode suivant", exact=True, wait=6)
    episode_en_cours("E4, bouton des commandes", 5)
    # 6. Fin inconnue : la carte des 20 dernières secondes, comme avant
    infos("minutage S1E5", "inconnu")
    aller(1390)
    attendre("E5, fin inconnue", "rien", 1)
    attendre("E5, 20 dernières secondes", "carte lire")
    valider("Lire")
    episode_en_cours("E5, on passe", 6)
    # 7. Dernier épisode : le bouton ramène à la fiche, et la série est vue
    aller(1240)
    attendre("E6, dernier épisode", "bouton")
    shot("e6_bouton", 0)
    valider("Passer le générique")
    time.sleep(3)
    t = " | ".join(t for t, _, _, _ in nodes())
    dit("E6, retour à la fiche", True, ("essai des fins" in t or "La promesse" in t) and not find("Infos techniques"))
    dit("E6, plus rien à reprendre", False, "Reprendre" in t)
    shot("e6_fiche", 0)
    # 8. Vrais minutages : Demon Slayer, épisode 5 (réponse de TheIntroDB : générique à 1290 s puis aperçu) et 6 (IntroDB)
    ouvrir_serie("vraies fins", "Amis pour la vie")
    infos("réponse de TheIntroDB", "résumé, début, fin")
    aller(1277)
    attendre("vrai E5, générique puis aperçu", "carte passer")
    shot("vrai_e5", 0)
    valider("Passer le générique")
    episode_en_cours("vrai E5, on passe", 6)
    infos("vraie base IntroDB", "début, fin")
    aller(1277)
    attendre("vrai E6, générique de 1290 à 1380 s", "bouton")
    shot("vrai_e6", 0)
    key("back", "back", wait=2)
    # 9. « Épisode suivant automatique » désactivé : le bouton passe quand même à l'épisode suivant
    reglage('<boolean name="episode_suivant" value="false" />')
    ouvrir_serie("essai des fins", "Le commencement")
    aller(1277)
    attendre("E1, sans enchaînement automatique", "bouton")
    shot("e1_sans_enchainement", 0)
    valider("Passer le générique")
    episode_en_cours("E1 sans enchaînement, on passe", 2)
    # 10. Génériques « Automatique » : la scène bonus est atteinte sans rien toucher
    reglage('<boolean name="episode_suivant" value="true" />')
    reglage('<int name="passer_generique" value="1" />')
    ouvrir_serie("essai des fins", "La promesse")
    aller(1174)
    p = 0
    for _ in range(5):  # la télé simulée met parfois plusieurs secondes à repartir après un saut
        time.sleep(7)
        p = ou(126)
        if p >= 1286:
            break
    dit(f"E2, saut automatique ({p} s)", True, 1286 <= p <= 1325)
    shot("e2_automatique", 0)
    crashed()


# ======================= Sauts ◀ ▶ =======================
# À demander : PARTIE=sauts. Épisode sans minutage connu, en pause : la position ne change que par les sauts.

def pause():
    sh("input keyevent 127")
    time.sleep(1)


def ou(touche=127):
    """Position affichée par la barre (s). La touche (127 pause, 126 lecture) fait apparaître les commandes."""
    for _ in range(4):
        sh(f"input keyevent {touche}")
        time.sleep(0.6)
        p = bar()
        if p:
            return p[0]
    return -1


def saut(cas, avant, attendu, marge=2):
    time.sleep(1.5)
    p = ou()
    dit(f"{cas} ({avant} s -> {p} s)", True, abs(p - avant - attendu) <= marge)
    return p


def pastille():
    """Saut affiché par la pastille de la barre."""
    if MODE != "tele":
        show_controls()
    ns = nodes()
    for _, d, b, _ in ns:
        if "Choisir le saut" in d:
            return " ".join(t for t, _, c, _ in ns if t and b[1] - 30 < c[1] < b[3] + 30 and b[0] - 10 <= c[0] <= b[2] + 160 and re.fullmatch(r"\d+ (s|min)", t))
    return "introuvable"


def ouvrir_menu():
    if MODE == "tele":
        key("down", wait=0.9)
        go("Choisir le saut", steps=10, ok=True, wait=1.2)
    else:
        show_controls()
        tap("Choisir le saut", wait=0.8)


PAS = [5, 10, 15, 20, 25, 30, 40, 50] + [60 * m for m in range(1, 11)]


def en_mots(s):
    return f"{s} secondes" if s < 60 else "1 minute" if s == 60 else f"{s // 60} minutes"


def court(s):
    return f"{s} s" if s < 60 else f"{s // 60} min"


def choisir_saut(s):
    """Ouvre le menu des sauts et prend celui-ci."""
    global rond
    ouvrir_menu()
    if MODE == "tele":
        go(en_mots(s), exact=True, ok=True, wait=0.9)
    else:
        tap(en_mots(s), exact=True, wait=0.9)
    rond = None


def avancer(n, touche=127):
    """n appuis très rapprochés sur ▶ (ou sur le bouton rond). La touche (127 pause, 126 lecture) rappelle les commandes."""
    if MODE == "tele":
        sh("input keyevent" + " 22" * n)
        return
    x, y = bouton_rond()
    sh(f"input keyevent {touche}")
    time.sleep(0.5)
    sh("; ".join([f"input tap {x} {y}"] * n))


def bouton_rond():
    """Milieu du bouton « avancer », commandes affichées à coup sûr (la touche Lecture les rappelle)."""
    global rond
    if rond is None:
        for _ in range(4):
            show_controls()
            f = find("Avancer de")
            if f:
                x1, y1, x2, y2 = f[0]
                rond = (x1 + x2) // 2, (y1 + y2) // 2
                break
    return rond


rond = None


def espacer(n, touche=126):
    """n appuis sur ▶ séparés d'une demi-seconde : chacun déplace la vidéo pendant que le précédent se termine."""
    if MODE != "tele":
        x, y = bouton_rond()
        sh(f"input keyevent {touche}")  # commandes affichées
        time.sleep(0.5)
    for _ in range(n):
        sh("input keyevent 22" if MODE == "tele" else f"input tap {x} {y}")
        time.sleep(0.45)


def double_appui():
    """Double appui sur la droite de l'image, commandes masquées ou non."""
    w, h = size()
    x, y = int(w * 0.86), int(h * 0.36)
    sh(f"input tap {x} {y} & sleep 0.12; input tap {x} {y}; wait")


def maintenir(code, secs):
    """Garde une touche enfoncée : un appui, puis les répétitions qu'Android envoie (400 ms après, puis toutes les 50 ms)."""
    l = ["type= raw events", "count= 1", "speed= 1.0", "start data >>", f"DispatchKey(0,0,0,{code},0,0,0,0)", "UserWait(400)"]
    for k in range(1, int((secs - 0.4) / 0.05) + 1):
        l += [f"DispatchKey(0,0,0,{code},{k},0,0,0)", "UserWait(50)"]
    l.append(f"DispatchKey(0,0,1,{code},0,0,0,0)")
    with open("/tmp/touche.txt", "w") as f:
        f.write("\n".join(l) + "\n")
    adb("push", "/tmp/touche.txt", "/data/local/tmp/touche.txt")
    r = sh("monkey -f /data/local/tmp/touche.txt 1 2>&1", timeout=90)
    print("touche maintenue :", " | ".join(x for x in r.splitlines() if "vents injected" in x or "rror" in x)[:160], flush=True)
    return "injected" in r


def sauts():
    ouvrir_serie("essai des fins", "Amis pour la vie")
    pause()
    dit("pastille au départ", "10 s", pastille())
    shot("sauts_barre", 0)
    p = ou()
    avancer(1)
    p = saut("un appui de 10 s", p, 10)
    # Menu
    ouvrir_menu()
    shot("sauts_menu", 0)
    la = [d for _, d, _, _ in nodes()]
    dit("les dix-huit choix", [], [en_mots(s) for s in PAS if en_mots(s) not in la])
    if MODE == "tele":
        where("menu ouvert")
        key("down")
        where("en bas : 2 minutes")
        key("left")
        where("à gauche : 1 minute")
        shot("sauts_menu_1_min", 0)
        key("ok", wait=1)
    else:
        tap("1 minute", exact=True, wait=1)
    shot("sauts_1_min", 0)
    dit("pastille après le choix", "1 min", pastille())
    p = ou()
    avancer(3)
    p = saut("trois appuis rapprochés de 1 min", p, 180)
    if MODE == "tele":
        key("left")
    else:
        tap("Reculer de 1 minute", wait=0.3)
    p = saut("retour de 1 min", p, -60)
    # Menu refermé sans choisir
    if MODE == "tele":
        ouvrir_menu()
        key("back", wait=1)
        s = where("après Retour dans le menu")
        dit("Retour ferme le menu, pas le lecteur", True, bool(find("Infos techniques")) and not find("30 secondes", exact=True))
        # Barre de lecture sélectionnée : une minute par appui
        key("up", wait=0.8)
        where("au-dessus de la pastille")
        p = ou()
        key("right")
        p = saut("sur la barre de lecture, 1 min", p, 60)
        key("back", wait=1)
        pause()
    else:
        p = ou()
        double_appui()
        p = saut("double appui à droite, 1 min", p, 60)
    # 20 s, puis touche maintenue
    choisir_saut(20)
    dit("pastille", "20 s", pastille())
    p = ou()
    avancer(2)
    p = saut("deux appuis de 20 s", p, 40)
    if MODE == "tele":
        avant = p
        if maintenir(21, 2):
            time.sleep(1.5)
            p = ou()
            n = (avant - p) / 20
            dit(f"◀ maintenue 2 s : {n:.1f} sauts", True, 5 <= n <= 16)
    sh("input keyevent 126")
    time.sleep(1)
    p = ou(126)
    espacer(5)
    q = ou(126)
    dit(f"EXO en lecture, cinq appuis espacés de 20 s ({p} s -> {q} s)", True, 97 <= q - p <= 130)
    pause()
    # Même chose avec VLC
    if MODE == "tele":
        key("down", wait=0.9)
        go("EXO", exact=True, steps=12, ok=True, wait=12)
    else:
        show_controls()
        tap("EXO", exact=True, wait=12)
    pause()
    dit("moteur VLC", True, bool(find("VLC", exact=True)))
    if MODE == "tele":
        key("back", wait=1)  # quitte les commandes : les flèches servent aux sauts
    # En lecture : c'est là que VLC annonce encore l'ancienne position après un saut
    p = ou(126)
    time.sleep(2)
    p = ou(126)
    avancer(4, touche=126)
    q = ou(126)
    dit(f"VLC, quatre appuis rapprochés de 20 s ({p} s -> {q} s)", True, 78 <= q - p <= 100)
    time.sleep(4)
    r = ou(126)
    dit(f"VLC, la lecture continue de là ({q} s -> {r} s)", True, 1 <= r - q <= 25)
    if MODE != "tele":
        # Le geste doit viser le nouveau lecteur, et non celui qu'on vient de fermer
        p = ou(126)
        double_appui()
        time.sleep(1)
        q = ou(126)
        dit(f"VLC, double appui de 20 s après le changement de lecteur ({p} s -> {q} s)", True, 19 <= q - p <= 34)
    for k in range(3):
        p = ou(126)
        espacer(5)
        q = ou(126)
        dit(f"VLC en lecture, cinq appuis espacés de 20 s, essai {k + 1} ({p} s -> {q} s)", True, 97 <= q - p <= 130)
        time.sleep(2)
    p = ou(127)
    espacer(3, touche=127)
    time.sleep(1)
    q = ou(127)
    dit(f"VLC en pause, trois appuis espacés de 20 s ({p} s -> {q} s)", True, 58 <= q - p <= 62)
    sh("input keyevent 126")
    time.sleep(5)
    r = ou(126)
    dit(f"VLC repart de là ({q} s -> {r} s)", True, 1 <= r - q <= 20)
    shot("sauts_vlc", 0)
    key("home", wait=4)
    print("enregistré :", sh(f"run-as {PKG} grep saut_s shared_prefs/reglages.xml").strip(), flush=True)
    # Valeur inconnue : le choix juste au-dessus
    reglage('<int name="saut_s" value="35" />')
    reglages("Commandes")
    shot("sauts_reglages_commandes", 0)
    ouvrir_serie("essai des fins", "Amis pour la vie")
    pause()
    dit("réglage inconnu de 35 s", "40 s", pastille())
    crashed()


def choix():
    """Chaque saut proposé : la pastille l'affiche, ▶ avance d'autant, ◀ revient ; et un saut plus long que ce qui reste."""
    ouvrir_serie("essai des fins", "Amis pour la vie")
    pause()
    for s in (PAS if MODE != "tele" else [5, 15, 25, 50, 120, 300, 480, 600]):
        choisir_saut(s)
        dit(f"pastille {court(s)}", court(s), pastille())
        p = ou()
        avancer(1)
        p = saut(f"avancer de {court(s)}", p, s)
        if s in (5, 120, 600):
            shot(f"choix_{s}", 0)
        if MODE == "tele":
            key("left")
        else:
            tap("Reculer de " + en_mots(s), wait=0.3)
        saut(f"reculer de {court(s)}", p, -s)
    # 10 minutes, presque à la fin : on s'arrête 15 secondes avant, sans fermer l'épisode
    p = ou()
    avancer(1)
    p = saut("10 min", p, 600)
    avancer(1)
    p = saut("encore 10 min", p, 600)
    avancer(1)
    time.sleep(1.5)
    p = ou()
    shot("choix_fin", 0)
    dit("saut plus long que ce qui reste : 15 s avant la fin", 1405, p)
    if MODE == "tele":
        key("left", wait=1.5)
        p = ou()
        if maintenir(22, 1.5):
            time.sleep(1.5)
            dit(f"▶ maintenue depuis {p} s : pas plus loin que 15 s avant la fin", 1405, ou())
    avancer(1)
    time.sleep(1.5)
    dit("nouvel appui : jusqu'au bout", True, abs(ou() - 1419) <= 1)
    crashed()


NOUVEAUTES = {"confort", "chaines", "sauvegarde", "enreg", "multi", "demarrage", "ouverture", "vod", "historique", "replay", "image", "barre", "barre_vlc", "barre_generiques", "barre_replay", "barre_demo", "bouton", "saisons", "qualite", "qualite_demo"}
for _f in ("nouveautes.py", "vitesse.py", "ouverture.py", "memoire.py", "vod.py", "replay.py", "image.py", "barre.py", "bouton.py", "saisons.py", "qualite.py"):
    exec(compile(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), _f)).read(), _f, "exec"))

adb("wait-for-device")
start()
try:
    if "vitesse" in PARTS:
        essai_vitesse()
    elif "memoire" in PARTS:
        essai_memoire()
    elif PARTS == ["maj"]:
        maj()
    elif PARTS == ["migration"]:
        essai_migration()
    elif PARTS == ["replay_avant"]:
        essai_replay_avant()
    elif PARTS == ["image_avant"]:
        essai_image_avant()
    elif PARTS == ["barre_publiee"]:
        essai_barre_publiee()
    elif PARTS == ["saisons_avant"]:
        essai_saisons_avant()
    elif PARTS == ["installation"]:
        essai_installation()
    elif PARTS == ["champ"]:
        essai_champ()
    elif PARTS == ["lancements"]:
        essai_lancements()
    elif PARTS == ["message"]:
        essai_message()
    elif PARTS == ["reprise"]:
        essai_reprise()
    elif PARTS == ["appui"]:
        tele_connexion()
        essai_appui()
    elif PARTS and set(PARTS) <= NOUVEAUTES:
        (tele_connexion if MODE == "tele" else connect_touch)()
        for part in PARTS:
            globals()["essai_" + part]()
    elif PARTS and set(PARTS) <= {"fins", "sauts", "choix"}:
        (tele_connexion if MODE == "tele" else connect_touch)()
        if "sauts" in PARTS:
            sauts()
        if "choix" in PARTS:
            choix()
        if "fins" in PARTS:
            fins()
    elif MODE == "tele":
        tele()
    else:
        connect_touch()
        touch_common(MODE == "telephone")
except Exception:  # noqa: BLE001
    import traceback
    traceback.print_exc()
    shot("arret")
crashed()
