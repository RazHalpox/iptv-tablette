# Essais des fonctions ajoutées avec les versions 105 et suivantes (chargé par scenario.py, qui fournit les outils).
# À demander : PARTIE=chaines, confort, sauvegarde, enreg, multi, demarrage ou migration (ou plusieurs, séparées par des virgules).
import http.server
import json
import threading
import urllib.request

PHONE = MODE == "telephone"
TV = MODE == "tele"


def vu(label, exact=False, essais=1):
    """L'élément est-il affiché ? [essais] : relit l'écran, la lecture manque parfois un écran qui bouge."""
    for k in range(essais):
        if find(label, exact):
            return True
        if k < essais - 1:
            time.sleep(1)
    return False


def textes():
    return [t.replace("\n", " ") for t, _, _, _ in nodes() if t]


def ouvrir(rubrique, wait=3):
    if TV:
        rail(rubrique, wait=wait)
    else:
        rubric({"TV en direct": "TV", "Recherche": "Chercher"}.get(rubrique, rubrique) if PHONE else rubrique, PHONE, wait=wait)


def choisir(label, exact=False, wait=1.2, steps=26, index=0):
    """Appuie sur un élément, au doigt ou à la télécommande."""
    return go(label, exact=exact, ok=True, wait=wait, steps=steps, index=index) if TV else tap(label, exact=exact, wait=wait, index=index)


def trouver(label):
    """Télécommande : va sur une ligne de la liste, plus haut ou plus bas."""
    for sens in ("up", "down"):
        for _ in range(8):
            if find(label):
                return go(label, steps=16)
            key(sens, sens, sens, wait=0.25)
    print("ligne introuvable :", label, flush=True)
    return False


def appui_long(label, wait=1.2):
    if TV:
        ok = trouver(label)
        ok_long()
        time.sleep(wait)
        return ok
    return tap(label, long=True, wait=wait)


def effacer(n=30):
    sh("input keyevent 123" + " 67" * n)


def ecrire(t):
    """Saisit dans le champ d'une fenêtre et valide avec la touche OK du clavier."""
    if TV:
        key("ok", wait=1.5)
    effacer()
    type_text(t)
    time.sleep(0.4)
    sh("input keyevent 66")
    time.sleep(1.2)


def fermer():
    """Ferme la fenêtre ouverte."""
    key("back", wait=1)


def reglages(rubrique):
    ouvrir("Réglages", wait=1.5)
    if PHONE:
        w, h = size()
        f = find("Réglages", True)
        y = f[0][3] + 60 if f else int(h * 0.13)
        # Les rubriques sont restées là où on les avait laissées : d'abord vers le début, puis vers la fin
        for k in range(12):
            if find(rubrique, True):
                break
            a, b = (0.25, 0.9) if k < 4 else (0.85, 0.25)
            sh(f"input swipe {int(w * a)} {y} {int(w * b)} {y} 300")
            time.sleep(0.6)
    choisir(rubrique, exact=True, wait=1.5)
    if TV:
        key("right")  # des rubriques à leur contenu


def descendre_a(label, n=12, exact=False):
    """Fait défiler les réglages jusqu'à cette ligne."""
    if TV:
        return go(label, exact=exact, steps=60)
    for _ in range(n):
        if find(label, exact):
            return True
        scroll(0.4)
    print("ligne introuvable :", label, flush=True)
    return False


def remonter(label, n=10):
    """Au doigt : revient vers le haut de la liste jusqu'à cet élément."""
    w, h = size()
    for _ in range(n):
        if find(label):
            return True
        # Départ au milieu de l'écran : en haut, ce sont les catégories, qui ne défilent pas
        sh(f"input swipe {int(w * 0.6)} {int(h * 0.42)} {int(w * 0.6)} {int(h * 0.85)} 250")
        time.sleep(0.6)
    return False


def bouton(label, wait=1.0):
    """Lecteur, au doigt : appuie sur un bouton des commandes (elles se masquent vite : plusieurs essais)."""
    for _ in range(5):
        show_controls()
        f = find(label, True)
        if f:
            x1, y1, x2, y2 = f[0]
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(wait)
            return True
    print("bouton introuvable :", label, flush=True)
    return False


def lancer(chaine, wait=8):
    """Ouvre une chaîne en direct dans le lecteur."""
    if TV:
        go(chaine, ok=True, wait=wait)
    else:
        tap(chaine, wait=wait)


def plus(label=None, wait=1.5):
    """Lecteur : ouvre « Plus de fonctions », puis une tuile."""
    if TV:
        key("down", wait=0.9)
        go("Plus de fonctions", steps=16, ok=True, wait=1.5)
        if label:
            go(label, steps=12, ok=True, wait=wait)
    else:
        player_button("Plus de fonctions", "Minuterie de veille")
        if label:
            tap(label, wait=wait)


def quitter_lecteur():
    for _ in range(5):
        if find("Réglages", True) or find("Menu principal", True) or find("Catégories") or find("Affichage en liste"):
            return
        key("back", wait=1.5)


def premier_plan():
    return PKG in sh("dumpsys window | grep mCurrentFocus")


# ======================= Chaînes et guide =======================

