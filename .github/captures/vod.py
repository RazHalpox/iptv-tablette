# Films et Séries : recherche (rubrique, catégorie, acteur), « Vu » et favoris (chargé par scenario.py). À demander : PARTIE=vod.

demande = ""  # dernière recherche tapée


def carte(titre):
    """Affiche de ce titre : (rectangle, textes et icônes qu'elle contient), ou None."""
    nodes()
    x = adb("exec-out", "cat", "/sdcard/u.xml", binary=True)
    trouvee = None
    for n in ET.fromstring(x).iter("node") if x.startswith(b"<?xml") else []:
        if n.get("clickable") != "true" or "EditText" in n.get("class", ""):  # le champ où l'on a tapé ce titre n'est pas une affiche
            continue
        l = [v.replace("\u00a0", " ") for m in n.iter("node") for v in (m.get("text", ""), m.get("content-desc", "")) if v]
        b = tuple(int(v) for v in re.findall(r"-?\d+", n.get("bounds", "")))
        if len(b) == 4 and b[2] > b[0] and b[3] > b[1] and any(titre.lower() in v.lower() for v in l):
            s = (b[2] - b[0]) * (b[3] - b[1])
            if trouvee is None or s < trouvee[2]:
                trouvee = (b, l, s)
    return trouvee and trouvee[:2]


def marques(titre):
    """« Favori » et « Vu » posés sur l'affiche ; None si elle n'est pas affichée."""
    c = carte(titre)
    return None if c is None else [m for m in ("Favori", "Vu") if m in c[1]]


def lire(rx, secs=10):
    """Attend un texte de cette forme ; renvoie ce qu'il contient."""
    t = time.time()
    while True:
        for x in textes():
            m = re.search(rx, x)
            if m:
                return m.group(1) if m.groups() else m.group(0)
        if time.time() - t > secs:
            return None
        time.sleep(0.8)


def chercher(t, attente=3):
    """Tape une recherche dans le champ déjà ouvert, ferme le clavier et attend la réponse complète."""
    global demande
    if TV:
        if not keyboard():
            if demande:
                go(demande, exact=True, steps=14)
            key("ok", wait=1.5)
        effacer()
        type_text(t)
        time.sleep(0.5)
        if keyboard():
            key("back", wait=1)
    else:
        if demande and not keyboard():
            tap(demande, exact=True)
        effacer()
        type_text(t)
        sh("input keyevent 66")
    demande = t
    time.sleep(attente)


def loupe(label):
    """Appuie sur une loupe ; le clavier doit s'ouvrir tout seul, dans le champ."""
    global demande
    demande = ""
    choisir(label, exact=True, wait=2.5)
    dit(f"« {label} » : clavier ouvert", True, keyboard())


def amener(titre, n=8):
    """Fait défiler jusqu'à voir cette affiche en entier."""
    for _ in range(n):
        c = carte(titre)
        if c and c[0][3] < size()[1] - 20:
            return True
        key("down") if TV else scroll(0.4)
    print("affiche introuvable :", titre, flush=True)
    return False


def viser(titre):
    """Télécommande : va sur cette affiche (« go » s'arrêterait sur le champ où l'on a tapé ce titre)."""
    for _ in range(24):
        c, s = carte(titre), selected()
        if c and s and s[1] == c[0]:
            return True
        if not c or not s or s[1][3] <= c[0][1] + 20:
            key("down")
        elif s[1][1] >= c[0][3] - 20:
            key("up")
        else:
            key("right" if s[1][0] < c[0][0] else "left")
    print("affiche pas atteinte :", titre, flush=True)
    return False


def ouvrir_carte(titre, long=False, wait=5):
    """Appuie (ou appuie longtemps) sur une affiche."""
    if TV:
        ok = viser(titre)
        if long:
            ok_long()
            time.sleep(wait)
        else:
            key("ok", wait=wait)
        return ok
    if not amener(titre):
        return False
    x1, y1, x2, y2 = carte(titre)[0]
    x, y = (x1 + x2) // 2, (y1 + y2) // 2
    sh(f"input swipe {x} {y} {x} {y} 900" if long else f"input tap {x} {y}")
    time.sleep(wait)
    return True


def principal():
    """Bouton principal d'une fiche série : ce qu'il propose de lancer."""
    return lire(r"^((?:Regarder|Reprendre|Épisode suivant) · .*)$", 3)


