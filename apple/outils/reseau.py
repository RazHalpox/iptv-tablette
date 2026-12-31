#!/usr/bin/env python3
"""Lit le résumé de tcpdump et montre les connexions où le début de la conversation (TLS) s'est mal passé."""
import re
import sys
from collections import defaultdict

L = re.compile(r"^([\d.]+) IP6? (\S+)\.(\d+) > (\S+)\.(\d+): Flags \[([^\]]*)\](?:, seq (\d+)(?::(\d+))?)?.*length (\d+)")
flux = defaultdict(list)
for ligne in sys.stdin:
    m = L.match(ligne)
    if not m:
        continue
    t, a, pa, b, pb, drapeaux, s1, s2, n = m.groups()
    envoi = pb == "443"
    flux[(a, pa, b) if envoi else (b, pb, a)].append((float(t), envoi, drapeaux, int(s1 or 0), int(n)))

mauvais = []
for cle, p in flux.items():
    syn = next((x for x in p if x[1] and "S" in x[2]), None)
    if not syn:
        continue
    debut = syn[0]
    envois = [x for x in p if x[1] and x[4] > 0]
    recus = [x for x in p if not x[1] and x[4] > 0]
    vus, renvois = set(), 0
    for x in envois[:12]:
        renvois += x[3] in vus
        vus.add(x[3])
    attente = (recus[0][0] - envois[0][0]) if envois and recus else None
    if envois and (attente is None or attente > 2 or renvois >= 2):
        mauvais.append((debut, cle, p, renvois, attente))
print(f"{len(flux)} connexions vues, {len(mauvais)} avec un mauvais départ")
for debut, (a, pa, b), p, renvois, attente in sorted(mauvais)[:6]:
    print(f"* port {pa} vers {b} : {renvois} renvois, première réponse {'jamais' if attente is None else f'après {attente:.1f} s'}")
    for t, envoi, d, s, n in p[:22]:
        print(f"    {t - debut:8.3f} s  {'→' if envoi else '←'} [{d}] {n} octets, à partir de {s}")