def essai_chaines():
    ouvrir("TV en direct")
    if TV:
        key("right")
    time.sleep(2)
    for _ in range(5):
        if vu("Retrouvé par le nom"):
            break
        (key("down", "down", "down") if TV else scroll(0.3))
    dit("guide retrouvé par le nom (Dix HD)", True, vu("Retrouvé par le nom"))
    shot("ch_guide_par_nom", 0)
    if not TV:
        remonter("Une FHD")
    # Renommer
    appui_long("Une FHD")
    shot("ch_menu", 0)
    dit("menu : enregistrer", True, vu("Enregistrer"))
    choisir("Options de la chaîne")
    shot("ch_options", 0)
    choisir("Renommer", exact=True)
    ecrire("Ma chaine a moi")
    dit("chaîne renommée", True, vu("Ma chaine a moi"))
    # Masquer
    appui_long("Deux FHD")
    choisir("Options de la chaîne")
    choisir("Masquer cette chaîne", wait=1.5)
    dit("chaîne masquée", False, vu("Deux FHD"))
    # Décaler le guide d'une chaîne
    def horaire(nom):
        ns = nodes()
        y = next((b[1] for t, _, b, _ in ns if nom in t), None)
        return next((t[:13] for t, _, b, _ in sorted(ns, key=lambda n: n[2][1]) if y is not None and y <= b[1] < y + 200 and re.match(r"\d\d:\d\d", t)), "?")
    avant = horaire("Cinq HD")
    appui_long("Cinq HD")
    choisir("Options de la chaîne")
    choisir("Décaler son guide TV")
    for _ in range(2):
        (key("right", "ok") if TV and _ == 0 else key("ok") if TV else tap("+", exact=True, wait=0.6))
    shot("ch_decalage", 0)
    dit("décalage affiché", True, vu("+ 1 h"))
    (fermer() if TV else tap("Fermer", exact=True))
    apres = horaire("Cinq HD")
    print("horaire avant / après :", avant, "/", apres, flush=True)
    # Guide d'une autre chaîne
    appui_long("Six FHD")
    choisir("Options de la chaîne")
    choisir("Guide d'une autre chaîne")
    ecrire("Dix")
    shot("ch_guide_emprunte", 0)
    choisir("Dix HD", wait=1.5)
    dit("guide emprunté", True, vu("Retrouvé par le nom", essais=2))
    shot("ch_liste", 0)
    if vu("Prendre le guide de"):
        fermer()
    # Verrou parental sur une seule chaîne
    appui_long("Arte FHD")
    choisir("Options de la chaîne")
    choisir("Verrouiller avec le code", wait=2)
    shot("ch_verrou", 0)
    ecrire("1234")
    time.sleep(1)
    dit("chaîne verrouillée", False, vu("Arte FHD"))
    # Tri et rangement de la catégorie
    def menu_categorie():
        if PHONE:
            tap("Choisir la catégorie")
            tap("GÉNÉRALISTES", long=True, index=-1)
        elif TV:
            key("left", "left", wait=0.6)
            go("GÉNÉRALISTES")
            ok_long()
            time.sleep(1.2)
        else:
            tap("GÉNÉRALISTES", long=True)
    if PHONE:
        tap("Choisir la catégorie")
        tap("GÉNÉRALISTES", index=-1, wait=1.5)
    else:
        choisir("GÉNÉRALISTES", wait=1.5) if not TV else (key("left", "left", wait=0.6), go("GÉNÉRALISTES", ok=True, wait=1.5))
    menu_categorie()
    shot("ch_menu_categorie", 0)
    choisir("Trier les chaînes")
    shot("ch_tri", 0)
    choisir("De A à Z", wait=2)
    noms = [t for t in textes() if t.startswith("FR - ") or t == "Ma chaine a moi"]
    print("ordre A-Z :", noms[:6], flush=True)
    dit("tri de A à Z", True, noms[:3] == sorted(noms[:3], key=str.lower) and len(noms) >= 3)
    menu_categorie()
    choisir("Organiser les chaînes", wait=2)
    shot("ch_organiser", 0)
    if not TV:
        tap("Tout en bas", exact=True, wait=1)
        tap("Terminé", exact=True, wait=1.5)
        apres = [t for t in textes() if t.startswith("FR - ") or t == "Ma chaine a moi"]
        print("mon ordre :", apres[:6], flush=True)
        dit("première chaîne envoyée tout en bas", True, bool(noms and apres) and noms[0] != apres[0])
    else:
        where("organiser")
        go("Terminé", ok=True, wait=1.5)
    # Noms nettoyés, chaînes masquées réaffichées, deuxième guide et décalage général
    reglages("Listes de lecture")
    descendre_a("Nettoyer les noms")
    choisir("Nettoyer les noms", wait=2)
    descendre_a("Chaînes masquées (1)")
    shot("ch_reglages_listes", 0)
    choisir("Chaînes masquées (1)")
    shot("ch_masquees", 0)
    choisir("Deux FHD")
    shot("ch_masquees_apres", 0.5)
    if vu("Chaînes masquées", True):
        fermer()
    reglages("Guide TV (EPG)")
    descendre_a("Deuxième guide TV")
    if TV:
        key("ok", wait=1.5)
        field("http://10.0.2.2:8080/guide2.xml")
    else:
        tap("Deuxième guide TV")
        type_text("http://10.0.2.2:8080/guide2.xml")
        key("back", wait=1)
    descendre_a("Enregistrer les sources")
    choisir("Enregistrer les sources", wait=6)
    descendre_a("Décaler tout le guide")
    shot("ch_reglages_guide", 0)
    ouvrir("TV en direct")
    if PHONE:
        tap("Choisir la catégorie")
        tap("SPORT", index=-1, wait=2)
    elif TV:
        go("SPORT", ok=True, wait=2)
        key("right")
    else:
        tap("SPORT", wait=2)
    for _ in range(5):
        if vu("Vu dans le deuxième guide"):
            break
        (key("down", "down", "down") if TV else scroll(0.3))
    dit("noms nettoyés", True, any(t == "Foot+ FHD" for t in textes()))
    dit("deuxième guide", True, vu("Vu dans le deuxième guide"))
    shot("ch_sport", 0)
    crashed()


# ======================= Lecteur et confort =======================

def essai_confort():
    # Commandes affichées plus longtemps : c'est un des nouveaux réglages, et l'appareil simulé est lent
    reglages("Lecteur")
    descendre_a("Masquer les commandes après")
    if TV:
        go("15 s", exact=True, ok=True)
    else:
        tap("15 s", exact=True)
    ouvrir("TV en direct")
    if TV:
        key("right")
    lancer("Une FHD")
    plus()
    shot("co_plus", 0)
    if TV:
        where("plus de fonctions")
    # Décalage du son
    choisir("Décalage du son")
    for k in range(3):
        if TV:
            key("right", "ok") if k == 0 else key("ok")
        else:
            tap("+", exact=True, wait=0.6)
    shot("co_decalage_son", 0)
    dit("décalage du son", True, vu("+ 150 ms"))
    (fermer() if TV else tap("Fermer", exact=True))
    time.sleep(3)
    # Formats 16:9 et 4:3
    if TV:
        go("Format de l'image", steps=16)
        for k in range(5):
            key("ok", wait=0)
            shot(f"co_format_{k + 1}", 0.4)
            time.sleep(1.5)
        key("back", wait=1)
    else:
        for k in range(5):
            bouton("Format de l'image", wait=0)
            shot(f"co_format_{k + 1}", 0.4)
    # Chaîne précédente
    if TV:
        key("chup", wait=9)
    else:
        bouton("Chaîne suivante", wait=9)
    plus()
    proposee = vu("Chaîne précédente")
    dit("chaîne précédente proposée", True, proposee)
    if proposee:
        choisir("Chaîne précédente", wait=6)
    else:
        fermer()
    if TV:
        key("down", wait=0.8)
    else:
        show_controls()
    dit("retour à la première chaîne", True, vu("Une FHD"))
    shot("co_chaine_precedente", 0)
    if TV:
        key("back", wait=1)
    # Image dans l'image
    if not TV or "android.software.picture_in_picture" in sh("pm list features"):
        plus("Image dans l'image", wait=4)
        ici = sh("dumpsys activity activities | grep -iE 'mode=pinned|windowingMode=2|pinned' | head -3")
        dit("petite fenêtre", True, "pinned" in ici)
        shot("co_petite_fenetre", 0)
        sh(f"am start -n {PKG}/.MainActivity")
        time.sleep(4)
        dit("retour en grand", False, "mode=pinned" in sh("dumpsys activity activities | grep -A3 'topResumedActivity\\|mResumedActivity' | head"))
        shot("co_petite_fenetre_retour", 0)
        # Touche Accueil, réglage actif
        quitter_lecteur()
        reglages("Général")
        descendre_a("Continuer dans une petite")
        choisir("Continuer dans une petite", wait=1)
        shot("co_reglages_general", 0)
        ouvrir("TV en direct")
        if TV:
            key("right")
        lancer("Une FHD")
        key("home", wait=4)
        dit("petite fenêtre avec Accueil", True, "pinned" in sh("dumpsys activity activities | grep -i pinned | head -3"))
        shot("co_accueil_petite_fenetre", 0)
        sh(f"am start -n {PKG}/.MainActivity")
        time.sleep(4)
    # Minuterie de veille (1 min, réservée à la version d'essai)
    plus("Minuterie de veille")
    shot("co_minuterie", 0)
    choisir("1 min", exact=True, wait=3)
    shot("co_minuterie_message", 0)
    dit("message de la dernière minute", True, vu("Minuterie : Lunar TV"))
    time.sleep(62)
    dit("minuterie : appli fermée", False, premier_plan())
    shot("co_minuterie_fin", 0)
    print("en arrière-plan :", sh(f"dumpsys activity processes | grep -c '{PKG}'").strip(), flush=True)
    sh(f"am start -n {PKG}/.MainActivity")
    wait_for("Plus tard", 25)
    choisir("Plus tard", wait=2)
    # Horloge permanente
    reglages("Lecteur")
    descendre_a("Horloge", exact=True)
    choisir("Horloge", exact=True)
    shot("co_reglages_lecteur", 0)
    ouvrir("TV en direct")
    if TV:
        key("right")
    lancer("Une FHD", wait=14)
    shot("co_horloge", 0)
    quitter_lecteur()
    # Dernières recherches
    ouvrir("Recherche", wait=1.5)
    if TV:
        key("ok", wait=2)
        field("le")
    else:
        tap("Chaîne, film" if PHONE else "Chercher une")
        type_text("le")
        sh("input keyevent 66")
    time.sleep(2.5)
    if not TV:
        w, h = size()
        f = find("Films (")
        if f:
            sh(f"input tap {int(w * 0.25)} {f[0][3] + 260}")
            time.sleep(5)
            key("back", wait=2)
            tap("Effacer", exact=True, wait=1)
            dit("dernières recherches", True, vu("Dernières recherches"))
            shot("co_recherches", 0)
    # Quitter en deux appuis
    if not TV:
        reglages("Général")
        descendre_a("Deux appuis sur Retour")
        choisir("Deux appuis sur Retour")
    ouvrir("Accueil", wait=2)
    if TV:
        key("left", "left", wait=0.5)
    key("back", wait=0.8)
    dit("premier Retour : message", True, vu("Appuie encore sur Retour"))
    shot("co_quitter", 0)
    dit("premier Retour : toujours là", True, premier_plan())
    time.sleep(3.5)
    key("back", wait=0.5)
    key("back", wait=2)
    dit("deuxième Retour : appli quittée", False, premier_plan())
    crashed()