def fermer_recherche():
    global demande
    demande = ""
    key("back", wait=1.5)
    if keyboard():
        key("back", wait=1.5)


def choisir_categorie(nom):
    if PHONE:
        tap("Choisir la catégorie", exact=True)
        w, h = size()
        for _ in range(6):
            if find(nom):
                break
            sh(f"input swipe {w // 2} {int(h * 0.7)} {w // 2} {int(h * 0.4)} 300")
            time.sleep(0.6)
        tap(nom, index=-1, wait=2)
    else:  # (le bandeau de mise à jour peut contenir le même mot)
        choisir(nom, exact=bool(find(nom, True)), wait=2)


def ouvrir_loupe_categorie():
    # Sur téléphone, une seule loupe : elle cherche d'abord dans la catégorie affichée
    loupe("Chercher dans Films" if PHONE else "Chercher dans cette catégorie")


def nombre(rx):
    n = lire(rx, 12)
    return int(n) if n else 0


def essai_vod():
    vod_menu()
    vod_films()
    vod_series()
    vod_recherche()
    vod_fin()
    crashed()


def vod_menu():
    menu = ["Accueil", "Chercher" if PHONE else "Recherche", "TV" if PHONE else "TV en direct", "Sport", "Films", "Séries", "Favoris", "Réglages"]
    ouvrir("Accueil", wait=2)
    w, h = size()
    place = {}
    for t, d, b, _ in nodes():
        for x in (t, d):
            if x in menu and len(b) == 4 and b[2] > b[0] and (b[1] > h * 0.85 if PHONE else b[0] < w * 0.2):
                place.setdefault(x, b[0] if PHONE else b[1])
    dit("ordre du menu", menu, sorted(place, key=place.get))
    shot("vod_menu", 0)


def vod_films():
    ouvrir("Films")
    if PHONE:
        tap("Choisir la catégorie", exact=True)
    h = size()[1]
    cats = [t for _, t in sorted((b[1], t) for t, _, b, _ in nodes() if t in ("Tous les films", "Favoris", "Historique", "Derniers ajouts") and b[1] < h * 0.85)]
    dit("Favoris en deuxième", ["Tous les films", "Favoris", "Historique", "Derniers ajouts"], cats[-4:])
    shot("vod_films", 0)
    if PHONE:
        key("back", wait=1)
    # Loupe de la rubrique : par titre
    loupe("Chercher dans Films")
    shot("vod_loupe", 0)
    if TV:
        where("champ de recherche")
    chercher("oblivion")
    dit("film trouvé par son titre", [], marques("Oblivion"))
    shot("vod_titre", 0)
    # « Vu » et favori sur la fiche
    ouvrir_carte("Oblivion")
    dit("fiche : pas encore vu", True, vu("Marquer comme vu", True, essais=3))
    choisir("Marquer comme vu", exact=True)
    dit("fiche : vu", True, vu("Marquer comme non vu", True))
    choisir("Ajouter aux favoris", exact=True, wait=0.3)
    dit("message du favori", True, vu("Tu le retrouves dans Films"))
    shot("vod_fiche_vu", 0)
    key("back", wait=3)
    dit("retour : la recherche et les marques", ["Favori", "Vu"], marques("Oblivion"))
    if TV:
        s = where("affiche au retour")
        c = carte("Oblivion")
        dit("retour : même affiche sélectionnée", True, bool(s and c and s[1] == c[0]))
    # Par acteur
    chercher("tom cruise", 6)
    tous = nombre(r"^Films avec Tom Cruise \((\d+)\)$")
    print("films avec Tom Cruise :", tous, flush=True)
    dit("acteur : ses films", True, tous >= 3)
    shot("vod_acteur", 0)
    if TV:
        key("down")
        s = where("sous le champ")
        dit("▼ mène au premier résultat", True, bool(s and s[1][0] < 520))
    dit("acteur : son film déjà vu est marqué", ["Favori", "Vu"], marques("Oblivion") if amener("Oblivion") else None)
    # Ouvrir un film et revenir : même endroit
    ouvrir_carte("Oblivion")
    key("back", wait=3.5)
    dit("retour d'une fiche : toujours la même liste", ["Favori", "Vu"], marques("Oblivion"))
    if TV:
        where("affiche au retour, acteur")
    shot("vod_acteur_retour", 0)
    fermer_recherche()
    dit("Retour ferme la recherche", True, vu("Ajout récent"))
    if TV:
        where("après la recherche")
    # Favoris
    choisir_categorie("Favoris")
    dit("catégorie Favoris", ["Favori", "Vu"], marques("Oblivion"))
    shot("vod_favoris", 0)
    # Loupe de la catégorie
    ouvrir_loupe_categorie()
    chercher("edge of")
    dit("rien dans les favoris", True, vu("Aucun résultat pour « edge of » dans « Favoris »"))
    shot("vod_rien", 0)
    choisir("Chercher dans tous les films", exact=True, wait=4)
    dit("élargi à tous les films", [], marques("Edge of Tomorrow"))
    if TV:
        where("après avoir élargi")
    shot("vod_elargi", 0)
    fermer_recherche()
    choisir_categorie("ACTION / AVENTURE")
    ouvrir_loupe_categorie()
    chercher("tom cruise", 6)
    ici = nombre(r"^Films avec Tom Cruise \((\d+)\)$")
    print("dans la catégorie :", ici, flush=True)
    dit("acteur, dans la catégorie seulement", True, 2 <= ici < tous)
    shot("vod_categorie_acteur", 0)
    choisir("Tous les films", exact=True, index=-1, wait=4)
    dit("acteur, partout", tous, nombre(r"^Films avec Tom Cruise \((\d+)\)$"))
    fermer_recherche()
    # Appui long sur une affiche : retirer des favoris
    choisir_categorie("Favoris")
    ouvrir_carte("Oblivion", long=True, wait=1.5)
    dit("appui long : menu", [True, True], [vu("Retirer des favoris", True), vu("Marquer comme non vu", True)])
    shot("vod_menu_affiche", 0)
    key("back", wait=1.5)
    # Recherche laissée ouverte : rouvrir la rubrique montre les films
    loupe("Chercher dans Films")
    chercher("oblivion")
    ouvrir("Accueil", wait=2)
    ouvrir("Films")
    dit("Films rouvert : plus de recherche", [True, False], [vu("Ajout récent"), vu("Fermer la recherche", True)])
    loupe("Chercher dans Films")
    dit("nouvelle recherche : champ vide", True, vu("Chercher un film ou un acteur") or vu("Film ou acteur"))
    fermer_recherche()


