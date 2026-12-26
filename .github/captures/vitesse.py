# Vitesse d'affichage de l'accueil avec une grosse playlist (chargé par scenario.py, qui fournit les outils).
# PARTIE=vitesse,<versions> : ex. vitesse,v1.0.100,v1.0.106,essai (« essai » : la version compilée sur cette branche, optimisée
# comme celle qu'on publie). Ajouter « trace » pour voir où passe le temps, « lent » pour un fournisseur qui répond en 1,5 s et envoie 4 Mo/s, et une playlist de la veille.
import statistics

from PIL import ImageChops, ImageStat

V = "/data/local/tmp/v"
# Zones de l'accueil (fractions de l'écran) : le menu de gauche, l'image à la une, et la première rangée d'affiches
ZONES = {"menu": (0.01, 0.10, 0.13, 0.60), "image": (0.55, 0.06, 0.95, 0.40), "affiches": (0.25, 0.80, 0.95, 0.92)}


def photos(duree, pause):
    """Ferme l'appli, la rouvre et photographie l'écran sans arrêt : [(ms depuis l'ouverture, image réduite)], et le journal."""
    sh(f"am force-stop {PKG}")
    time.sleep(2.5)
    sh("logcat -c")
    open("/tmp/v.sh", "w").write(f"""rm -rf {V}; mkdir -p {V}; cd {V}
am start -n {PKG}/.MainActivity > /dev/null 2>&1 &
i=1000; fin=$(( $(date +%s) + {duree} ))
while [ $(date +%s) -lt $fin ]; do i=$((i+1)); echo $i $(date +%s%N) >> temps; screencap $i.raw; sleep {pause}; done
""")
    adb("push", "/tmp/v.sh", "/data/local/tmp/v.sh")
    sh("sh /data/local/tmp/v.sh", timeout=duree + 60)
    journal = sh("logcat -d -v epoch -s ActivityTaskManager:I Chrono:I AndroidRuntime:E", timeout=60)
    subprocess.run(["rm", "-rf", "/tmp/v"])
    adb("pull", V, "/tmp/v", timeout=300)
    sh(f"rm -rf {V}")
    depart = [float(x.split()[0]) for x in journal.splitlines() if "START u0" in x and PKG in x]
    vues = []
    for l in open("/tmp/v/temps"):
        i, t = l.split()
        d = open(f"/tmp/v/{i}.raw", "rb").read()
        w, h = int.from_bytes(d[:4], "little"), int.from_bytes(d[4:8], "little")
        im = Image.frombuffer("RGBA", (w, h), d[len(d) - w * h * 4:], "raw", "RGBA", 0, 1).convert("RGB")
        vues.append((int(t) / 1e6 - depart[0] * 1000, im.resize((480, round(480 * h / w)), Image.BOX)))
    subprocess.run(["rm", "-rf", "/tmp/v"])
    return vues, journal, depart[0]


def couper(im, zone):
    w, h = im.size
    x1, y1, x2, y2 = ZONES[zone]
    return im.crop((int(w * x1), int(h * y1), int(w * x2), int(h * y2))).convert("L")


def relief(im, zone):
    """Contraste d'une zone : presque nul tant que rien n'y est dessiné."""
    return ImageStat.Stat(couper(im, zone)).stddev[0]


def ecart(im, fin, zone):
    """Différence moyenne avec la dernière photo (0 : identique)."""
    return ImageStat.Stat(ImageChops.difference(couper(im, zone), couper(fin, zone))).mean[0]