# ======================= Sauvegarde =======================

def essai_sauvegarde():
    recu = {}

    class Boite(http.server.BaseHTTPRequestHandler):
        def do_POST(self):
            recu["chemin"] = self.path
            recu["corps"] = self.rfile.read(int(self.headers.get("Content-Length", 0)))
            self.send_response(200)
            self.send_header("Content-Length", "0")
            self.end_headers()

        def log_message(self, *a):
            pass

    adresses = sh("ip -o -4 addr | grep -v ' lo '")
    print("adresses de l'appareil :", " / ".join(re.findall(r"(\S+)\s+inet (\S+)", adresses) and [" ".join(x) for x in re.findall(r"(\S+)\s+inet (\S+)", adresses)]), flush=True)
    if "192.168." in adresses:
        sh("svc wifi disable")  # Android 9 simulé : son Wi-Fi est sur un autre réseau que l'ordinateur d'essai
        time.sleep(6)
    srv = http.server.HTTPServer(("0.0.0.0", 8977), Boite)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    # Un favori, pour vérifier qu'il voyage
    ouvrir("TV en direct")
    if TV:
        key("right")
    appui_long("Six FHD")
    choisir("Ajouter aux favoris")
    reglages("Général")
    descendre_a("Envoyer vers un autre")
    shot("sa_reglages", 0)
    choisir("Envoyer vers un autre")
    if TV:
        key("ok", wait=1)
    shot("sa_envoyer", 2.5)
    print("champ :", sh("dumpsys input_method | grep -m3 -E 'inputType=|mInputShown'").strip()[:200], flush=True)
    if TV:
        key("back", wait=1)
    ecrire("0021234")
    time.sleep(1)
    if not vu("C'est envoyé"):
        choisir("Envoyer", exact=True, wait=3)
    shot("sa_envoye", 0)
    dit("sauvegarde envoyée", True, vu("C'est envoyé"))
    srv.shutdown()
    srv.server_close()
    d = json.loads(recu.get("corps", b"{}") or b"{}")
    dit("chemin demandé", "/1234", recu.get("chemin"))
    dit("contenu", ["Lunar TV", True, 1], [d.get("application"), "playlists" in d.get("reglages", {}), len(d.get("reglages", {}).get("favoris", ["e", []])[1])])
    fermer()
    # La même, modifiée, renvoyée à l'appareil : thème Miel et un favori de plus
    d["reglages"]["favoris"][1].append("live:x:1001")
    d["reglages"]["taille_texte"] = ["i", 2]
    dit("les « vus » sont dans la sauvegarde", True, "vus" in d)
    d["vus"] = {"vus": ["e", ["movie:x:5001", "ep:7000101"]]}
    d["historique"] = {"historique": ["s", "1700000000000||movie:x:5001"]}
    descendre_a("Recevoir d'un autre")
    choisir("Recevoir d'un autre", wait=2)
    shot("sa_recevoir", 0)
    code = next((t for t in textes() if re.fullmatch(r"\d{3} \d{4}", t)), "")
    print("code affiché :", code, flush=True)
    dit("fin de l'adresse", "015", code[:3])
    adb("forward", "tcp:8978", "tcp:8977")

    def poster(pin):
        q = urllib.request.Request(f"http://127.0.0.1:8978/{pin}", data=json.dumps(d).encode(), method="POST")
        try:
            return urllib.request.urlopen(q, timeout=10).status
        except urllib.error.HTTPError as e:
            return e.code
        except Exception as e:  # noqa: BLE001
            return type(e).__name__
    dit("mauvais code refusé", 403, poster("0000" if code[4:] != "0000" else "1111"))
    dit("bon code accepté", 200, poster(code[4:]))
    time.sleep(2)
    shot("sa_confirmer", 0)
    dit("confirmation demandée", True, vu("Restaurer cette sauvegarde"))
    choisir("Restaurer", exact=True, wait=6)
    if vu("Plus tard"):
        choisir("Plus tard", wait=2)
    time.sleep(3)
    shot("sa_apres", 0)
    ouvrir("Favoris", wait=2)
    dit("favoris restaurés", [True, True], [vu("Une FHD"), vu("Six FHD")])
    dit("historique restauré", True, "1700000000000||movie:x:5001" in sh(f"run-as {PKG} cat shared_prefs/historique.xml"))
    dit("vus restaurés", ["ep:7000101", "movie:x:5001"], sorted(re.findall(r"<string>(.*?)</string>", sh(f"run-as {PKG} cat shared_prefs/vus.xml"))))
    shot("sa_favoris", 0)
    # Premier écran : bouton pour tout récupérer
    sh(f"am force-stop {PKG}")
    sh(f"pm clear {PKG}")
    time.sleep(4)  # relancée dans la même seconde, Android arrête la nouvelle en croyant finir d'arrêter l'ancienne : logo figé
    sh(f"am start -n {PKG}/.MainActivity")
    if not wait_for("Plus tard", 25) and not nodes():
        reste_sur_logo()
    choisir("Plus tard", wait=2)
    dit("bouton du premier écran", True, vu("Tout récupérer depuis un autre"))
    shot("sa_premier_ecran", 0)
    choisir("Tout récupérer depuis un autre", wait=2)
    code = next((t for t in textes() if re.fullmatch(r"\d{3} \d{4}", t)), "")
    dit("premier écran : reçue", 200, poster(code[4:]))
    time.sleep(2)
    choisir("Restaurer", exact=True, wait=8)
    if vu("Plus tard"):
        choisir("Plus tard", wait=2)
    dit("playlist récupérée sans rien taper", True, wait_for("Top 10", 60))
    shot("sa_premier_ecran_apres", 1)
    crashed()


# ======================= Enregistrements et rappels =======================

