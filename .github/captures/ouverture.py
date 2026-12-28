# L'accueil de la dernière fois s'affiche dès l'ouverture, quoi que fasse le fournisseur (chargé par scenario.py).
# À demander : PARTIE=ouverture.
import urllib.parse
import urllib.request
import xml.sax.saxutils as sax

CACHE = "files/cache"


def fournisseur(**k):
    urllib.request.urlopen("http://127.0.0.1:8080/essai?" + urllib.parse.urlencode(k), timeout=20).read()


def liste(action, user="essai"):
    u = f"http://127.0.0.1:8080/player_api.php?username={user}&password=secret&action={action}"
    return json.loads(urllib.request.urlopen(u, timeout=60).read())


def appli(cmd):
    return sh(f"run-as {PKG} sh -c '{cmd}'")


def regler(**k):
    """Change des réglages dans le fichier de l'appli (fermée). Valeur : texte, nombre ou ensemble de textes ; None : retire."""
    x = sh(f"run-as {PKG} cat shared_prefs/reglages.xml")
    for nom, v in k.items():
        x = re.sub(rf'\s*<(string|int|boolean) name="{nom}"[^>]*?(/>|>.*?</\1>)|\s*<set name="{nom}"\s*/>|\s*<set name="{nom}">.*?</set>', "", x, flags=re.S)
        if v is None:
            continue
        n = f'<boolean name="{nom}" value="{str(v).lower()}" />' if isinstance(v, bool) else f'<int name="{nom}" value="{v}" />' if isinstance(v, int) else f'<string name="{nom}">{sax.escape(v)}</string>' if isinstance(v, str) else \
            f'<set name="{nom}">' + "".join(f"<string>{sax.escape(e)}</string>" for e in v) + "</set>"
        x = x.replace("</map>", n + "</map>")
    open("/tmp/reglages.xml", "w").write(x)
    adb("push", "/tmp/reglages.xml", "/data/local/tmp/reglages.xml")
    sh("chmod 644 /data/local/tmp/reglages.xml")
    sh(f"run-as {PKG} cp /data/local/tmp/reglages.xml shared_prefs/reglages.xml")


def fermer_appli():
    key("home", wait=2)
    sh(f"am force-stop {PKG}")
    time.sleep(1)


def sans_playlist():
    """Efface la playlist enregistrée : ce qui s'affiche ensuite ne peut venir que de l'accueil enregistré."""
    appli(f"rm -f {CACHE}/*_catalog.bin {CACHE}/*.json {CACHE}/*.m3u")


def rouvrir(secs=20):
    """Rouvre l'appli ; secondes avant de voir l'accueil (None : jamais)."""
    sh(f"am start -n {PKG}/.MainActivity")
    t = time.time()
    while time.time() - t < secs:
        if find("Top 10"):
            return round(time.time() - t, 1)
    return None


def sans_internet(oui=True):
    """Plus d'internet, sauf le fournisseur (faux relais) : la version d'essai ne se voit plus proposer la version publiée."""
    sh("settings put global http_proxy " + ("10.0.2.2:8080" if oui else ":0"))


def titres_accueil(pas=14):
    """Tous les titres montrés par l'accueil, de haut en bas."""
    vus = set()
    if TV:
        key("right", wait=1)
    for _ in range(pas):
        vus |= {x.replace("\n", " ") for t, d, _, _ in nodes() for x in (t, d) if x}
        if TV:
            key("down", wait=0.7)
        else:
            scroll(0.45, wait=0.5)
    return vus