def mesurer(version, etat, k, duree=9, pause=0.03):
    vues, journal, t0 = photos(duree, pause)
    m = re.search(r"Displayed .*?" + re.escape(PKG) + r".*?: \+(?:(\d+)s)?(\d+)ms", journal)
    fin = vues[-1][1]
    def quand(test, depuis=0):
        return next((round(t) for t, im in vues if t >= depuis and test(im)), None)
    r = {"ouverte": int(m[1] or 0) * 1000 + int(m[2]) if m else None}
    r["menu"] = quand(lambda im: ecart(im, fin, "menu") < 4)
    # L'image à la une change toutes les 8 s : on la reconnaît à son contraste, une fois l'appli à l'écran
    r["image"] = quand(lambda im: relief(im, "image") > 9, r["menu"] or 0)
    r["affiches"] = quand(lambda im: ecart(im, fin, "affiches") < 8, r["menu"] or 0)
    r["tout"] = quand(lambda im: ecart(im, fin, "affiches") < 2 and relief(im, "image") > 9, r["menu"] or 0)
    for l in journal.splitlines():
        c = re.search(r" Chrono *: (\d+) ms \| (.*)", l)
        if c:
            print("   ", c[1], "ms |", c[2], flush=True)
            for mot in ("playlist prête", "guide chargé", "rangées recalculées", "titres indexés"):
                if c[2].startswith(mot):
                    r.setdefault(mot, int(c[1]))
        if "FATAL" in l:
            print("!!! PLANTAGE", l, flush=True)
    print("VITESSE |", version, "|", etat, "| lancement", k, "|", " | ".join(f"{a} {b}" for a, b in r.items()), "|", len(vues), "photos", flush=True)
    if k == 1:
        global n_shot
        for nom in ("menu", "image", "tout", None):
            t = r.get(nom) if nom else vues[-1][0]
            im = next((im for x, im in vues if t is not None and x >= t - 1), None)
            if im:
                n_shot += 1
                im.save(f"{OUT}/{MODE}_{n_shot:02d}_{slug(version)}_{slug(etat)}_{nom or 'fin'}.jpg", quality=60)
    return r


def tracer(version, secs=6):
    """Où passe le temps à l'ouverture : ce que fait chaque fil de l'appli (journal d'Android), étape par étape."""
    sh(f"am force-stop {PKG}")
    time.sleep(3)
    with open("/tmp/trace.txt", "w") as f:
        p = subprocess.Popen(["adb", "shell", f"atrace -t {secs} -b 60000 -a {PKG} gfx view am dalvik res sched"], stdout=f, stderr=subprocess.DEVNULL)
        time.sleep(1.5)
        sh(f"am start -n {PKG}/.MainActivity")
        p.wait(timeout=secs + 90)
    rx = re.compile(r"^\s*(.+)-(\d+)\s+\(?\s*([\d-]+)?\)?\s*\[(\d+)\]\s+\S+\s+([\d.]+): (\w+): (.*)$")
    piles, fil, faits, cpu, dernier = {}, {}, [], {}, {}
    pids = set(sh(f"pidof {PKG}").split())
    debut = None
    for l in open("/tmp/trace.txt", errors="replace"):
        m = rx.match(l)
        if not m:
            continue
        nom, tid, tgid, coeur, t, ev, reste = m[1], m[2], m[3], m[4], float(m[5]) * 1000, m[6], m[7]
        if ev == "sched_switch":
            a = re.search(r"prev_pid=(\d+)", reste)
            b = re.search(r"next_comm=(.*?) next_pid=(\d+)", reste)
            if coeur in dernier:
                q, t0 = dernier[coeur]
                cpu.setdefault(q, []).append((t0, t))
            if b:
                dernier[coeur] = (b[2], t)
                fil.setdefault(b[2], b[1])
        elif ev == "tracing_mark_write" and reste[:2] in ("B|", "E|", "E"):
            if reste[0] == "B":
                _, pid, quoi = reste.split("|", 2)
                if pid in pids:
                    fil[tid] = nom.strip()
                    debut = debut or t
                    piles.setdefault(tid, []).append((quoi, t))
            elif piles.get(tid):
                quoi, t0 = piles[tid].pop()
                faits.append((tid, t0, t - t0, len(piles[tid]), quoi))
    if debut is None:
        print("trace vide", flush=True)
        return
    principal = next(iter(pids), "")
    print(f"TRACE | {version} | fil principal, étapes de plus de 6 ms (début, durée)", flush=True)
    for tid, t0, d, prof, quoi in sorted(x for x in faits if x[0] == principal):
        if d >= 6 and prof <= 9:
            print(f"  {t0 - debut:6.0f} {d:6.0f}  {'  ' * prof}{quoi[:110]}", flush=True)
    print("TRACE | travail de l'appli en arrière-plan (début, durée)", flush=True)
    for tid, t0, d, prof, quoi in sorted(faits, key=lambda x: x[1]):
        if quoi.split()[0] in ("lecture", "index", "noms", "derniers", "rangées", "fichier", "guide", "titres"):
            print(f"  {t0 - debut:6.0f} {d:6.0f}  {fil.get(tid, tid)}-{tid} {quoi}", flush=True)
    print("TRACE | les autres fils : total par étape", flush=True)
    tot = {}
    for tid, t0, d, prof, quoi in faits:
        if tid != principal:
            k = (fil.get(tid, tid), re.sub(r"\d[\d.x]+", "#", quoi)[:80])
            n, x = tot.get(k, (0, 0))
            tot[k] = (n + 1, x + d)
    for (f, q), (n, x) in sorted(tot.items(), key=lambda e: -e[1][1])[:28]:
        print(f"  {x:7.0f} ms  {n:4d} fois  {f} : {q}", flush=True)
    miens = {tid for tid, *_ in faits}
    for fenetre in (1000, 2000, 3000, 4500):
        c = {q: sum(max(0, min(b, debut + fenetre) - max(a, debut)) for a, b in v) for q, v in cpu.items()}
        top = sorted(((x, q) for q, x in c.items() if q != "0"), reverse=True)[:12]
        print(f"TRACE | processeur dans les {fenetre} premières ms :", ", ".join(f"{fil.get(q, q)}{'*' if q in miens else ''} {x:.0f}" for x, q in top), flush=True)