def etats(n):
    """Coches des [n] premiers épisodes : 1 vu, 0 pas vu, None pas affiché."""
    ns = nodes()
    d = {x[1] for x in ns}
    return [1 if f"Marquer l'épisode {k} comme non vu" in d else 0 if f"Marquer l'épisode {k} comme vu" in d else None for k in range(1, n + 1)]


def vers_episodes():
    """Au doigt : descend jusqu'à voir les trois premiers épisodes."""
    if not TV:
        for _ in range(4):
            if find("Marquer l'épisode 3 comme"):
                break
            scroll(0.45)


def vers_haut():
    if PHONE:
        for _ in range(4):
            scroll(-0.6)


def vod_series():
    ouvrir("Séries")
    loupe("Chercher dans Séries")
    chercher("zz essai")
    ouvrir_carte("Zz essai des fins", wait=6)
    dit("série jamais commencée", "Regarder · S1 É1", principal())
    shot("vod_serie", 0)
    # Un épisode, et retour en arrière
    vers_episodes()
    choisir("Marquer l'épisode 1 comme vu", exact=True)
    dit("épisode 1 vu", [1, 0], etats(2))
    vers_haut()
    dit("ensuite, le suivant", "Épisode suivant · S1 É2", principal())
    vers_episodes()
    choisir("Marquer l'épisode 1 comme non vu", exact=True)
    vers_haut()
    dit("coche retirée", "Regarder · S1 É1", principal())
    # Jusqu'à l'épisode 3
    vers_episodes()
    if TV:
        go("3. Une rencontre", steps=30)
        ok_long()
        time.sleep(1.5)
    else:
        tap("3. Une rencontre", long=True, wait=1.5)
    shot("vod_menu_episode", 0)
    choisir("jusqu'à celui-ci")
    dit("épisodes jusqu'au 3 vus", [1, 1], etats(3)[1:])
    shot("vod_episodes_vus", 0)
    vers_haut()
    dit("la suite", "Épisode suivant · S1 É4", principal())
    # Toute la série, puis erreur corrigée en appuyant une deuxième fois
    choisir("Marquer toute la série comme vue", exact=True, wait=0.5)
    dit("message de la série", True, vu("Série marquée comme vue (6 épisodes)"))
    dit("série vue : plus rien à lancer", None, principal())
    shot("vod_serie_vue", 0)
    if TV:
        where("après « Vu » sur la série")
    choisir("Marquer toute la série comme non vue", exact=True)
    dit("deuxième appui : comme avant", "Épisode suivant · S1 É4", principal())
    # Regardé jusqu'au bout : coché tout seul
    choisir("Épisode suivant · S1 É4", exact=True, wait=9)
    aller(1395)
    time.sleep(12)
    quitter()
    vers_episodes()
    for _ in range(3):
        if etats(5)[3:] != [None, None]:
            break
        key("down") if TV else scroll(0.25)
    dit("épisode regardé en entier : vu", 1, etats(4)[3])
    shot("vod_episode_fini", 0)
    vers_haut()
    print("proposé ensuite :", principal(), flush=True)
    for _ in range(3):
        if vu("Zz essai", essais=1) and not find("Séries similaires") and not find("Saison 1"):
            break
        key("back", wait=2.5)
    dit("affiche : pas vue en entier", [], marques("Zz essai des fins"))
    # Toute la série depuis son affiche
    ouvrir_carte("Zz essai des fins", long=True, wait=1.5)
    choisir("Marquer toute la série comme vue", exact=True, wait=2.5)
    dit("affiche : série vue", ["Vu"], marques("Zz essai des fins"))
    shot("vod_affiche_serie", 0)
    chercher("bryan cranston", 6)
    dit("acteur, dans les séries", True, nombre(r"^Séries avec Bryan Cranston \((\d+)\)$") >= 1)
    shot("vod_acteur_serie", 0)
    fermer_recherche()