def fiches():
    """Listes enregistrées par l'appli : (enregistrements, rappels)."""
    x = sh(f"run-as {PKG} cat shared_prefs/enregistrements.xml")
    try:
        r = {e.get("name"): e.text for e in ET.fromstring(x[x.index("<map"):]).iter("string")}
    except (ValueError, ET.ParseError):
        return [], []
    return json.loads(r.get("liste") or "[]"), json.loads(r.get("rappels") or "[]")


def taille(f):
    """Taille d'un enregistrement. Android 11 cache ce dossier au terminal : on le lit alors au nom de l'appli."""
    for avec in ("", f"run-as {PKG} "):
        t = sh(f"{avec}stat -c %s '{f}' 2>/dev/null").strip()
        if t.isdigit():
            return int(t)
    return 0


def ecrire_fiches(liste, rappels):
    """Remplace les listes de l'appli (fermée)."""
    from xml.sax.saxutils import escape
    x = "<?xml version='1.0' encoding='utf-8'?>\n<map>" + "".join(
        f'<string name="{n}">{escape(json.dumps(v))}</string>' for n, v in (("liste", liste), ("rappels", rappels))) + "</map>"
    open("/tmp/fiches.xml", "w").write(x)
    adb("push", "/tmp/fiches.xml", "/data/local/tmp/fiches.xml")
    sh("chmod 644 /data/local/tmp/fiches.xml")
    sh(f"run-as {PKG} cp /data/local/tmp/fiches.xml shared_prefs/enregistrements.xml")


def examiner(cas, r, mini):
    """Récupère un fichier enregistré et le fait décoder entièrement par ffmpeg."""
    if os.path.exists("/tmp/rec.ts"):
        os.remove("/tmp/rec.ts")
    adb("pull", r["fichier"], "/tmp/rec.ts", timeout=120)
    if not os.path.exists("/tmp/rec.ts"):
        x = adb("exec-out", f"run-as {PKG} cat '{r['fichier']}'", binary=True, timeout=120)
        if len(x) > 100_000:
            open("/tmp/rec.ts", "wb").write(x)
    if not os.path.exists("/tmp/rec.ts"):
        dit(cas + " : fichier", "présent", "absent")
        return
    p = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration,size:stream=codec_type", "-of", "json", "/tmp/rec.ts"], capture_output=True, text=True)
    i = json.loads(p.stdout or "{}")
    q = subprocess.run(["ffmpeg", "-v", "error", "-i", "/tmp/rec.ts", "-f", "null", "-"], capture_output=True, text=True)
    err = [l for l in q.stderr.splitlines() if l.strip()]
    n = subprocess.run("ffprobe -v error -count_packets -select_streams v:0 -show_entries stream=nb_read_packets -of csv=p=0 /tmp/rec.ts", shell=True, capture_output=True, text=True).stdout.strip().split("\n")[0]
    s = int(n or 0) / 25
    print(f"fichier {cas} : {i.get('format')} pistes={[x['codec_type'] for x in i.get('streams', [])]} images={n} ({s:.0f} s), erreurs de décodage : {len(err)}", err[:4], flush=True)
    dit(f"{cas} : au moins {mini} s d'image et de son", True, s >= mini and {"video", "audio"} <= {x["codec_type"] for x in i.get("streams", [])})
    os.remove("/tmp/rec.ts")


