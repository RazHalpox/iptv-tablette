#!/usr/bin/env python3
"""Joue l'autre appareil (une tablette Android) pendant l'essai au doigt : il envoie ses réglages, puis reçoit ceux de l'iPhone.

L'échange est celui de LanTransfer.kt. L'essai (AuDoigt.swift) écrit le code affiché à l'écran dans /tmp/photos/code_affiche.txt.
"""
import http.server
import json
import os
import re
import socketserver
import subprocess
import sys
import time
import urllib.request

CODE = "/tmp/photos/code_affiche.txt"
FIN = time.time() + float(sys.argv[1])


def dire(*m):
    print("@@ transfert :", *m, flush=True)


while not os.path.exists(CODE):
    if time.time() > FIN:
        sys.exit("@@ transfert : aucun code affiché")
    time.sleep(0.5)
time.sleep(0.5)
code = open(CODE, encoding="utf-8").read().strip()
adresses = re.findall(r"inet (\d+\.\d+\.\d+\.\d+)", subprocess.run(["ifconfig"], capture_output=True, text=True).stdout)
hote = next((a for a in adresses if not a.startswith("127.") and int(a.split(".")[3]) == int(code[:3])), None)
dire(f"code {code}, adresses de la machine {adresses}, adresse visée {hote}")

playlist = {"type": "xtream", "name": "Ma tablette", "server": "http://127.0.0.1:8080", "user": "essai", "pass": "secret",
            "m3uUrl": "", "epgUrl": "", "userAgent": "", "epgUrl2": ""}
sauvegarde = {
    "application": "Lunar TV", "format": 1, "appareil": "tactile", "date": int(time.time() * 1000),
    "reglages": {"playlists": ["s", json.dumps([playlist])], "playlist_active": ["i", 0], "couleur_theme": ["i", 2], "langue_audio": ["i", 1]},
    "reprises": {}, "vus": {}, "historique": {},
}
donnees = json.dumps(sauvegarde).encode()
for chemin in ("0000", code[4:]):  # un mauvais code d'abord : il doit être refusé
    try:
        r = urllib.request.urlopen(urllib.request.Request(f"http://{hote or '127.0.0.1'}:8977/{chemin}", data=donnees, headers={"Content-Type": "application/json"}), timeout=15)
        dire(f"envoi avec le code {'bon' if chemin == code[4:] else 'faux'} : {r.status}")
    except Exception as e:
        dire(f"envoi avec le code {'bon' if chemin == code[4:] else 'faux'} : {e}")


class Reception(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        d = self.rfile.read(int(self.headers.get("Content-Length", 0)))
        bon = self.path == "/4321"
        self.send_response(200 if bon else 403)
        self.send_header("Content-Length", "0")
        self.end_headers()
        if bon:
            s = json.loads(d)
            p = json.loads(s["reglages"]["playlists"][1])
            dire(f"reçu de l'iPhone : {len(d)} octets, application {s['application']!r}, appareil {s['appareil']!r}, playlists {[x['name'] for x in p]}, thème {s['reglages'].get('couleur_theme')}")
            self.server.fini = True

    def log_message(self, *a):
        pass


class Serveur(http.server.HTTPServer):
    def server_bind(self):  # sans chercher le nom de la machine : sur un Mac, cela peut prendre une minute
        socketserver.TCPServer.server_bind(self)
        self.server_name, self.server_port = "essai", 8977


time.sleep(4)  # l'iPhone a fini d'écouter
for _ in range(20):
    try:
        s = Serveur(("", 8977), Reception)
        dire("prêt à recevoir")
        break
    except OSError as e:
        dire("port occupé", e)
        time.sleep(2)
else:
    sys.exit(1)
s.fini, s.timeout = False, 2
while not s.fini and time.time() < FIN:
    s.handle_request()
if not s.fini:
    dire("rien reçu de l'iPhone")
