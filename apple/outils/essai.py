#!/usr/bin/env python3
"""Lance Lunar TV avec un parcours automatique (voir Essai.kt) et prend les photos qu'il annonce.

Utilisation : essai.py linux|mac|ios DOSSIER_DES_PHOTOS "étapes" -- commande de lancement…
"""
import os
import subprocess
import sys
import threading
import time

sorte, dossier, etapes = sys.argv[1:4]
commande = sys.argv[5:]
os.makedirs(dossier, exist_ok=True)
LIMITE = int(os.environ.get("LIMITE", "420"))
etapes = f"dossier {os.path.abspath(dossier)}; {etapes}"  # l'appli attend que chaque photo soit prise


def photo(nom):
    f = f"{dossier}/{nom}.png"
    if sorte == "linux":
        c = ["import", "-window", "root", f]
    elif sorte == "mac":
        c = ["screencapture", "-x", f]
    else:
        c = ["xcrun", "simctl", "io", os.environ["APPAREIL"], "screenshot", f]
    r = subprocess.run(c, capture_output=True, text=True, timeout=60)
    print("   photo", nom, "ok" if r.returncode == 0 else r.stderr.strip()[:300], flush=True)


env = dict(os.environ, LUNAR_ESSAI=etapes, SIMCTL_CHILD_LUNAR_ESSAI=etapes)
p = subprocess.Popen(commande, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace", env=env)
vu = {"fin": False}


def garde():
    debut = time.time()
    while time.time() - debut < LIMITE and p.poll() is None and not vu["fin"]:
        time.sleep(1)
    if not vu["fin"]:
        print(f"@@arrêt : {'trop long' if p.poll() is None else 'appli fermée, code ' + str(p.returncode)}", flush=True)
        photo("zz_dernier_ecran")
    time.sleep(1)
    p.terminate()


t = threading.Thread(target=garde, daemon=True)
t.start()
for ligne in p.stdout:
    ligne = ligne.rstrip()
    print(ligne, flush=True)
    if sorte == "mac" and "@@etape enregistrer" in ligne:  # le Mac ne doit pas s'endormir pendant un enregistrement
        time.sleep(5)
        print("   éveil :", subprocess.run(["pgrep", "-fl", "caffeinate"], capture_output=True, text=True).stdout.strip() or "NON", flush=True)
    if "@@photo " in ligne:
        photo(ligne.split("@@photo ", 1)[1].strip())
    if "@@fin" in ligne:
        vu["fin"] = True
        break
t.join(timeout=20)
sys.exit(0 if vu["fin"] else 1)