def essai_enreg():
    ouvrir("TV en direct")
    if TV:
        key("right")
    lancer("Une FHD")
    # Autorisation des notifications accordée d'avance : sa fenêtre est celle d'Android
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    plus("Enregistrer", wait=1.5)
    shot("en_choix", 0)
    choisir("30 min", exact=True, wait=2.5)
    shot("en_lance", 0)
    time.sleep(14)
    if TV:
        key("down", wait=0.8)
    else:
        show_controls()
    dit("REC affiché", True, vu("REC", True))
    shot("en_rec", 0)
    if TV:
        key("back", wait=1)
    l, _ = fiches()
    print("fiche :", {k: v for k, v in (l[0] if l else {}).items() if k != "url"}, flush=True)
    dit("en cours", "RUNNING", l[0]["etat"] if l else None)
    quitter_lecteur()
    ouvrir("TV en direct")
    if PHONE:
        tap("Choisir la catégorie")
    choisir("Enregistrements", exact=True, wait=2)
    if TV:
        key("right")
    shot("en_liste_en_cours", 0)
    dit("liste : en cours", True, vu("En cours", True) and vu("Mo"))
    # Processus tué pendant l'enregistrement : il doit reprendre tout seul, dans le même fichier
    a = l[0]["fichier"]
    t0 = taille(a)
    sh(f"run-as {PKG} kill -9 $(pidof {PKG})")
    time.sleep(3)
    t1 = taille(a)
    for _ in range(12):
        time.sleep(5)
        t2 = taille(a)
        if t2 > t1 + 500_000:
            break
    print(f"appli tuée : {t0} -> {t1} -> {t2} octets", flush=True)
    if t0:
        dit("appli tuée : l'enregistrement reprend", True, t2 > t1 + 500_000)
    else:  # Android 11 : fichier illisible depuis le terminal, on regarde si le service d'enregistrement est reparti
        s = sh(f"dumpsys activity services {PKG}/.RecordingService | grep -E 'ServiceRecord|isForeground|app=' | head -4").strip().replace("\n", " / ")
        print("service après l'arrêt forcé :", s[:300], "| processus :", sh(f"pidof {PKG}").strip(), flush=True)
        dit("appli tuée : le service d'enregistrement repart", True, "isForeground=true" in s)
    sh(f"am start -n {PKG}/.MainActivity")
    wait_for("Plus tard", 25)
    choisir("Plus tard", wait=2)
    ouvrir("TV en direct")
    if TV:
        key("right")
    if not vu("En cours", True):
        if PHONE:
            tap("Choisir la catégorie")
        choisir("Enregistrements", exact=True, wait=2)
        if TV:
            key("right")
    if TV:
        go("Arrêter l'enregistrement", ok=True, wait=4)
    else:
        tap("Arrêter l'enregistrement", wait=4)
    l, _ = fiches()
    dit("arrêté à la main", "DONE", l[0]["etat"])
    shot("en_liste_termines", 0)
    examiner("direct", l[0], 40)
    # Lecture de l'enregistrement
    if TV:
        key("up", "up", "left", wait=0.5)
        go(l[0]["titre"], ok=True, wait=7)
    else:
        tap(l[0]["titre"][:18], wait=7)
        show_controls()
    if TV:
        key("down", wait=0.8)
    shot("en_lecture", 0)
    sh("input keyevent 127")  # en pause, les commandes restent affichées le temps de les lire
    time.sleep(0.8)
    p = bar()
    # (durée non vérifiée ici : après la coupure, le faux fournisseur reprend son horloge à zéro)
    dit("lecture de l'enregistrement", True, bool(p) and p[0] >= 3)
    print("barre :", p, flush=True)
    quitter_lecteur()
    # Enregistrements prévus et rappel, appli en arrière-plan : HLS, HLS chiffré, connexion coupée toutes les 20 s
    base = dict(l[0], fichier="", taille=0, commence=0, termine=0, note="", rep="NEVER", etat="PLANNED")
    key("home", wait=3)
    sh(f"am force-stop {PKG}")
    now = int(float(sh("date +%s").strip())) * 1000
    ecrire_fiches(
        [dict(base, id="hls", sid="1010", ch="live:x:1010", nom="Onze HD", titre="Essai HLS", debut=now + 40_000, fin=now + 100_000),
         dict(base, id="aes", sid="1011", ch="live:x:1011", nom="Treize Rue HD", titre="Essai chiffré", debut=now + 40_000, fin=now + 100_000, rep="DAILY"),
         dict(base, id="cut", sid="1012", ch="live:x:1012", nom="Quatorze 4K", titre="Essai coupures", debut=now + 40_000, fin=now + 100_000),
         dict(base, id="non", sid="1008", ch="live:x:1008", nom="Neuf HD", titre="Chaîne en panne", debut=now + 40_000, fin=now + 100_000)],
        [dict(id="rap", pl=base["pl"], ch="live:x:1005", nom="Six FHD", logo="", titre="Le grand rappel", debut=now + 130_000, fin=now + 3_600_000)])
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(8)
    print("alarmes :", sh(f"dumpsys alarm | grep -A2 '{PKG}' | grep -iE 'tag=|type=' | head -12").strip(), flush=True)
    key("home", wait=1)
    shot("en_arriere_plan", 40)
    print("notifications :", sh(f"dumpsys notification --noredact | grep -E 'android.title|android.text' | grep -iE 'enregistrement|HD|rappel' | head -6").strip(), flush=True)
    time.sleep(62)
    for _ in range(20):
        if "Le grand rappel" in sh("dumpsys notification --noredact"):
            break
        time.sleep(3)
    dit("rappel en notification", True, "Le grand rappel" in sh("dumpsys notification --noredact"))
    l, r = fiches()
    par = {x["id"]: x for x in l}
    print("après :", [(x["id"][:4], x["etat"], x["taille"], x["note"], x["rep"]) for x in l], flush=True)
    for i, cas, mini in (("hls", "HLS", 40), ("aes", "HLS chiffré", 40), ("cut", "coupures", 40)):
        dit(f"{cas} : terminé", "DONE", par.get(i, {}).get("etat"))
        if par.get(i, {}).get("fichier"):
            examiner(cas, par[i], mini)
    dit("chaîne en panne : raté, avec la raison", ["FAILED", True], [par["non"]["etat"], bool(par["non"]["note"])])
    suite = [x for x in l if x["titre"] == "Essai chiffré" and x["etat"] == "PLANNED"]
    dit("répété tous les jours : le suivant est prévu", [1, 86_400_000], [len(suite), suite[0]["debut"] - par["aes"]["debut"] if suite else None])
    # Le rappel s'affiche en rouvrant l'appli
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(6)
    shot("en_rappel", 0)
    if TV:
        dit("fenêtre du rappel", True, vu("Le grand rappel", essais=3))
        ouvert = choisir("Regarder", exact=True, wait=9)
    else:  # une seule lecture de l'écran : la fenêtre se ferme toute seule au bout d'une minute
        b = next((b for _ in range(3) for t, _, b, _ in nodes() if t == "Regarder"), None)
        dit("fenêtre du rappel", True, b is not None)
        ouvert = b is not None
        if b:
            sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
            time.sleep(9)
    if ouvert:
        if vu("Plus tard"):
            choisir("Plus tard", wait=3)
        if TV:
            key("down", wait=0.8)
        else:
            show_controls()
        dit("le rappel ouvre la chaîne", True, vu("Six FHD"))
        shot("en_rappel_ouvert", 0)
        if TV:
            key("back", wait=1)
    # Guide : programme à venir
    if TV:
        key("ok", wait=2)
        key("right", "right", wait=0.6)
        key("ok", wait=1.5)
    else:
        player_button("Guide TV", "Retour à la chaîne")
        time.sleep(1.5)
        w, h = size()
        sh(f"input swipe {int(w * 0.85)} {int(h * 0.75)} {int(w * 0.45)} {int(h * 0.75)} 500")
        time.sleep(1)
        sh(f"input swipe {int(w * 0.8)} {int(h * 0.75)} {int(w * 0.8)} {int(h * 0.75)} 900")
        time.sleep(1.5)
    shot("en_guide_menu", 0)
    dit("guide : menu d'un programme à venir", True, vu("Me le rappeler"))
    choisir("Me le rappeler", wait=1.5)
    if TV:
        key("ok", wait=1.5)
    else:
        sh(f"input swipe {int(w * 0.8)} {int(h * 0.75)} {int(w * 0.8)} {int(h * 0.75)} 900")
        time.sleep(1.5)
    dit("rappel posé", True, vu("Enlever le rappel"))
    choisir("Enregistrer", exact=True, wait=1.5)
    shot("en_guide_marques", 0)
    l, r = fiches()
    dit("prévu depuis le guide", [1, 1], [sum(x["etat"] == "PLANNED" and x["titre"] != "Essai chiffré" for x in l), len(r)])
    fermer()
    quitter_lecteur()
    ouvrir("TV en direct")
    if not vu("Prévus", True):
        if PHONE:
            tap("Choisir la catégorie")
        choisir("Enregistrements", exact=True, wait=2)
    shot("en_liste_complete", 0)
    # Se déplacer dans un enregistrement : le compteur suit, sans revenir au début
    if TV:
        key("right", wait=0.5)
        go("Essai HLS", ok=True, wait=8)
        sh("input keyevent 127")
        time.sleep(1)
        p = bar()
        sh("input keyevent 22 22")
        voulu = p and p[0] + 20
    else:
        descendre_a("Essai HLS")
        choisir("Essai HLS", wait=8)
        show_controls()
        p = bar()
        voulu = p and p[1] * 0.6
        seek(0.6)
        sh("input keyevent 127")
    time.sleep(3)
    q = bar()
    dit(f"avancer dans un enregistrement : de {p and p[0]} s à {q and q[0]} s, sur {p and p[1]} s", True, bool(p and q) and p[1] > 40 and abs(q[0] - voulu) < 5)
    shot("en_deplacement", 0)
    quitter_lecteur()
    reglages("Enregistrements")
    shot("en_reglages", 0)
    crashed()


# ======================= Multi-écrans =======================