def essai_reprise():
    """Données laissées par la version publiée, reprises par la version d'essai (les deux n'ont pas la même signature : on les recopie)."""
    adb("root")
    time.sleep(4)
    adb("wait-for-device")
    subprocess.run(["curl", "-sL", "-o", "/tmp/publiee.apk", "https://github.com/RazHalpox/iptv-tablette/releases/latest/download/Nexora.apk"], check=True)
    adb("uninstall", PKG)
    print(adb("install", "-g", "/tmp/publiee.apk", timeout=240).strip(), flush=True)
    start()
    connexion("essai")
    fermer_appli()
    d, s = f"/data/data/{PKG}", "/data/local/tmp/sauve"
    sh(f"rm -rf {s}; mkdir {s}; cp -r {d}/files {d}/shared_prefs {s}/")
    print("données de la version publiée :", sh(f"ls -la {s}/files {s}/files/cache"), flush=True)
    adb("uninstall", PKG)
    print(adb("install", "-g", "app-debug.apk", timeout=240).strip(), flush=True)
    u = sh(f"stat -c %u {d}").strip()
    sh(f"rm -rf {d}/files {d}/shared_prefs; cp -r {s}/files {s}/shared_prefs {d}/; chown -R {u}:{u} {d}/files {d}/shared_prefs; restorecon -R {d}")
    # Le fournisseur ne répond pas : tout vient de ce que la version publiée avait enregistré
    sans_internet()
    fournisseur(muet=1)
    s = rouvrir(40)
    print("premier lancement après la mise à jour :", s, "s", flush=True)
    dit("accueil repris de la version précédente", True, s is not None)
    shot("re_accueil", 0)
    ouvrir("TV en direct", wait=3)
    dit("chaînes reprises de la version précédente", True, vu("Une FHD", essais=4))
    shot("re_tv", 0)
    ouvrir("Films", wait=3)
    dit("films repris de la version précédente", True, any("(" in t for t in textes()))
    dit("ancien fichier effacé", False, "accueil_instantane" in appli("ls files"))
    fermer_appli()
    s = rouvrir()
    print("lancement suivant :", s, "s", flush=True)
    dit("lancement suivant", True, s is not None)
    fournisseur(muet=0)
    sans_internet(False)
    crashed()


def verifier(cas, attendu, vu):
    """Comme dit(), avec une photo et les textes de l'écran quand ça ne va pas."""
    dit(cas, attendu, vu)
    if attendu != vu:
        print("   à l'écran :", textes()[:14], flush=True)
        shot("ecart_" + slug(cas)[:40], 0)