def quitter():
    """Ferme le lecteur et revient à la fiche."""
    for _ in range(5):
        if find("Casting") or find("Séries similaires") or find("Films similaires") or find("Saison 1"):
            if not find("Avancer de") and not find("Infos techniques"):
                break
        key("back", wait=2.2)
    time.sleep(1)


def vod_recherche():
    ouvrir("Recherche", wait=1.5)
    global demande
    demande = ""
    if not TV:
        tap("Chaîne, film" if PHONE else "Chercher une")
    chercher("tom cruise", 6)
    dit("recherche générale : ses films", True, nombre(r"^Films avec Tom Cruise \((\d+)\)$") >= 3)
    shot("vod_generale_acteur", 0)
    if TV:
        key("down")
        where("premier résultat")
    chercher("cruise", 6)
    y = {k: min((b[1] for t, _, b, _ in nodes() if re.match(rx, t)), default=None) for k, rx in (("titres", r"Films \(\d"), ("acteur", r"Films avec Tom Cruise"))}
    dit("un seul mot : les titres d'abord", True, bool(y["titres"] and (y["acteur"] is None or y["titres"] < y["acteur"])))
    shot("vod_generale_un_mot", 0)
    chercher("nolan", 6)
    print("nolan :", [t for t in textes() if "olan" in t][:6], flush=True)
    shot("vod_generale_cineaste", 0)
    chercher("jcvd", 6)
    print("jcvd :", [t for t in textes() if "Damme" in t][:6], flush=True)
    shot("vod_generale_surnom", 0)


def vod_fin():
    # Film regardé jusqu'au bout, puis appli fermée et rouverte
    ouvrir("Films")
    choisir_categorie("Tous les films")
    loupe("Chercher dans Films")
    chercher("edge of")
    ouvrir_carte("Edge of Tomorrow")
    choisir("Lecture", exact=True, wait=8)
    aller(1398)
    time.sleep(30)
    quitter()
    dit("film regardé en entier : vu", True, vu("Marquer comme non vu", True, essais=3))
    shot("vod_film_fini", 0)
    key("home", wait=2)
    relance()
    if wait_for("Plus tard", 40):
        choisir("Plus tard", exact=True)
    wait_for("Top 10", 30)
    time.sleep(3)
    ouvrir("Films")
    choisir_categorie("Favoris")
    dit("appli rouverte : favori et vu gardés", ["Favori", "Vu"], marques("Oblivion"))
    shot("vod_rouverte", 0)
    # Un appui long pour tout retirer
    ouvrir_carte("Oblivion", long=True, wait=1.5)
    choisir("Retirer des favoris", exact=True, wait=2)
    dit("favori retiré", True, vu("Aucun film en favori"))
    shot("vod_favoris_vide", 0)