def bougent():
    """Combien des quatre écrans ont une image qui bouge ?"""
    from PIL import ImageChops, ImageStat
    a, b = [(time.sleep(1.2), Image.open(BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("L"))[1] for _ in range(2)]
    w, h = a.size
    n = 0
    for x in (0, 1):
        for y in (0, 1):
            c = (w * x // 2 + 20, h * y // 2 + 20, w * (x + 1) // 2 - 20, h * (y + 1) // 2 - 20)
            n += ImageStat.Stat(ImageChops.difference(a.crop(c), b.crop(c))).mean[0] > 0.5
    return n


def essai_multi():
    ouvrir("TV en direct")
    if TV:
        key("right")
    lancer("Une FHD")
    plus("Multi-écrans", wait=3)
    shot("mu_choix", 0)
    dit("liste des chaînes", True, vu("Ajouter une chaîne"))
    if TV:
        where("choix de la 2e chaîne")

    def ajouter(nom, ouvrir_liste=True):
        if ouvrir_liste:
            if TV:
                key("menu", wait=2)
            else:
                if not vu("Ajouter une chaîne"):
                    w, h = size()
                    sh(f"input tap {w // 4} {int(h * 0.3) if len(ajoutees) > 1 else h // 2}")
                    time.sleep(1.2)
                tap("Ajouter une chaîne", wait=2)
        for _ in range(4):
            if vu(nom):
                break
            (key("down", "down", "down") if TV else scroll(0.35, x=0.85))
        choisir(nom, wait=7)
        ajoutees.append(nom)

    ajoutees = []
    ajouter("Deux FHD", ouvrir_liste=False)
    shot("mu_deux", 0)
    ajouter("Cinq HD")
    shot("mu_trois", 0)
    ajouter("Six FHD")
    shot("mu_quatre", 0)
    # Les noms se masquent au bout de quelques secondes : on les fait réapparaître
    if TV:
        key("up", wait=0.3)
    else:
        w, h = size()
        sh(f"input tap {int(w * 0.75)} {int(h * 0.3)}")
        time.sleep(0.3)
    noms = [n for n in ("Une FHD", "Deux FHD", "Cinq HD", "Six FHD") if any(n in t for t in textes())]
    print("écrans :", noms, flush=True)
    dit("quatre images qui bougent en même temps", 4, bougent())
    son = sh("dumpsys audio | grep -c 'state:started'").strip()
    print("sorties audio actives :", son, flush=True)
    time.sleep(5)
    # Choisir un écran, l'agrandir
    if TV:
        key("up", wait=0.6)
        shot("mu_choisi", 0)
        key("ok", wait=1.5)
    else:
        w, h = size()
        sh(f"input tap {int(w * 0.25)} {int(h * 0.3)}")
        time.sleep(1.2)
        shot("mu_choisi", 0)
        sh(f"input tap {int(w * 0.25)} {int(h * 0.3)}")
        time.sleep(1.5)
    shot("mu_menu", 0)
    choisir("Agrandir l'écran choisi", wait=2.5)
    shot("mu_agrandi", 0)
    if TV:
        key("ok", wait=1.5)
    else:
        sh(f"input tap {int(w * 0.35)} {int(h * 0.5)}")
        time.sleep(1.5)
    choisir("Retirer cet écran", wait=2)
    if TV:
        key("up", wait=0.5)
    shot("mu_retire", 0)
    # Plein écran
    if TV:
        key("ok", wait=1.5)
    else:
        for _ in range(2):
            sh(f"input tap {int(w * 0.35)} {int(h * 0.5)}")
            time.sleep(1.3)
            if vu("Plein écran"):
                break
    choisir("Plein écran", exact=True, wait=8)
    if TV:
        key("down", wait=0.8)
    else:
        show_controls()
    dit("plein écran : lecteur normal", True, vu("Plus de fonctions") or vu("Infos techniques"))
    shot("mu_plein_ecran", 0)
    if TV:
        key("back", wait=1)
    quitter_lecteur()
    dit("retour à la liste", True, premier_plan())
    crashed()


# ======================= Ouverture à l'allumage et au réveil, rappel par notification =======================

def tuer():
    """Arrête le processus de l'appli sans annuler ses alarmes (comme Android quand il manque de mémoire)."""
    sh(f"run-as {PKG} kill -9 $(pidof {PKG})")
    time.sleep(2)


def essai_demarrage():
    # Sans le droit exigé par Android, l'appli explique quoi faire et ouvre la bonne page
    # (l'installation d'essai donne tous les droits d'avance : on retire celui-là)
    ancien = int(sh("getprop ro.build.version.sdk").strip() or 34) < 29
    sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW deny")
    reglages("Général")
    descendre_a("Ouvrir Lunar TV quand l'appareil")
    choisir("Ouvrir Lunar TV quand l'appareil", wait=2)
    dit("droit demandé", not ancien, vu("Une autorisation à donner", essais=2))
    shot("de_autorisation", 0)
    if not ancien:
        choisir("Ouvrir la page", wait=4)
        dit("page d'Android ouverte", False, premier_plan())
        shot("de_page_android", 0)
    sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    for _ in range(4):
        if premier_plan():
            break
        key("back", wait=2)
    time.sleep(1)
    dit("plus d'avertissement une fois le droit donné", False, vu("Autorisation manquante"))
    if TV:
        trouver("Ouvrir Lunar TV quand le boîtier")
        choisir("Ouvrir Lunar TV quand le boîtier", wait=1.5)
    shot("de_reglages", 0)
    # Un enregistrement et un rappel prévus : leurs alarmes doivent survivre à l'extinction
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    sh(f"am force-stop {PKG}")
    now = int(float(sh("date +%s").strip())) * 1000
    base = dict(id="demain", pl="74a315c3", ch="live:x:1001", sid="1001", url="", nom="Une FHD", logo="", titre="Prévu demain", debut=now + 86_400_000, fin=now + 90_000_000,
                rep="NEVER", etat="PLANNED", fichier="", taille=0, commence=0, termine=0, note="")
    rappel = dict(id="rap", pl="74a315c3", ch="live:x:1005", nom="Six FHD", logo="", titre="Le grand rappel", debut=now + 7_200_000, fin=now + 9_000_000)
    ecrire_fiches([base], [rappel])
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(8)
    key("home", wait=2)

    def alarmes():
        t = sh(f"dumpsys alarm | grep -oE 'iptvtablette\\.(ENREGISTRER|RAPPELER)' | sort -u")
        return ["ENREGISTRER" in t, "RAPPELER" in t]
    dit("alarmes avant l'extinction", [True, True], alarmes())
    # L'appareil est éteint puis rallumé
    adb("reboot")
    time.sleep(20)
    adb("wait-for-device", timeout=240)
    t0 = time.time()
    while time.time() - t0 < 240 and sh("getprop sys.boot_completed").strip() != "1":
        time.sleep(3)
    print(f"appareil rallumé en {time.time() - t0 + 20:.0f} s", flush=True)
    ouverte = False
    for _ in range(40):
        time.sleep(3)
        if premier_plan():
            ouverte = True
            break
    dit("ouverte à l'allumage", True, ouverte)
    time.sleep(12)
    shot("de_allumage", 0)
    dit("alarmes après l'extinction", [True, True], alarmes())
    if vu("Plus tard"):
        choisir("Plus tard", wait=2)
    if TV:
        # Mise en veille puis réveil
        key("home", wait=3)
        for _ in range(8):  # l'accueil d'Android met du temps à s'afficher juste après l'allumage
            if not premier_plan():
                break
            time.sleep(3)
        dit("sur l'accueil du boîtier", False, premier_plan())
        sh("input keyevent 223")
        time.sleep(8)
        sh("input keyevent 224")
        ouverte = False
        for _ in range(10):
            time.sleep(2)
            if premier_plan():
                ouverte = True
                break
        dit("ouverte au réveil", True, ouverte)
        shot("de_reveil", 2)
        crashed()
        return
    # Rappel : la notification rouvre l'appli sur la bonne fenêtre, même si Android l'a fermée entre-temps
    sh(f"am force-stop {PKG}")
    now = int(float(sh("date +%s").strip())) * 1000
    ecrire_fiches([], [dict(rappel, debut=now + 110_000, fin=now + 3_600_000)])
    sh(f"am start -n {PKG}/.MainActivity")
    for _ in range(15):
        time.sleep(2)
        if alarmes()[1]:
            break
    key("home", wait=2)
    tuer()
    dit("appli fermée, alarme du rappel toujours là", [True, ""], [alarmes()[1], sh(f"pidof {PKG}").strip()])
    ici = False
    for _ in range(30):
        time.sleep(4)
        if "Le grand rappel" in sh("dumpsys notification --noredact"):
            ici = True
            break
    dit("rappel : notification, appli fermée", True, ici)
    if not ici:
        print("journal :", sh(f"logcat -d -v brief | grep -iE '{PKG}|Alarm' | grep -v chromium | tail -25")[-3500:], flush=True)
    tuer()
    sh("cmd statusbar expand-notifications")
    time.sleep(2.5)
    shot("de_notification", 0)
    tap("Le grand rappel", wait=8)
    dit("la notification ouvre la fenêtre du rappel", True, vu("Regarder", True, essais=3))
    shot("de_rappel", 0)
    if choisir("Regarder", exact=True, wait=9):
        if vu("Plus tard"):
            choisir("Plus tard", wait=3)
        show_controls()
        dit("le rappel ouvre la chaîne", True, vu("Six FHD", essais=2))
    crashed()


# ======================= Mise à jour d'une version publiée à l'autre =======================

def versions_publiees():
    """Les dernières versions publiées, la plus récente d'abord. (Sans le jeton, GitHub limite les demandes de ses propres machines.)"""
    q = urllib.request.Request("https://api.github.com/repos/RazHalpox/iptv-tablette/releases?per_page=5", headers={"User-Agent": "essais"})
    if os.environ.get("JETON"):
        q.add_header("Authorization", "Bearer " + os.environ["JETON"])
    return [r["tag_name"] for r in json.loads(urllib.request.urlopen(q, timeout=30).read()) if not r["draft"]]


def essai_migration():
    """Installe l'avant-dernière version publiée, la règle, puis installe la dernière par-dessus : rien ne doit se perdre."""
    neuve, ancienne = versions_publiees()[:2]
    print("de", ancienne, "à", neuve, flush=True)
    for t in (ancienne, neuve):
        subprocess.run(["curl", "-sL", "-o", f"/tmp/{t}.apk", f"https://github.com/RazHalpox/iptv-tablette/releases/download/{t}/Nexora.apk"], check=True)
    adb("uninstall", PKG)
    print(adb("install", "-g", f"/tmp/{ancienne}.apk", timeout=180).strip(), flush=True)
    start()
    (tele_connexion if TV else connect_touch)()
    ouvrir("TV en direct")
    if TV:
        key("right")
    appui_long("Six FHD")
    choisir("Ajouter aux favoris")
    lancer("Une FHD", wait=12)
    quitter_lecteur()
    ouvrir("Réglages", wait=1.5)
    shot("mi_avant", 1)
    r = adb("install", "-r", "-g", f"/tmp/{neuve}.apk", timeout=180).strip()
    dit("installée par-dessus", True, "Success" in r)
    dit("version", neuve.split(".")[-1], (re.search(r"versionCode=(\d+)", sh(f"dumpsys package {PKG}")) or [None, "?"])[1])
    sh(f"am start -n {PKG}/.MainActivity")
    dit("accueil affiché sans rien retaper", True, wait_for("Top 10", 60))
    shot("mi_accueil", 2)
    dit("pas de fenêtre de mise à jour", False, vu("Nouvelle version disponible"))
    ouvrir("Favoris", wait=2)
    dit("favori gardé", True, vu("Six FHD", essais=2))
    shot("mi_favoris", 0)
    ouvrir("TV en direct")
    if TV:
        key("right")
    time.sleep(3)
    dit("chaînes et guide", True, vu("Une FHD", essais=2) and any(re.match(r"\d\d:\d\d", t) for t in textes()))
    shot("mi_tv", 0)
    lancer("Une FHD", wait=9)
    if TV:
        key("down", wait=0.8)
    else:
        show_controls()
    dit("lecture", True, vu("Plus de fonctions", essais=2))
    shot("mi_lecteur", 0)
    quitter_lecteur()
    reglages("Général")
    dit("deux appuis pour quitter : actif sur la télé seulement", True, vu("Deux appuis sur Retour", essais=2) if not TV else True)
    shot("mi_reglages", 0)
    dit("plantage", False, crashed())


# ======================= Le fichier publié sur un Android plus ancien =======================

def en_francais():
    """Met l'appareil en français et le redémarre, pour lire les mêmes messages que les amis."""
    adb("root")
    time.sleep(4)
    adb("wait-for-device")
    sh("setprop persist.sys.locale fr-FR")
    adb("reboot")
    time.sleep(15)
    adb("wait-for-device", timeout=240)
    t0 = time.time()
    while time.time() - t0 < 240 and sh("getprop sys.boot_completed").strip() != "1":
        time.sleep(3)
    time.sleep(20)


def essai_installation():
    """Le fichier publié est-il lu et installé sur cette version d'Android ? Et que dit la box quand il est abîmé ?"""
    en_francais()
    sdk = sh("getprop ro.build.version.sdk").strip()
    print("fichier : Android", sh("getprop ro.build.version.release").strip(), "API", sdk, "| processeurs", sh("getprop ro.product.cpu.abilist").strip(),
          "| langue", sh("getprop persist.sys.locale").strip(), flush=True)
    bon = "/tmp/bon.apk"
    subprocess.run(["curl", "-sL", "-o", bon, "https://github.com/RazHalpox/iptv-tablette/releases/latest/download/Nexora.apk"], check=True)
    octets = open(bon, "rb").read()
    open("/tmp/coupe.apk", "wb").write(octets[:len(octets) * 6 // 10])  # téléchargement interrompu
    open("/tmp/page.apk", "w").write("<!DOCTYPE html><html><head><title>Releases</title></head><body>RazHalpox/iptv-tablette</body></html>")  # page web au lieu du fichier
    print("fichier : publié,", len(octets), "octets", flush=True)
    adb("uninstall", PKG)
    r = subprocess.run(["adb", "install", "-g", bon], capture_output=True, timeout=300)
    dit_android = (r.stdout + r.stderr).decode("utf-8", "replace").strip()
    print("fichier : réponse d'Android :", dit_android[-400:], flush=True)
    dit("paquet refusé à la lecture", False, "PARSE" in dit_android or "OLDER_SDK" in dit_android)
    if "Success" in dit_android:
        start()
        shot("in_publie_ouvert", 6)
        dit("le fichier publié s'ouvre", True, premier_plan())
        crashed()
        adb("uninstall", PKG)
    # Par l'installateur d'Android, comme sur la box
    sh("appops set com.android.shell REQUEST_INSTALL_PACKAGES allow")
    sh("mkdir -p /sdcard/Download")
    for nom in ("page", "coupe", "bon"):
        adb("push", f"/tmp/{nom}.apk", f"/sdcard/Download/{nom}.apk", timeout=180)
        sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/{nom}.apk")
        time.sleep(4)
        ligne = sh(f"content query --uri content://media/external/file --projection _id:_data --where \"_data LIKE '%/Download/{nom}.apk'\"")
        m = re.search(r"_id=(\d+)", ligne)
        if not m:
            print("fichier : introuvable dans la médiathèque :", nom, ligne[:200], flush=True)
            continue
        print("fichier :", nom, sh(f"am start -a android.intent.action.VIEW -t application/vnd.android.package-archive -d content://media/external/file/{m[1]} -f 0x10000001").strip()[-200:], flush=True)
        time.sleep(14)
        print("fichier :", nom, "→ la box affiche :", textes(), flush=True)
        shot(f"in_{nom}", 0)
        if nom != "bon":
            key("back", wait=2)


# ======================= Champ de texte au repos =======================

def mesure(nom):
    """Écran immobile : l'appli ne doit presque rien dessiner, et presque rien annoncer à Android."""
    sh(f"dumpsys gfxinfo {PKG} reset")
    time.sleep(6)
    im = re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {PKG}"))
    pid = sh(f"pidof {PKG}").strip()
    top = [x for x in sh(f"top -b -n 2 -d 4 -p {pid}").splitlines() if x.split()[:1] == [pid]]
    ev = sh("rm -f /sdcard/ev.txt; (uiautomator events > /sdcard/ev.txt 2>&1 &) ; sleep 8; pkill -9 -f '[c]ommands.uiautomator'; cat /sdcard/ev.txt", timeout=40)
    compte = {}
    for x in ev.splitlines():
        m = re.search(r"EventType: (\w+).*?PackageName: ([\w.]+)", x)
        if m:
            c = re.search(r"ContentChangeTypes: \[?([\w, ]*)", x)
            k = (m[2].split(".")[-1], m[1], c[1] if c else "")
            compte[k] = compte.get(k, 0) + 1
    print(f"repos, {nom} : {im[1] if im else '?'} images en 6 s | processeur :", top[-1].split()[8] if top else "?", "% | événements en 7 s :", compte or "aucun", flush=True)
    if compte:
        print("   exemple :", [x for x in ev.splitlines() if "EventType" in x][-1][:600], flush=True)


def essai_champ():
    go("Plus tard", ok=True, wait=2)
    mesure("bouton sélectionné")
    key("down", "down", wait=1)
    shot("champ_selectionne", 0)
    mesure("champ sélectionné, clavier fermé")
    key("ok", wait=3)
    shot("champ_clavier", 0)
    mesure("clavier ouvert")
    if keyboard():
        key("back", wait=1.5)
    mesure("clavier refermé")
    key("up", "up", wait=1)
    shot("champ_quitte", 0)
    mesure("champ quitté")
    crashed()


# ======================= Fichier abîmé, appareil plein =======================

def libre():
    return int(sh("df -k /data | tail -1").split()[3]) // 1024


def remplir(reste):
    """Remplit la mémoire de l'appareil en ne laissant que [reste] Mo."""
    avant, k = libre(), 0
    while libre() > reste + 5 and k < 40:
        n = min(libre() - reste, 1000)
        sh(f"fallocate -l {n * 1048576} /data/local/tmp/plein{k} || dd if=/dev/zero of=/data/local/tmp/plein{k} bs=1048576 count={n}", timeout=300)
        k += 1
    print("mémoire libre :", avant, "Mo →", libre(), "Mo", flush=True)


def essai_message():
    """Que dit Android quand le fichier est abîmé, ou l'appareil plein ? Et que dit l'appli quand elle ne peut pas se mettre à jour ?"""
    en_francais()
    sh(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
    start()
    (tele_connexion if TV else connect_touch)()

    def installeur(secs):
        """Attend que l'installateur d'Android passe devant l'appli."""
        t = time.time()
        while time.time() - t < secs and premier_plan():
            time.sleep(2)
        time.sleep(5)
        return not premier_plan()

    def montre(nom, secs=30):
        ok = installeur(secs)
        print("message |", nom, "|", "installateur d'Android" if ok else "toujours dans l'appli", "|", textes()[:12], flush=True)
        shot("me_" + nom, 0)
        for _ in range(5):
            if premier_plan():
                break
            key("back", wait=2)

    relance()
    if not wait_for("Nouvelle version", 90):
        return
    choisir("Installer", exact=True, wait=3)
    montre("fichier_bon", 300)
    f = next((x for x in sh(f"run-as {PKG} ls cache/maj").split() if x.endswith(".apk")), "")
    n = int(sh(f"run-as {PKG} stat -c %s cache/maj/{f}").strip() or 0)
    print("fichier téléchargé par l'appli :", f, n, "octets", flush=True)
    sh(f"run-as {PKG} cp cache/maj/{f} cache/bon.apk")
    sh(f"run-as {PKG} truncate -s {n * 6 // 10} cache/maj/{f}")
    choisir("Installer", exact=True, wait=3)
    montre("fichier_abime")
    sh(f"run-as {PKG} cp cache/bon.apk cache/maj/{f}")
    sh(f"run-as {PKG} rm cache/bon.apk")
    remplir(25)
    choisir("Installer", exact=True, wait=3)
    montre("appareil_plein")
    # Appareil plein avant même le téléchargement : c'est à l'appli de le dire
    sh(f"run-as {PKG} rm -r cache/maj")
    relance()
    if not wait_for("Nouvelle version", 90):
        return
    choisir("Installer", exact=True, wait=6)
    dit("appareil plein : l'appli le dit", True, vu("plus assez de place", essais=3))
    shot("me_appli_pleine", 0)
    choisir("Plus tard", exact=True, wait=2)
    dit("bandeau : raison et nouvel essai", [True, True], [vu("plus assez de place"), vu("Réessayer", True)])
    shot("me_bandeau", 0)
    sh("rm -f /data/local/tmp/plein*")
    print("place faite :", libre(), "Mo", flush=True)
    choisir("Réessayer", exact=True, wait=3)
    shot("me_reessai", 0)
    dit("« Réessayer » termine le téléchargement", True, wait_for("prête à installer", 300))
    shot("me_pret", 0)
    crashed()


# ======================= Appui long d'une vraie télécommande =======================

def favoris():
    m = re.search(r'<set name="favoris">(.*?)</set>', sh(f"run-as {PKG} cat shared_prefs/reglages.xml"), re.S)
    return re.findall(r"<string>(.*?)</string>", m[1]) if m else []


def essai_appui():
    """La touche OK reste enfoncée après l'ouverture du menu : la fin de l'appui ne doit rien y choisir."""
    ouvrir("TV en direct")
    key("right")
    trouver("Cinq HD")
    for tenu in (0.6, 0.9, 1.6):
        ok_long(tenu)
        time.sleep(1.5)
        ouvert = vu("Options de la chaîne", essais=2)
        dit(f"chaîne, OK tenu {tenu} s : menu ouvert, rien de choisi", [True, []], [ouvert, favoris()])
        if ouvert:
            key("back", wait=1.2)
    shot("ap_chaine", 0)
    # Après la fermeture du menu, un appui court doit tout de suite ouvrir la chaîne
    key("ok", wait=6)
    dit("appui court ensuite : la chaîne s'ouvre", False, vu("Catégories", True))
    quitter_lecteur()
    key("left", wait=0.8)
    go("GÉNÉRALISTES")
    ok_long(1.6)
    time.sleep(1.5)
    dit("catégorie, OK tenu : menu ouvert, pas la suite", [True, False], [vu("Trier les chaînes"), vu("Renommer la catégorie")])
    shot("ap_categorie", 0)
    for _ in range(3):
        if vu("Réglages", True) or vu("Organiser", True):
            break
        key("back", wait=1.2)
    # Reprendre la lecture : le même appui ne doit pas confirmer « Retirer »
    rail("Films")
    key("right", wait=0.8)
    key("ok", wait=4)
    go("Lecture", ok=True, wait=9)
    key(*["right"] * 14, wait=0.35)  # assez loin pour que l'endroit soit retenu
    time.sleep(8)
    for _ in range(4):
        if vu("Réglages", True) or vu("Catégories", True):
            break
        key("back", wait=1.8)
    rail("Accueil")
    descendre_a("Reprendre la lecture")
    for _ in range(12):
        n = [x for x in nodes() if "Reprendre la lecture" in x[0]]
        f = selected()
        if n and f and f[1][1] > n[0][2][3] - 10:
            break
        key("down", wait=0.6)
    where("rangée Reprendre")
    ok_long(1.6)
    time.sleep(1.5)
    shot("ap_reprendre", 0)
    dit("reprise, OK tenu : question posée, rien de retiré", True, vu("sera oublié", essais=2))
    crashed()