def essai_ouverture():
    scope = next((f.split("_")[0] for f in appli(f"ls {CACHE}").split() if f.endswith("_catalog.bin")), "")
    print("fichiers :", appli(f"ls -la {CACHE}"), flush=True)
    fermer_appli()
    sans_internet()
    regler(favoris={"live:x:1001", "live:x:1005", "movie:x:5001", "series:x:7001"})
    print("premier affichage avec la playlist :", rouvrir(60), "s", flush=True)
    time.sleep(6)
    verifier("accueil enregistré", True, f"{scope}_accueil.bin" in appli(f"ls {CACHE}"))

    # 1. Fournisseur qui ne répond plus, et playlist effacée : il ne reste que l'accueil enregistré
    fermer_appli()
    sans_playlist()
    fournisseur(muet=1)
    s = rouvrir()
    print("fournisseur muet, sans playlist :", s, "s", flush=True)
    verifier("fournisseur muet : l'accueil est là", True, s is not None)
    shot("ou_muet", 0)
    verifier("pas de message d'attente par-dessus", False, vu("Chargement"))
    vus = titres_accueil(26)
    verifier("chaînes favorites sur l'accueil", [True, True], ["FR - Une FHD" in vus, "FR - Six FHD" in vus])
    verifier("« Ma liste » sur l'accueil", True, "Ma liste" in vus)
    shot("ou_muet_bas", 0)
    # La fiche d'un film s'ouvre sans la playlist (appli rouverte : au bout de 90 s sans réponse, elle affiche une erreur)
    fermer_appli()
    rouvrir()
    choisir("Plus d'infos", wait=4)
    verifier("fiche ouverte sans la playlist", True, vu("aux favoris", essais=2) or vu("des favoris"))  # (le film mis en avant peut être un favori)
    shot("ou_fiche", 0)
    key("back", wait=2)
    ouvrir("Favoris", wait=2)
    verifier("Favoris : attend la playlist", [True, False], [vu("Chargement de ta playlist"), vu("Pas encore de favoris")])
    if TV:  # à la télécommande, on arrive ici après les 90 s
        fermer_appli()
        rouvrir()
    ouvrir("TV en direct", wait=2)
    verifier("TV en direct : attend la playlist", True, vu("Chargement de ta playlist"))
    shot("ou_tv_attend", 0)
    fournisseur(muet=0)
    verifier("le fournisseur répond : les chaînes arrivent", True, wait_for("Une FHD", 60))
    shot("ou_tv", 1)

    # 2. Catégories masquées ou verrouillées depuis : l'accueil enregistré ne doit rien en montrer
    def categories(l):
        out = {}
        for r in l:
            out.setdefault(r["name"], set()).add(r["category_id"])
        return out

    # Deux films peuvent porter le même nom (« Le Grinch » de 2000 et celui de 2018) : caché seulement s'ils le sont tous
    films, series = categories(liste("get_vod_streams")), categories(liste("get_series"))

    def cache(t):
        return films.get(t) == {"20"} or series.get(t) == {"30"}

    time.sleep(8)
    fermer_appli()
    regler(**{f"masquees_movie__{scope}": {"20"}, f"verrou_series__{scope}": {"30"}, f"verrou_live__{scope}": {"1"}, "code_parental": "4321"})
    sans_playlist()
    fournisseur(muet=1)
    verifier("accueil affiché avec des catégories cachées", True, rouvrir() is not None)
    vus = titres_accueil()
    interdits = [t for t in vus if cache(t)]
    permis = [t for t in vus if (t in films or t in series) and not cache(t)]
    print("noms portés par plusieurs films :", {t: sorted(films[t]) for t in vus if len(films.get(t, ())) > 1}, flush=True)
    verifier("rien de masqué ni de verrouillé", [], interdits[:5])
    verifier("le reste est là", True, len(permis) >= 10)
    verifier("chaînes verrouillées absentes", [False, False], ["FR - Une FHD" in vus, "FR - Six FHD" in vus])
    shot("ou_caches", 0)
    fournisseur(muet=0)
    time.sleep(6)
    fermer_appli()
    regler(**{f"masquees_movie__{scope}": None, f"verrou_series__{scope}": None, f"verrou_live__{scope}": None, "code_parental": None})
    verifier("retour à la normale", True, rouvrir(60) is not None)
    time.sleep(10)

    # 3. Playlist de la veille : l'accueil et les chaînes tout de suite, la nouvelle version ensuite, sans relancer
    def vieillir():
        fermer_appli()
        t = int(float(sh("date +%s").strip())) - 13 * 3600
        d = sh(f"date -d @{t} +%Y%m%d%H%M.%S").strip()
        appli(f"for f in {CACHE}/*.json {CACHE}/*.xml {CACHE}/*_catalog.bin; do touch -t {d} $f; done")

    def age():
        return int(float(sh("date +%s").strip())) - int(appli(f"stat -c %Y {CACHE}/{scope}_live.json").strip() or 0)

    vieillir()
    print("âge de la playlist :", age(), "s", flush=True)
    fournisseur(panne=1)
    s = rouvrir()
    print("playlist de la veille, fournisseur en panne :", s, "s", flush=True)
    verifier("fournisseur en panne : l'accueil est là", True, s is not None)
    ouvrir("TV en direct", wait=2)
    verifier("fournisseur en panne : les chaînes aussi", True, vu("Une FHD", essais=4))
    time.sleep(6)
    verifier("fournisseur en panne : pas de message d'erreur", False, vu("Impossible"))
    shot("ou_panne", 0)
    fermer_appli()
    fournisseur(panne=0, refus=1)
    rouvrir()
    time.sleep(8)
    ouvrir("TV en direct", wait=2)
    verifier("abonnement refusé : la playlist enregistrée reste", True, vu("Une FHD", essais=4))
    fermer_appli()
    rouvrir()
    ouvrir("TV en direct", wait=2)
    verifier("abonnement refusé : elle est toujours là ensuite", True, vu("Une FHD", essais=4))
    vieillir()
    fournisseur(refus=0, ajout=1)
    s = rouvrir()
    print("playlist de la veille :", s, "s", flush=True)
    verifier("playlist de la veille : l'accueil est là", True, s is not None)
    ouvrir("Films", wait=2)
    neuf = False
    for _ in range(20):
        if vu("Zz Film tout neuf"):
            neuf = True
            break
        time.sleep(2)
    verifier("la nouvelle version remplace l'ancienne pendant qu'on regarde", True, neuf)
    verifier("fichiers à jour", True, 0 <= age() < 600)
    shot("ou_film_neuf", 0)
    fournisseur(ajout=0)

    # 4. Accueil enregistré abîmé ou coupé : on repart de la playlist
    for cas, cmd in (("illisible", "head -c 5000 /dev/urandom > {f}"), ("coupé", "head -c 20000 {f} > {f}.x; mv {f}.x {f}")):
        time.sleep(5)
        fermer_appli()
        appli(cmd.format(f=f"{CACHE}/{scope}_accueil.bin"))
        verifier(f"accueil enregistré {cas}", True, rouvrir(40) is not None)
        crashed()

    # 5. Deux playlists : chacune son accueil
    time.sleep(6)
    fermer_appli()
    x = sh(f"run-as {PKG} cat shared_prefs/reglages.xml")
    une = json.loads(sax.unescape(re.search(r'<string name="playlists">(.*?)</string>', x, re.S)[1], {"&quot;": '"'}))
    autre = json.loads(une[0]) if isinstance(une[0], str) else dict(une[0])
    autre.update(user="gros", name="Grosse")
    regler(playlists=json.dumps([une[0], json.dumps(autre) if isinstance(une[0], str) else autre]))
    rouvrir()

    def activer(n):
        reglages("Listes de lecture")
        if TV:
            where(f"listes de lecture, vers la playlist {n}")
            shot(f"ou_listes_{n}", 0)
            key("up", "up", "up", "up", wait=0.4)
            where("après quatre fois ▲")
        choisir("Activer", exact=True, wait=1)
        t = time.time()
        ouvrir("Accueil", wait=0)
        while time.time() - t < 150 and not find("Top 10"):
            pass
        print(f"passage à la playlist {n} : {time.time() - t:.1f} s", flush=True)
        return find("Top 10") != []

    verifier("deuxième playlist", True, activer(2))
    time.sleep(12)
    shot("ou_playlist_2", 0)
    verifier("retour à la première", True, activer(1))
    shot("ou_playlist_1", 1)
    vus = titres_accueil(26 if TV else 8)
    verifier("ses chaînes favorites", True, "FR - Une FHD" in vus)
    sans_internet(False)
    crashed()