# ======================= Historique (à demander : PARTIE=historique) =======================

def regarder(secs=13):
    """Dans le lecteur : passe la première minute et reste un peu (l'appli note ce qu'on regarde toutes les 10 secondes), puis revient à la fiche."""
    if TV:
        for _ in range(9):
            key("right", wait=0.3)
    else:
        seek(0.2)
    time.sleep(secs)
    quitter()


def fiche_film(titre):
    ouvrir("Films")
    choisir_categorie("Tous les films")
    loupe("Chercher dans Films")
    chercher(titre)
    return ouvrir_carte(titre)


def lancer_lecture():
    """Bouton principal d'une fiche film : « Lecture » ou « Reprendre à 4:52 »."""
    b = next((t for t in textes() if t == "Lecture" or t.startswith("Reprendre à")), "Lecture")
    choisir(b, exact=True, wait=8)


def historique(rubrique):
    ouvrir(rubrique)
    choisir_categorie("Historique")
    time.sleep(1)


def affiches(*titres):
    """Ces titres, dans l'ordre où leurs affiches sont placées (celles qui manquent n'y sont pas)."""
    places = [(c[0][1] // 60, c[0][0], t) for t in titres for c in [carte(t)] if c]
    return [t for _, _, t in sorted(places)]


def legende(titre):
    """Dernière ligne sous l'affiche."""
    c = carte(titre)
    return c[1][-1] if c else None


def sur_categorie(nom, s):
    """La sélection [s] est-elle sur cette catégorie, dans la colonne de gauche ?"""
    return bool(s) and any(s[1][0] <= b[0] and b[2] <= s[1][2] and s[1][1] <= b[1] and b[3] <= s[1][3] for b in find(nom, True) if b[2] < 700)


def ecrire_historique(lignes):
    """Remplace l'historique de l'appli (fermée) : dates choisies."""
    import xml.sax.saxutils as x
    open("/tmp/h.xml", "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"historique\">" + x.escape("\n".join(lignes)).replace("\n", "&#10;") + "</string>\n</map>\n")
    adb("push", "/tmp/h.xml", "/data/local/tmp/h.xml")
    sh("chmod 644 /data/local/tmp/h.xml")
    print(sh(f"run-as {PKG} cp /data/local/tmp/h.xml shared_prefs/historique.xml 2>&1").strip(), flush=True)


def essai_historique():
    global demande
    # Rien de regardé
    historique("Films")
    dit("rien encore", True, vu("Aucun film regardé"))
    h = size()[1]
    if PHONE:
        tap("Choisir la catégorie", exact=True)
    cats = [t for _, t in sorted((b[1], t) for t, _, b, _ in nodes() if t in ("Tous les films", "Favoris", "Historique", "Derniers ajouts") and b[1] < h * 0.85)]
    dit("Historique sous Favoris", ["Tous les films", "Favoris", "Historique", "Derniers ajouts"], cats[-4:])
    shot("hi_vide", 0)
    if PHONE:
        key("back", wait=1)
    # Deux films regardés, un troisième lancé par erreur
    for t in ("Oblivion", "Inception"):
        fiche_film(t)
        lancer_lecture()
        regarder()
    fiche_film("Edge of Tomorrow")
    lancer_lecture()
    quitter()
    historique("Films")
    dit("le dernier regardé en premier", ["Inception", "Oblivion"], affiches("Inception", "Oblivion", "Edge of Tomorrow"))
    dit("date", "Aujourd'hui", legende("Inception"))
    shot("hi_films", 0)
    # Reprendre depuis l'historique : le film repasse en tête
    ouvrir_carte("Oblivion")
    lancer_lecture()
    regarder()
    key("back", wait=3.5)
    dit("repris : repasse en tête", ["Oblivion", "Inception"], affiches("Inception", "Oblivion"))
    if TV:
        s, c = where("après avoir repris un film"), carte("Oblivion")
        dit("sélection sur ce film", True, bool(s and c and s[1] == c[0]))
    # Séries : le dernier épisode est écrit
    ouvrir("Séries")
    loupe("Chercher dans Séries")
    chercher("zz essai")
    ouvrir_carte("Zz essai des fins", wait=6)
    choisir("Regarder · S1 É1", exact=True, wait=9)
    regarder()
    historique("Séries")
    dit("série et épisode", "S1 É1 · Aujourd'hui", legende("Zz essai des fins"))
    shot("hi_series", 0)
    # Loupe : seulement dans l'historique
    ouvrir("Films")
    loupe("Chercher dans Films" if PHONE else "Chercher dans l'historique")
    chercher("edge of")
    dit("cherche dans l'historique seulement", True, vu("Aucun résultat pour « edge of » dans « Historique »"))
    chercher("oblivion")
    dit("trouvé dans l'historique", True, carte("Oblivion") is not None)
    fermer_recherche()
    # Retirer un titre
    ouvrir_carte("Oblivion", long=True, wait=1.5)
    dit("appui long : retirer", True, vu("Retirer de l'historique", True))
    shot("hi_menu", 0)
    choisir("Retirer de l'historique", exact=True, wait=2)
    dit("retiré", ["Inception"], affiches("Inception", "Oblivion"))
    if TV:
        s, c = where("après avoir retiré un film"), carte("Inception")
        dit("sélection sur le voisin", True, bool(s and c and s[1] == c[0]))
    # Appli relancée
    key("home", wait=2)
    fermer_appli()
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
    historique("Films")
    dit("gardé après fermeture", ["Inception"], affiches("Inception", "Oblivion"))
    # Beaucoup de titres, dates différentes
    fermer_appli()
    t, jour = int(time.time() * 1000), 86_400_000
    films = [f"movie:x:{5001 + k}" for k in range(20)]
    ecrire_historique([f"{t - k * 7 * 3_600_000}||{f}" for k, f in enumerate(films[:16])] + [f"0||{f}" for f in films[16:]] + ["0||movie:x:999999"] + [f"{t - 3 * jour}|S2 É7|series:x:7001", f"0||series:x:7002"])
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
    historique("Films")
    notes = [x for x in textes() if x in ("Aujourd'hui", "Hier") or re.match(r"(Lun|Mar|Mer|Jeu|Ven|Sam|Dim)\. \d", x)]
    print("dates affichées :", notes, flush=True)
    if not PHONE:
        f = find("Chercher dans l'historique", True)
        print("loupe de l'historique :", f, "écran :", size(), flush=True)
    dit("hier", True, "Hier" in notes)
    shot("hi_dates", 0)
    if TV:
        go("Effacer", exact=True)
        where("Effacer")
        key("left", wait=1)
        s = where("◀ depuis Effacer")
        dit("◀ depuis Effacer : la catégorie", True, sur_categorie("Historique", s))
    historique("Séries")
    shot("hi_dates_series", 0)
    # Version d'avant : l'historique part de ce que l'appli savait déjà
    fermer_appli()
    print(sh(f"run-as {PKG} rm shared_prefs/historique.xml 2>&1").strip(), flush=True)
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
    historique("Films")
    dit("première fois : films déjà commencés", ["Oblivion", "Inception"], affiches("Inception", "Oblivion"))
    shot("hi_premiere_fois", 0)
    historique("Séries")
    dit("première fois : série déjà commencée", "S1 É1 · Aujourd'hui", legende("Zz essai des fins"))
    # Effacer
    historique("Films")
    choisir("Effacer", exact=True)
    dit("confirmation", True, vu("Effacer l'historique des films"))
    shot("hi_effacer", 0)
    choisir("Non, garder", exact=True)
    dit("non : rien n'est effacé", ["Oblivion", "Inception"], affiches("Inception", "Oblivion"))
    choisir("Effacer", exact=True)
    choisir("Effacer", exact=True, index=-1, wait=2)
    dit("effacé", True, vu("Aucun film regardé"))
    if TV:
        s = where("après avoir effacé")
        dit("sélection sur la catégorie", True, sur_categorie("Historique", s))
    historique("Séries")
    dit("celui des séries reste", True, carte("Zz essai des fins") is not None)
    ouvrir("Accueil", wait=2)
    for _ in range(14):  # rangée plus bas dans l'accueil
        if vu("Reprendre la lecture"):
            break
        key("down", wait=0.6) if TV else scroll(0.4)
    dit("« Reprendre la lecture » reste", True, vu("Reprendre la lecture", essais=2))
    fermer_appli()
    rouvrir(60)
    if vu("Plus tard", True, essais=4):
        choisir("Plus tard", exact=True)
    historique("Films")
    dit("toujours vide après fermeture", True, vu("Aucun film regardé"))
    crashed()
