#!/usr/bin/env python3
"""Parcourt l'appli sur un appareil simulé et photographie chaque écran.

Utilisation : scenario.py tablette|tele|telephone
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
    for _ in range(4):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", timeout=40)
        x = adb("exec-out", "cat", "/sdcard/u.xml", binary=True)
        if x.startswith(b"<?xml"):
            out = []
            for n in ET.fromstring(x).iter("node"):
                b = tuple(int(v) for v in re.findall(r"-?\d+", n.get("bounds", "")))
                out.append((n.get("text", ""), n.get("content-desc", ""), b, n.get("focused") == "true"))
            return out
        time.sleep(1)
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


def crashed():
    log = sh("logcat -d -b crash -t 200")
    if PKG in log:
        print("!!! PLANTAGE\n" + log[-6000:], flush=True)
        return True
    return False


def start():
    sh("settings put secure immersive_mode_confirmations confirmed")
    sh("settings put global window_animation_scale 0")
    sh(f"am start -n {PKG}/.MainActivity")
    wait_for("Lunar", 40)
    time.sleep(3)


# ======================= Tablette et téléphone (tactile) =======================

def connect_touch():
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


def touch_common(phone):
    shot("accueil", 2)
    for i in range(3):
        scroll(0.75)
        shot(f"accueil_{i + 2}", 1.5)
    # TV en direct
    tap("TV" if phone else "TV en direct", exact=True)
    shot("tv_liste", 3)
    tap("Affichage en vignettes")
    shot("tv_vignettes", 1.5)
    tap("Affichage en liste")
    tap("Une FHD", long=True)
    shot("menu_chaine")
    tap("Nouveau groupe avec")
    shot("nouveau_groupe", 1.5)
    type_text("Mes chaines")
    key("back")
    tap("Créer", exact=True)
    if phone:
        tap("Choisir la catégorie")
        shot("categories")
        key("back")
    # Lecteur en direct
    tap("Une FHD", wait=4)
    shot("lecteur_direct", 1)
    tap("Liste des chaînes", required=False)
    shot("lecteur_liste_chaines", 1.5)
    key("back")
    w, h = size()
    if not find("Guide TV"):
        sh(f"input tap {w // 2} {h // 2}")
        time.sleep(0.8)
    tap("Guide TV", required=False)
    shot("lecteur_guide", 2)
    key("back", "back")
    time.sleep(1.5)
    if not find("Sport"):
        key("back")
    # Chaîne en panne
    scroll(0.4)
    if tap("Neuf HD", required=False) or tap("Huit HD", required=False):
        time.sleep(26)
        shot("lecteur_erreur", 0.5)
        key("back")
        time.sleep(1.5)
        if not find("Sport"):
            key("back")
    # Sport
    tap("Sport", exact=True, wait=3)
    shot("sport", 2)
    tap("En direct (")
    shot("sport_direct")
    tap("Lens", required=False)
    shot("sport_choix_chaine")
    key("back")
    time.sleep(1)
    if not find("Sport"):
        key("back")
    # Films
    tap("Films", exact=True, wait=3)
    shot("films", 2)
    w, h = size()
    sh(f"input tap {int(w * (0.18 if phone else 0.42))} {int(h * 0.42)}")
    time.sleep(5)
    shot("fiche_film", 1)
    scroll(0.6)
    shot("fiche_film_bas")
    scroll(-0.6)
    if tap("Films similaires", required=False, wait=6):
        shot("films_similaires")
        key("back")
    time.sleep(1.5)
    tap("Lecture", required=False, wait=6)
    w, h = size()
    if not find("Audio et sous-titres"):
        sh(f"input tap {w // 2} {int(h * 0.3)}")
        time.sleep(0.8)
    shot("lecteur_film", 0.3)
    tap("Audio et sous-titres", required=False)
    shot("pistes", 1.5)
    tap("Style des sous-titres", required=False)
    shot("style_sous_titres")
    key("back")
    time.sleep(0.8)
    key("back")
    time.sleep(1.5)
    if find("Audio et sous-titres"):
        key("back")
    shot("retour_fiche_film", 1.5)
    key("back")
    # Séries
    time.sleep(1)
    tap("Séries", exact=True, wait=3)
    shot("series", 2)
    w, h = size()
    sh(f"input tap {int(w * (0.18 if phone else 0.42))} {int(h * 0.42)}")
    time.sleep(6)
    shot("fiche_serie", 1)
    scroll(0.6)
    shot("fiche_serie_bas")
    scroll(-0.8)
    # Un acteur du casting
    f = find("Casting")
    if f:
        x1, y1, x2, y2 = f[0]
        d = 170 if phone else 150
        sh(f"input tap {x1 + d // 2} {y2 + d}")
        time.sleep(6)
        shot("acteur")
        key("back")
        time.sleep(2)
    tap("S1", required=False, wait=7)
    w, h = size()
    if not find("Épisodes"):
        sh(f"input tap {w // 2} {int(h * 0.3)}")
        time.sleep(0.8)
    shot("lecteur_episode", 0.3)
    tap("Épisodes", exact=True, required=False)
    shot("panneau_episodes", 1.5)
    key("back")
    time.sleep(1)
    key("back")
    time.sleep(1.5)
    if find("Épisodes") and not find("Casting"):
        key("back")
    shot("retour_fiche_serie", 1.5)
    key("back")
    time.sleep(1)
    # Favoris, recherche
    tap("Favoris", exact=True)
    shot("favoris_vide")
    tap("Chercher" if phone else "Recherche", exact=True)
    shot("recherche_vide")
    tap("Chercher une")
    type_text("le")
    sh("input keyevent 66")
    shot("recherche_resultats", 2.5)
    key("back")
    time.sleep(0.6)
    if not find("Réglages"):
        sh(f"am start -n {PKG}/.MainActivity")
    # Réglages
    tap("Réglages", exact=True, index=-1)
    shot("reglages_general", 1.5)
    for s in ["Listes de lecture", "Guide TV (EPG)", "Apparence", "Lecteur", "Commandes", "Contrôle parental", "Paramètres avancés", "À propos"]:
        if phone:
            f = find("Général") or find("Lecteur") or find("Apparence")
            for _ in range(4):
                if find(s, True):
                    break
                w, h = size()
                y = f[0][1] + 20 if f else int(h * 0.13)
                sh(f"input swipe {int(w * 0.85)} {y} {int(w * 0.25)} {y} 400")
                time.sleep(0.7)
        tap(s, exact=True)
        shot("reglages_" + re.sub(r"[^a-z]+", "_", s.lower().replace("é", "e").replace("à", "a").replace("ô", "o")).strip("_"), 1)
        if s in ("Apparence", "Lecteur", "À propos"):
            for k in range(3 if s == "Lecteur" else 1):
                scroll(0.75)
                shot(f"reglages_{s[:3].lower().replace('à', 'a')}_bas{k + 1}")
        if s == "Contrôle parental":
            tap("Créer un code")
            shot("code_parental", 1.5)
            type_text("1234")
            key("back")
            tap("Valider")
            shot("parental_categories", 1.5)
    if not phone:
        # Les thèmes à deux couleurs sur l'accueil
        for th in ("Azur", "Miel"):
            tap("Apparence", exact=True)
            tap(th, exact=True)
            tap("Accueil", exact=True)
            shot("theme_" + th.lower(), 2.5)
            tap("Réglages", exact=True, index=-1)


# ======================= Boîtier TV (télécommande) =======================

def tele():
    shot("fenetre_mise_a_jour", 2)
    key("left")
    shot("fenetre_mise_a_jour_plus_tard")
    key("ok")
    shot("ajout_playlist")
    tap("Adresse du serveur")
    type_text("10.0.2.2:8080")
    key("down")
    type_text("essai")
    key("down")
    type_text("secret")
    shot("ajout_playlist_rempli")
    for _ in range(4):
        key("down")
        f = [n for n in nodes() if n[3]]
        print("selection :", f[:1], flush=True)
    shot("ajout_playlist_bouton")
    tap("Se connecter")
    wait_for("Trier maintenant", 90)
    shot("bilan_playlist", 2)
    key("ok")
    shot("tri_tv", 2)
    type_text("FR")
    shot("tri_tv_filtre")
    key("up")
    shot("tri_tv_boutons")
    key("down", "down")
    shot("tri_tv_ligne")
    key("right", "right")
    shot("tri_tv_ligne_fleches")
    tap("Garder uniquement")
    tap("Suivant")
    tap("Suivant")
    tap("Terminé")
    wait_for("Top 10", 45)
    time.sleep(4)
    shot("accueil", 2)
    key("right")
    shot("accueil_bandeau")
    key("down")
    shot("accueil_top10", 1.5)
    key("down", "down")
    shot("accueil_rangees", 1.5)
    key("back")
    # TV en direct
    key("left", "left", "left")
    tap("TV en direct", exact=True)
    shot("tv_categories", 3)
    key("right")
    shot("tv_liste")
    key("down", "down")
    shot("tv_liste_2")
    sh("input keyevent --longpress 23")
    shot("menu_chaine", 1.5)
    key("back")
    key("ok")
    time.sleep(6)
    shot("lecteur_direct_1", 0.5)
    key("down")
    shot("lecteur_direct_commandes")
    key("back")
    key("ok")
    shot("lecteur_guide", 2)
    key("down", "right")
    shot("lecteur_guide_2")
    key("back")
    key("left")
    shot("lecteur_liste", 1.5)
    key("back")
    time.sleep(0.5)
    key("back")
    time.sleep(1.5)
    if not find("Sport"):
        key("back")
    key("back")
    # Sport
    tap("Sport", exact=True, wait=3)
    shot("sport", 2)
    key("right", "down")
    shot("sport_tuile")
    # Films
    tap("Films", exact=True, wait=3)
    shot("films", 2)
    key("right", "down")
    shot("films_affiche")
    key("ok")
    time.sleep(6)
    shot("fiche_film")
    key("down")
    shot("fiche_film_bas")
    key("down")
    shot("fiche_film_casting")
    key("back")
    time.sleep(1)
    key("back")
    # Séries
    tap("Séries", exact=True, wait=3)
    key("right", "down", "ok")
    time.sleep(7)
    shot("fiche_serie")
    key("left")
    shot("fiche_serie_gauche")
    key("down", "down", "down")
    shot("fiche_serie_gauche_bas")
    tap("S1", required=False, wait=8)
    key("down")
    shot("lecteur_episode", 0.4)
    tap("Épisodes", exact=True, required=False)
    shot("panneau_episodes", 1.5)
    key("up", "up")
    shot("panneau_episodes_saisons")
    key("back")
    tap("Audio et sous-titres", required=False)
    shot("pistes", 1.5)
    key("down", "down", "down")
    shot("pistes_2")
    key("back")
    time.sleep(0.6)
    key("back")
    time.sleep(1)
    key("back")
    time.sleep(1.5)
    shot("retour_fiche_serie", 1)
    key("back")
    time.sleep(1)
    key("back")
    # Recherche
    tap("Recherche", exact=True)
    shot("recherche")
    key("ok")
    shot("recherche_clavier", 2)
    key("back")
    type_text("le")
    shot("recherche_resultats", 2.5)
    # Réglages
    tap("Réglages", exact=True, index=-1)
    shot("reglages", 1.5)
    key("right")
    shot("reglages_interrupteur")
    key("down")
    shot("reglages_choix")
    for s in ["Apparence", "Lecteur", "Contrôle parental", "À propos"]:
        tap(s, exact=True)
        key("right")
        shot("reglages_" + s[:3].lower().replace("à", "a").replace("ô", "o"), 1)
        key("down", "down", "down")
        shot("reglages_" + s[:3].lower().replace("à", "a").replace("ô", "o") + "_2")


adb("wait-for-device")
start()
try:
    if MODE == "tele":
        tele()
    else:
        connect_touch()
        touch_common(MODE == "telephone")
except Exception:  # noqa: BLE001
    import traceback
    traceback.print_exc()
    shot("arret")
crashed()