def reste_sur_logo():
    """L'appli n'a rien affiché : que fait son programme ?"""
    adb("root")
    time.sleep(3)
    pid = sh(f"pidof {PKG}").strip()
    print(f"resté sur le logo, programme {pid or 'arrêté'}", flush=True)
    shot("la_bloque", 0)
    if pid:
        print(sh(f"debuggerd -j {pid} 2>&1 | head -90", timeout=30), flush=True)
        print(sh(f"debuggerd -b {pid} 2>&1 | grep -A14 -E 'RenderThread|sysTid={pid},' | head -60", timeout=30), flush=True)
    print(sh(f"dumpsys activity activities | grep -iE '{PKG}' | head -12"), flush=True)
    print(sh(f"logcat -d -v time | grep -iE '{PKG}|ActivityManager|ActivityTaskManager|{pid or 'zygote'}' | tail -60"), flush=True)


def essai_lancements():
    """L'appli s'ouvre-t-elle à chaque fois ? (données effacées puis relancée, 24 fois). Si elle reste sur son logo : ce que fait son programme."""
    print("administrateur :", adb("root").strip(), flush=True)
    time.sleep(3)
    durees = []
    for k in range(24):
        sh(f"am force-stop {PKG}")
        if k % 2 == 0:
            sh(f"pm clear {PKG}")
        if k % 4 >= 2:
            time.sleep(2)  # une fois sur deux, sans laisser au système le temps de finir l'arrêt
        t = time.time()
        sh(f"am start -n {PKG}/.MainActivity")
        ok = False
        while time.time() - t < 45 and not ok:
            ok = bool(find("Ajouter") or find("Nouvelle version") or find("Playlist"))
        durees.append(round(time.time() - t, 1))
        if ok:
            continue
        print("lancement", k + 1, end=" : ")
        reste_sur_logo()
    dit("24 lancements", True, all(d < 45 for d in durees))
    print("durées :", durees, flush=True)
    crashed()