def connexion(user):
    """Ajoute la playlist de l'utilisateur d'essai, sans la trier."""
    if wait_for("Plus tard", 15):
        choisir("Plus tard", exact=True)
    if TV:
        key("down", "down")
        field("10.0.2.2:8080")
        key("down", "ok", wait=1)
        field(user)
        key("down")
        field("secret")
        go("Se connecter", ok=True)
    else:
        for champ, texte in (("Adresse du serveur", "10.0.2.2:8080"), ("Nom d'utilisateur", user), ("Mot de passe", "secret")):
            tap(champ, exact=champ == "Mot de passe")
            type_text(texte)
            key("back")
        tap("Se connecter")
    if not wait_for("Trier maintenant", 300):
        shot("connexion_ratee", 0)
    choisir("Plus tard", exact=True, wait=3)
    wait_for("Top 10", 120)
    time.sleep(40)  # listes de TMDB et affiches enregistrées pour les lancements suivants


def essai_vitesse():
    versions = [p for p in PARTS if p == "essai" or p.startswith("v1.")] or ["v1.0.106", "essai"]
    user = "lent" if "lent" in PARTS else "gros"
    # Écran plus petit, même mise en page : l'appareil simulé n'a pas de carte graphique, elle fausserait les mesures
    sh("wm size 1280x720; wm density 213" if TV else "wm size 1200x768; wm density 160" if not PHONE else "wm size 540x1200; wm density 210")
    bilan = {}
    for version in versions:
        apk = "app-release.apk" if version == "essai" else f"/tmp/{version}.apk"
        if version != "essai":
            subprocess.run(["curl", "-sL", "-o", apk, f"https://github.com/RazHalpox/iptv-tablette/releases/download/{version}/Nexora.apk"], check=True)
        sh("settings put global http_proxy :0")
        adb("uninstall", PKG)
        print(version, adb("install", "-g", apk, timeout=240).strip(), flush=True)
        start()
        connexion(user)
        shot(slug(version) + "_accueil", 0)
        # À partir d'ici, plus d'internet (faux relais) : ni fenêtre de mise à jour, ni attente due à TMDB. Le fournisseur répond toujours.
        sh("settings put global http_proxy 10.0.2.2:8080")
        for etat in ("après une mise à jour", "code compilé"):
            if etat == "code compilé":
                print(sh(f"cmd package compile -m speed-profile -f {PKG}", timeout=240).strip(), flush=True)
            else:
                sh(f"cmd package compile --reset {PKG}", timeout=120)
            time.sleep(4)
            if "trace" in PARTS:
                tracer(f"{version} {etat}")
                tracer(f"{version} {etat} (2)")
                continue
            if user == "gros" or etat == "code compilé":
                bilan[version, etat] = [mesurer(version, etat, k) for k in range(1, 5)]
        if user == "lent" and not TV:
            adb("root")
            time.sleep(4)
            adb("wait-for-device")
            sh("settings put global auto_time 0")
            for k in (1, 2):
                sh(f"am force-stop {PKG}")
                sh("date @$(( $(date +%s) + 46800 ))")  # 13 h plus tard : la playlist enregistrée est périmée
                bilan.setdefault((version, "playlist de la veille"), []).append(mesurer(version, "playlist de la veille", k, 75, 0.35))
                time.sleep(30)
    print("BILAN (médianes, en ms)", flush=True)
    for (version, etat), rs in bilan.items():
        def med(c):
            x = [r[c] for r in rs if r.get(c) is not None]
            return round(statistics.median(x)) if x else None
        print("BILAN |", version, "|", etat, "|", " | ".join(f"{c} {med(c)}" for c in dict.fromkeys(c for r in rs for c in r)), flush=True)
    sh("settings put global http_proxy :0")
