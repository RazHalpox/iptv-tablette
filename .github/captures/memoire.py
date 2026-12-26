# Mémoire de l'appli à l'ouverture, avec une playlist de la veille à mettre à jour (chargé par scenario.py). Tablette seulement.
# PARTIE=memoire,<versions>[,enorme][,petit] : « enorme » : 45 000 chaînes, 180 000 films, 45 000 séries (15 000, 60 000 et
# 15 000 sinon) ; « petit » : appareil qui n'accorde que 256 Mo à une appli.


def memoire(version, etat, duree):
    """Ouvre l'appli et suit sa mémoire (Mo) : le plus haut niveau vu, et ce qui restait après chaque ménage d'Android."""
    sh(f"am force-stop {PKG}")
    time.sleep(2)
    sh("logcat -c")
    sh(f"am start -n {PKG}/.MainActivity")
    t = time.time()
    haut, accueil, suivi = 0, None, []
    while time.time() - t < duree:
        m = re.search(r"^\s*Dalvik Heap\s+([\d ]+)$", sh(f"dumpsys meminfo {PKG}"), re.M)
        if m:
            n = int(m[1].split()[-2]) // 1024
            haut = max(haut, n)
            suivi.append(f"{time.time() - t:.0f}s:{n}")
        if accueil is None and find("Top 10"):
            accueil = round(time.time() - t, 1)
        time.sleep(0.6)
    journal = sh("logcat -d -v epoch", timeout=90)
    depart = next((float(x.split()[0]) for x in journal.splitlines() if "START u0" in x and PKG in x), 0)
    apres = [(float(l.split()[0]) - depart, int(m[1]) // (1 if m[2] == "MB" else 1024)) for l in journal.splitlines()
             for m in [re.search(r"GC freed .*?, (\d+)(KB|MB)/\d+(?:KB|MB), paused", l)] if m and "iptvtablet" in l]
    reperes = {}
    for l in journal.splitlines():
        c = re.search(r" Chrono *: (\d+) ms \| (.*)", l)
        if c:
            reperes.setdefault(re.sub(r" :.*", "", c[2]), round(int(c[1]) / 1000, 1))
        if "FATAL EXCEPTION" in l or "OutOfMemoryError" in l:
            print("!!! PLANTAGE", l[:260], flush=True)
    vivante = bool(sh(f"pidof {PKG}").strip())
    print(f"MEMOIRE | {version} | {etat} | plus haut {haut} | après ménage {max((n for _, n in apres), default=None)} | accueil {accueil} s"
          f" | {'ouverte' if vivante else 'FERMÉE'} | " + " | ".join(f"{a} {b}" for a, b in reperes.items()), flush=True)
    print("   suivi :", " ".join(suivi), flush=True)
    print("   ménages :", " ".join(f"{a:.0f}s:{n}" for a, n in apres), flush=True)
    shot(f"mem_{version}_{etat}", 0)


def essai_memoire():
    versions = [p for p in PARTS if p == "essai" or p.startswith("v1.")] or ["v1.0.106", "essai"]
    adb("root")
    time.sleep(4)
    adb("wait-for-device")
    if "petit" in PARTS:
        # Android redémarré avec la mémoire que les petits boîtiers accordent à une appli
        sh("setprop dalvik.vm.heapsize 256m; setprop dalvik.vm.heapgrowthlimit 128m; setprop sys.boot_completed 0; stop")
        time.sleep(4)
        sh("start")
        for _ in range(60):
            time.sleep(3)
            if sh("getprop sys.boot_completed").strip() == "1" and "mCurrentFocus=Window" in sh("dumpsys window"):
                break
        time.sleep(15)
        sh("wm dismiss-keyguard; input keyevent 82; input keyevent 3")
        time.sleep(5)
    print("mémoire accordée à une appli :", sh("getprop dalvik.vm.heapsize").strip(), "| sans demande :", sh("getprop dalvik.vm.heapgrowthlimit").strip(), flush=True)
    sh("wm size 1200x768; wm density 160")
    fois = 3 if "enorme" in PARTS else 1
    for version in versions:
        fournisseur(fois=fois, ajout=0)
        apk = "app-release.apk" if version == "essai" else f"/tmp/{version}.apk"
        if version != "essai":
            subprocess.run(["curl", "-sL", "-o", apk, f"https://github.com/RazHalpox/iptv-tablette/releases/download/{version}/Nexora.apk"], check=True)
        sh("settings put global http_proxy :0")
        adb("uninstall", PKG)
        print(version, adb("install", "-g", apk, timeout=240).strip(), flush=True)
        start()
        connexion("gros")
        sh("settings put global http_proxy 10.0.2.2:8080")
        time.sleep(20)
        print(sh(f"ls -la /data/data/{PKG}/files/cache"), flush=True)
        memoire(version, "même jour", 40)
        sh("settings put global auto_time 0")
        for k in (1, 2):
            sh(f"am force-stop {PKG}")
            # Une chaîne, un film et une série de plus : comme en vrai, les listes ont changé
            fournisseur(fois=fois, ajout=k)
            for a in ("get_live_streams", "get_vod_streams", "get_series"):
                liste(a, "gros")
            sh("date @$(( $(date +%s) + 46800 ))")  # 13 h plus tard : playlist et guide enregistrés sont périmés
            memoire(version, f"playlist de la veille {k}", 110)
        print(sh(f"ls -la /data/data/{PKG}/files/cache"), flush=True)
    sh("settings put global http_proxy :0")
