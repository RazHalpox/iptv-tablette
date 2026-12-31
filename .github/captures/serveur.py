#!/usr/bin/env python3
"""Faux fournisseur IPTV (Xtream) pour les captures d'écran automatiques.

Rien de réel ici : des chaînes inventées, un guide TV inventé et une mire vidéo. Les titres de films et de
séries viennent des listes publiques de TMDB, pour que l'accueil, le casting et les affiches s'affichent
comme dans la vraie vie.
"""
import base64
import datetime
import json
import os
import random
import re
import socket
import sys
import threading
import time
import urllib.parse
import urllib.request
import zoneinfo
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from xml.sax.saxutils import escape

KEY = os.environ.get("TMDB_KEY", "").strip()
MEDIA = os.environ.get("MEDIA", "/tmp/media")
PORT = 8080
random.seed(7)


def tmdb(path, page=1, extra=""):
    if not KEY:
        return []
    url = f"https://api.themoviedb.org/3/{path}?language=fr-FR&page={page}{extra}"
    head = {"Accept": "application/json"}
    if len(KEY) > 40:
        head["Authorization"] = "Bearer " + KEY
    else:
        url += "&api_key=" + KEY
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=head), timeout=20) as r:
            return json.load(r).get("results", [])
    except Exception as e:  # noqa: BLE001
        print("TMDB indisponible :", type(e).__name__, file=sys.stderr)
        return []


def gather(paths):
    seen, out = set(), []
    for p, n in paths:
        for page in range(1, n + 1):
            for r in tmdb(p, page):
                if r.get("id") and r["id"] not in seen and r.get("poster_path"):
                    seen.add(r["id"])
                    out.append(r)
    return out


IMG = "https://image.tmdb.org/t/p/"
MOVIES_RAW = gather([("trending/movie/week", 3), ("movie/popular", 4), ("movie/top_rated", 3)])
SERIES_RAW = gather([("trending/tv/week", 3), ("tv/popular", 4), ("tv/top_rated", 2)])
if not MOVIES_RAW:
    MOVIES_RAW = [{"id": 0, "title": f"Film d'essai numéro {i}", "release_date": "2024-01-01", "overview": "Résumé d'essai. " * 8, "vote_average": 7.1} for i in range(60)]
if not SERIES_RAW:
    SERIES_RAW = [{"id": 0, "name": f"Série d'essai numéro {i}", "first_air_date": "2022-01-01", "overview": "Résumé d'essai. " * 8, "vote_average": 7.9} for i in range(40)]

# Génériques : deux séries à la fin de la liste, qu'on ouvre avec la recherche. La vidéo d'essai dure 1420 s.
ESSAI, REEL = len(SERIES_RAW), len(SERIES_RAW) + 1
SERIES_RAW += [
    {"id": 1396, "name": "Zz essai des fins", "first_air_date": "2008-01-20", "overview": "Minutages inventés.", "vote_average": 5.0},
    {"id": 85937, "name": "Zz vraies fins", "first_air_date": "2019-04-06", "overview": "Minutages des vraies bases.", "vote_average": 5.0},
]
# Séries regardées jusqu'à un épisode au numéro plus ou moins long, seulement pour l'essai du bouton principal
if "bouton" in os.environ.get("PARTIE", ""):
    SERIES_RAW += [{"id": 0, "name": f"Zz bouton {k}", "first_air_date": "2021-01-11", "overview": "Un numéro d'épisode à lire en entier.", "vote_average": 5.0} for k in ("court", "moyen", "long")]
# Série sur une image de fond claire (dessinée par ciel.py), seulement pour l'essai de la ligne des saisons
DECOR = f"http://10.0.2.2:{PORT}/decor/"
if "saisons" in os.environ.get("PARTIE", ""):
    SERIES_RAW.append({"id": 0, "name": "Zz nuages d'été", "first_air_date": "2024-07-01", "vote_average": 8.2, "decor": True,
                       "overview": "Une petite montgolfière suit les nuages d'un bout à l'autre du pays. À chaque escale, son pilote se fait un nouvel ami, et le ciel change de couleur."})
# Première base, saison 1 de la série d'essai (les épisodes absents y sont inconnus)
FINS_1 = {
    1: {"intro": [{"start_ms": 60000, "end_ms": 120000}], "credits": [{"start_ms": 1290000, "end_ms": None}]},
    2: {"credits": [{"start_ms": 1180000, "end_ms": 1290000}]},                 # scène bonus de 1290 à la fin
    4: {"credits": [{"start_ms": 1430000, "end_ms": None}]},                    # mesuré sur une vidéo à 24 images/s
    6: {"credits": [{"start_ms": 1250000, "end_ms": None}]},                    # dernier épisode
}
# Réponse de TheIntroDB pour Demon Slayer S1E5 (la vraie base refuse les machines de test) : générique, puis aperçu du
# prochain épisode. L'épisode 6 y est déclaré inconnu : la vraie seconde base prend le relais.
DEMON_SLAYER = {5: {
    "tvdb_id": 348545, "type": "tv", "season": 1, "episode": 5,
    "intro": [{"start_ms": 45378, "end_ms": 135241}], "recap": [{"start_ms": 20, "end_ms": 134989}],
    "credits": [{"start_ms": 1290130, "end_ms": 1380073}], "preview": [{"start_ms": 1380042, "end_ms": None}],
}}
# Seconde base
FINS_2 = {
    3: {"outro": {"start_ms": 1300000, "end_ms": 1420000}, "post_credits": None},
    4: {"outro": {"start_ms": 1430000, "end_ms": 1480700}, "post_credits": None},
}

LIVE_CATS = [
    ("1", "FR| GÉNÉRALISTES"), ("2", "FR| SPORT"), ("3", "FR| CINÉMA"),
    ("4", "FR| DOCUMENTAIRES ET DÉCOUVERTE (REPLAY) FHD/HEVC"), ("5", "FR| JEUNESSE"), ("6", "UK| ENTERTAINMENT"),
    ("7", "DE| DEUTSCHLAND"), ("8", "ES| ESPAÑA"), ("9", "IT| ITALIA"), ("10", "PT| PORTUGAL"),
]
NAMES = {
    "1": ["Une FHD", "Deux FHD", "Trois Régions Provence-Alpes-Côte d'Azur FHD", "Cinq HD", "Six FHD", "Arte FHD", "Huit HD", "Neuf HD", "Dix HD", "Onze HD", "Treize Rue HD", "Quatorze 4K"],
    "2": ["Sport 1 FHD", "Sport 1 HD", "Sport 1 UHD 4K", "Sport 2 FHD", "Sport 3 FHD", "Foot+ FHD", "Moteurs FHD", "Raquette HD"],
    "3": ["Ciné Première FHD", "Ciné Frisson HD", "Ciné Émotion HD", "Ciné Classique"],
    "4": ["Planète Aventure FHD", "Histoire HD", "Nature HD"],
    "5": ["Junior HD", "Mini HD"],
}
CHANNELS = []
for cid, cname in LIVE_CATS:
    for n in NAMES.get(cid, [f"{cname.split('|')[0]} Channel {i}" for i in range(1, 13)]):
        i = len(CHANNELS) + 1
        CHANNELS.append({
            "num": i, "name": n if cid not in NAMES else f"FR - {n}", "stream_id": 1000 + i, "stream_type": "live",
            "stream_icon": f"http://10.0.2.2:{PORT}/logo/{i}.png" if i % 7 else "", "epg_channel_id": f"ch{i}.fr" if i % 9 else "",
            "category_id": cid, "tv_archive": 1 if cid in ("1", "4") else 0, "tv_archive_duration": "7" if cid == "1" else "1",
        })

VOD_CATS = [("20", "FR| FILMS RÉCENTS"), ("21", "FR| ACTION / AVENTURE"), ("22", "FR| 4K UHD"), ("23", "EN| MOVIES"), ("24", "FR| ANIMATION")]
SER_CATS = [("30", "FR| SÉRIES RÉCENTES"), ("31", "FR| ANIMÉS JAPONAIS (VOSTFR ET MULTI)"), ("32", "EN| SERIES")]


def vod_name(r, i):
    t, y = r.get("title", "?"), (r.get("release_date") or "")[:4]
    return [f"|FR| {t} (MULTI)", f"{t} ({y})", f"FR - {t} ({y}) 4K", f"|FR| {t}"][i % 4]


MOVIES = []
for i, r in enumerate(MOVIES_RAW):
    MOVIES.append({
        "num": i + 1, "name": vod_name(r, i), "stream_id": 5000 + i, "stream_icon": IMG + "w342" + r["poster_path"] if r.get("poster_path") else "",
        "rating": str(round(r.get("vote_average", 0), 1)), "added": str(int(time.time()) - i * 40000), "category_id": VOD_CATS[i % 5][0],
        "container_extension": "mkv", "tmdb": str(r["id"] or ""),
    })
# Une seconde version de quelques films (choix « Version » dans la fiche)
for i, r in enumerate(MOVIES_RAW[:8]):
    MOVIES.append(dict(MOVIES[i], stream_id=9000 + i, name=f"|FR| {r.get('title', '?')} 4K (MULTI)", category_id="22"))

# Toujours là, pour chercher un acteur (les listes de TMDB changent chaque semaine) : titre, numéro TMDB, année, catégorie
FIXES = [("Edge of Tomorrow", 137113, 2014, "20"), ("Oblivion", 75612, 2013, "21"), ("Top Gun : Maverick", 361743, 2022, "21"), ("Jungle Cruise", 451048, 2021, "24"), ("Inception", 27205, 2010, "23")]
for i, (t, n, y, c) in enumerate(FIXES):
    MOVIES.append({
        "num": 900 + i, "name": f"|FR| {t} ({y})", "stream_id": 9500 + i, "stream_icon": "", "rating": "7.5", "added": "1500000000", "category_id": c,
        "container_extension": "mkv", "tmdb": str(n),
    })

# Un petit film par taille d'image (essai de l'étiquette de qualité du lecteur)
TAILLES = ("3840x1740", "3840x2160", "1920x800", "1440x1080", "1280x536", "720x576") if "qualite" in os.environ.get("PARTIE", "") else ()
for k, t in enumerate(TAILLES):
    MOVIES.append({"num": 970 + k, "name": f"Zz image {'ABCDEF'[k]}", "stream_id": 9700 + k, "stream_icon": "", "rating": "5", "added": "1500000000", "category_id": "20", "container_extension": "mkv", "tmdb": ""})

# Titre sur deux lignes et deux versions : la fiche dépasse l'écran (essai de la ligne des saisons)
if "saisons" in os.environ.get("PARTIE", ""):
    for k, (t, c) in enumerate((("|FR| Pirates des Caraïbes : La Malédiction du Black Pearl (2003)", "20"), ("|FR| Pirates des Caraïbes : La Malédiction du Black Pearl 4K (MULTI)", "22"))):
        MOVIES.append({"num": 950 + k, "name": t, "stream_id": 9600 + k, "stream_icon": "", "rating": "7.8", "added": "1500000000", "category_id": c, "container_extension": "mkv", "tmdb": "22"})

SERIES = []
for i, r in enumerate(SERIES_RAW):
    SERIES.append({
        "num": i + 1, "name": f"|FR| {r.get('name', '?')} (MULTI)", "series_id": 7000 + i,
        "cover": DECOR + "affiche.jpg" if r.get("decor") else IMG + "w342" + r["poster_path"] if r.get("poster_path") else "", "plot": r.get("overview", ""),
        "rating": str(round(r.get("vote_average", 0), 1)), "category_id": SER_CATS[i % 3][0],
        "last_modified": str(int(time.time()) - i * 50000), "releaseDate": r.get("first_air_date", ""), "tmdb": str(r["id"] or ""),
    })

EP_TITLES = ["Le commencement", "La promesse", "Une rencontre inattendue au bout du monde", "Le doute", "Amis pour la vie", "La chute", "Epsiode 07", "Retour", "Vérité", "Face à face", "L'orage", "Adieu"]
SHOWS = {
    "1": ["Journal", "Météo", "Les feux du soir", "Un si grand matin", "Enquêtes et révélations : la grande soirée spéciale", "Les maçons du cœur", "Film : Le grand saut", "Magazine de la rédaction"],
    "2": ["Football : Ligue 1 - Lens / Marseille", "Formule 1 : Grand Prix d'Abou Dabi", "Tennis : ATP Masters 1000", "Rugby : Top 14 - Toulouse / La Rochelle", "MotoGP : Grand Prix de France",
          "Basket : Betclic Elite - Monaco / Paris", "24 Heures du Mans : la course", "Drift Masters : finale", "Le journal des sports"],
}


def xmltv():
    now = int(time.time())
    start0 = (now - 2 * 86400) // 1800 * 1800
    out = ['<?xml version="1.0" encoding="UTF-8"?><tv>']
    for c in CHANNELS:
        if c["epg_channel_id"]:
            out.append(f'<channel id="{c["epg_channel_id"]}"><display-name>{escape(c["name"])}</display-name></channel>')
    fmt = lambda t: time.strftime("%Y%m%d%H%M%S +0000", time.gmtime(t))
    for c in CHANNELS:
        if not c["epg_channel_id"]:
            continue
        # Le sport passe à la même heure sur les chaînes « Sport 1 » (FHD, HD, UHD) : événements regroupés
        rnd = random.Random("s1" if "Sport 1" in c["name"] else c["stream_id"])
        t = start0
        titles = SHOWS.get(c["category_id"], ["Émission du jour", "Documentaire : au cœur de la forêt", "Série : saison 3", "Divertissement"])
        while t < now + 3 * 86400:
            d = rnd.choice([1800, 1800, 3600, 5400, 7200])
            ti = rnd.choice(titles)
            de = f"{ti}. Un programme d'essai avec un résumé assez long pour vérifier l'affichage sur plusieurs lignes. " * rnd.choice([1, 2, 6])
            out.append(f'<programme start="{fmt(t)}" stop="{fmt(t + d)}" channel="{c["epg_channel_id"]}"><title>{escape(ti)}</title><desc>{escape(de)}</desc></programme>')
            t += d
    # Chaîne « Dix HD » : le fournisseur ne dit pas quel guide est le sien, il faut le retrouver par le nom
    out += extra("dix.public", "Dix", "Retrouvé par le nom", start0, now)
    out.append("</tv>")
    return "\n".join(out).encode()


def extra(cid, name, title, start0, now):
    fmt = lambda t: time.strftime("%Y%m%d%H%M%S +0000", time.gmtime(t))
    out = [f'<channel id="{cid}"><display-name>{name}</display-name></channel>']
    t = start0
    while t < now + 3 * 86400:
        out.append(f'<programme start="{fmt(t)}" stop="{fmt(t + 3600)}" channel="{cid}"><title>{title}</title><desc>Essai</desc></programme>')
        t += 3600
    return out


def guide2():
    """Deuxième guide TV : seulement la chaîne « Foot+ », absente du premier."""
    now = int(time.time())
    return ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv>" + "\n".join(extra("foot.x", "Foot+", "Vu dans le deuxième guide", (now - 86400) // 1800 * 1800, now)) + "</tv>").encode()


def logo(i):
    from io import BytesIO

    from PIL import Image, ImageDraw
    rnd = random.Random(i)
    im = Image.new("RGBA", (200, 120), tuple(rnd.randint(40, 200) for _ in range(3)) + (255,))
    ImageDraw.Draw(im).text((80, 50), f"TV{i}", fill="white")
    b = BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def vod_info(sid):
    if sid >= 9600:
        return {"info": {"plot": "Un forgeron et un pirate partent à la recherche d'un bateau maudit. " * 5, "genre": "Aventure, Fantastique, Action", "releasedate": "2003-08-13", "duration": "02:23:00", "rating": "7.8",
                         "director": "Réalisateur d'Essai"}, "movie_data": {"stream_id": sid}}
    if sid >= 9500:
        t, _, y, _ = FIXES[(sid - 9500) % len(FIXES)]
        return {"info": {"plot": f"{t}, un film toujours présent dans la playlist d'essai.", "genre": "Action", "releasedate": f"{y}-06-01", "duration": "01:52:00", "rating": "7.5"}, "movie_data": {"stream_id": sid}}
    k = sid - 5000 if sid < 9000 else sid - 9000
    r = MOVIES_RAW[k % len(MOVIES_RAW)]
    return {"info": {
        "plot": r.get("overview", ""), "genre": "Action, Aventure, Science-Fiction", "director": "Réalisateur d'Essai", "cast": "Actrice Une, Acteur Deux",
        "releasedate": r.get("release_date", ""), "duration": "01:52:00", "rating": str(round(r.get("vote_average", 0), 1)),
        "movie_image": IMG + "w500" + r["poster_path"] if r.get("poster_path") else "",
        "backdrop_path": [IMG + "w1280" + r["backdrop_path"]] if r.get("backdrop_path") else [],
    }, "movie_data": {"stream_id": sid}}


def series_info(sid):
    r = SERIES_RAW[(sid - 7000) % len(SERIES_RAW)]
    name = r.get("name", "?")
    img = IMG + "w300" + r["backdrop_path"] if r.get("backdrop_path") else ""
    eps = {}
    saisons = {1: range(1, 7)} if sid - 7000 >= ESSAI else {s: range(1, 13) for s in (1, 2, 3)}
    if name.startswith("Zz bouton"):
        saisons = {3: range(1, 15), 22: range(1080, 1092)}
    if r.get("decor"):
        saisons = {s: range(1, 13) for s in (1, 2, 3)}
    for s, numeros in saisons.items():
        eps[str(s)] = [{
            "id": str(sid * 1000 + s * 100 + e), "episode_num": e, "season": s, "container_extension": "mkv",
            "title": f"|FR| {name} {s:02d}x{e:02d} - {EP_TITLES[(e - 1) % 12]} (MULTI)",
            "info": {"duration": "00:23:40", "plot": "Le héros découvre un secret bien gardé et doit choisir entre ses amis et sa mission. " * 3, "movie_image": f"{DECOR}ep{e % 6}.jpg" if r.get("decor") else img},
        } for e in numeros]
    return {"seasons": [], "info": {
        "name": name, "plot": r.get("overview", ""), "genre": "Animation, Action & Adventure, Science-Fiction & Fantastique", "cast": "",
        "releaseDate": r.get("first_air_date", ""), "rating": str(round(r.get("vote_average", 0), 1)),
        "cover": DECOR + "affiche.jpg" if r.get("decor") else IMG + "w500" + r["poster_path"] if r.get("poster_path") else "",
        "backdrop_path": [DECOR + "fond.jpg"] if r.get("decor") else [IMG + "w1280" + r["backdrop_path"]] if r.get("backdrop_path") else [],
    }, "episodes": eps}


# ---------- Grosse playlist (mesures de vitesse) ----------
# Utilisateur « gros » : 15 000 chaînes, 60 000 films, 15 000 séries. « lent » : la même, chez un fournisseur qui répond
# en 1,5 s et envoie 4 Mo/s.
N_CH, N_VOD, N_SER = 15000, 60000, 15000
MOTS = ("Le La Les Un Une Des Dernier Dernière Grand Petite Nuit Jour Ombre Lumière Secret Maison Route Océan Montagne Rivière Guerre Paix Amour Haine Voyage Retour "
        "Mystère Château Roi Reine Prince Voleur Enquête Crime Justice Vengeance Destin Rêve Cauchemar Fantôme Vampire Loup Dragon Étoile Planète Galaxie Robot Machine "
        "Temps Hiver Été Printemps Automne Neige Feu Glace Sang Or Argent Diamant Trésor Pirate Soldat Général Docteur Professeur Élève École Famille Frère Sœur Père Mère "
        "Enfant Ami Ennemi Étranger Inconnu Silence Bruit Musique Danse Chanson Livre Lettre Porte Fenêtre Clé Prison Évasion Course Chute Vertige Tempête Désert Forêt "
        "Jungle Île Port Train Avion Moto Voiture The Of And Night Day Lost Dark Light City Blood House Road Last First Black White Red Blue Girl Boy Man Woman").split()


def titre(rnd):
    return " ".join(rnd.choice(MOTS) for _ in range(rnd.choice([2, 2, 3, 3, 4, 5])))


class Gros:
    fait, verrou = {}, threading.Lock()

    @classmethod
    def donne(cls, quoi):
        with cls.verrou:
            if quoi not in cls.fait:
                t = time.time()
                v = getattr(cls, quoi)()
                cls.fait[quoi] = v if isinstance(v, bytes) else json.dumps(v, ensure_ascii=False).encode()
                print(f"grosse playlist : {quoi}, {len(cls.fait[quoi]) // 1024} Ko en {time.time() - t:.1f} s", flush=True)
            return cls.fait[quoi]

    @staticmethod
    def cats_live():
        return [{"category_id": str(c), "category_name": f"{p}| CATÉGORIE {c}", "parent_id": 0} for c, p in ((c, "FR UK DE ES IT PT AR TR".split()[c % 8]) for c in range(1, 301))]

    @staticmethod
    def cats_vod():
        return [{"category_id": i, "category_name": n, "parent_id": 0} for i, n in VOD_CATS] + \
            [{"category_id": str(c), "category_name": f"FR| FILMS {c}", "parent_id": 0} for c in range(100, 250)]

    @staticmethod
    def cats_ser():
        return [{"category_id": i, "category_name": n, "parent_id": 0} for i, n in SER_CATS] + \
            [{"category_id": str(c), "category_name": f"FR| SÉRIES {c}", "parent_id": 0} for c in range(300, 380)]

    @staticmethod
    def live():
        rnd = random.Random(1)
        return [{
            "num": i, "name": f"FR| {titre(rnd).upper()} {rnd.choice(['FHD', 'HD', '4K', 'SD', 'HEVC'])}", "stream_type": "live", "stream_id": 100000 + i,
            "stream_icon": f"http://10.0.2.2:{PORT}/logo/{i}.png", "epg_channel_id": f"g{i}.fr" if i <= 1000 else None, "added": "1700000000", "custom_sid": "",
            "tv_archive": 0, "direct_source": "", "tv_archive_duration": 0, "category_id": str(1 + i % 300), "category_ids": [1 + i % 300], "thumbnail": "",
        } for i in range(1, N_CH * ETAT["fois"] + 1 + ETAT["ajout"])]

    @staticmethod
    def vod():
        rnd = random.Random(2)
        connus = {m["tmdb"]: m for m in MOVIES}
        # Ce que TMDB propose par genre et en sorties récentes : un vrai fournisseur en a l'essentiel
        for x in [f"&sort_by=popularity.desc&vote_count.gte=200&with_genres={g}" for g in (28, 35, 16, 53, 878, 27)] + ["&sort_by=popularity.desc&vote_count.gte=20&primary_release_date.gte=" + time.strftime("%Y-%m-%d", time.gmtime(time.time() - 180 * 86400))]:
            for page in (1, 2, 3):
                for f in tmdb("discover/movie", page, x):
                    if f.get("poster_path") and str(f["id"]) not in connus:
                        k = len(connus)
                        connus[str(f["id"])] = {
                            "num": k, "name": vod_name(f, k), "stream_id": 20000 + k, "stream_icon": IMG + "w342" + f["poster_path"], "rating": str(round(f.get("vote_average", 0), 1)),
                            "added": str(int(time.time()) - k * 9000), "category_id": VOD_CATS[k % 5][0], "container_extension": "mkv", "tmdb": str(f["id"])}
        out = [FILM_NEUF] * ETAT["ajout"] + list(connus.values())
        for i in range(N_VOD * ETAT["fois"] - len(out)):
            t, y = titre(rnd), rnd.randint(1960, 2026)
            out.append({
                "num": i, "name": [f"|FR| {t} (MULTI)", f"{t} ({y})", f"FR - {t} ({y}) 4K", f"|FR| {t} [VOSTFR]"][i % 4], "title": t, "year": str(y), "stream_type": "movie", "stream_id": 200000 + i,
                "stream_icon": f"http://10.0.2.2:{PORT}/logo/{i % 5000}.png", "rating": str(rnd.randint(30, 90) / 10), "rating_5based": 3.4, "added": str(1500000000 + i * 3000),
                "category_id": str(100 + i % 150), "category_ids": [100 + i % 150], "container_extension": "mkv", "custom_sid": "", "direct_source": "", "tmdb": str(900000 + i) if i % 2 else "",
            })
        return out

    @staticmethod
    def series():
        rnd = random.Random(3)
        connues = {x["tmdb"]: x for x in SERIES}
        for x in [f"&sort_by=popularity.desc&vote_count.gte=100&with_genres={g}" for g in (80, 35, 10765)] + ["&sort_by=popularity.desc&vote_count.gte=10&first_air_date.gte=" + time.strftime("%Y-%m-%d", time.gmtime(time.time() - 365 * 86400))]:
            for page in (1, 2, 3):
                for f in tmdb("discover/tv", page, x):
                    if f.get("poster_path") and str(f["id"]) not in connues:
                        k = len(connues)
                        connues[str(f["id"])] = {
                            "num": k, "name": f"|FR| {f.get('name', '?')} (MULTI)", "series_id": 30000 + k, "cover": IMG + "w342" + f["poster_path"], "plot": f.get("overview", ""),
                            "rating": str(round(f.get("vote_average", 0), 1)), "category_id": SER_CATS[k % 3][0], "last_modified": str(int(time.time()) - k * 9000),
                            "releaseDate": f.get("first_air_date", ""), "tmdb": str(f["id"])}
        out = list(connues.values())
        for i in range(N_SER * ETAT["fois"] - len(out) + ETAT["ajout"]):
            t, y = titre(rnd), rnd.randint(1980, 2026)
            out.append({
                "num": i, "name": f"|FR| {t} (MULTI)", "title": t, "year": str(y), "series_id": 400000 + i, "cover": f"http://10.0.2.2:{PORT}/logo/{i % 5000}.png",
                "plot": f"{t}. " + " ".join(rnd.choice(MOTS).lower() for _ in range(45)) + ".", "cast": "Actrice Une, Acteur Deux, Acteur Trois, Actrice Quatre", "director": "", "genre": "Drame",
                "releaseDate": f"{y}-03-01", "release_date": f"{y}-03-01", "last_modified": str(1500000000 + i * 9000), "rating": "7", "rating_5based": 3.5,
                "backdrop_path": [f"http://10.0.2.2:{PORT}/logo/{i % 5000}.png"], "youtube_trailer": "", "episode_run_time": "45", "category_id": str(300 + i % 80), "category_ids": [300 + i % 80],
            })
        return out

    @staticmethod
    def guide():
        rnd = random.Random(4)
        now = int(time.time())
        fmt = lambda t: time.strftime("%Y%m%d%H%M%S +0000", time.gmtime(t))
        out = ['<?xml version="1.0" encoding="UTF-8"?><tv>'] + [f'<channel id="g{i}.fr"><display-name>Chaîne {i}</display-name></channel>' for i in range(1, 1001)]
        for i in range(1, 1001):
            t = (now - 2 * 86400) // 3600 * 3600
            while t < now + 3 * 86400:
                d = rnd.choice([1800, 3600, 5400])
                x = titre(rnd)
                out.append(f'<programme start="{fmt(t)}" stop="{fmt(t + d)}" channel="g{i}.fr"><title>{x}</title><desc>{x}. Un programme inventé, avec un résumé de longueur ordinaire pour la mesure.</desc></programme>')
                t += d
        return "\n".join(out + ["</tv>"]).encode()


GROS_LISTES = {"get_live_categories": "cats_live", "get_live_streams": "live", "get_vod_categories": "cats_vod", "get_vod_streams": "vod",
               "get_series_categories": "cats_ser", "get_series": "series"}


# Comportement du fournisseur, changé pendant un essai : /essai?muet=1 (ne répond plus), panne=1 (erreur 503), refus=1 (abonnement
# expiré : il répond, mais sans aucune liste), ajout=1 (un film de plus). 0 pour revenir à la normale.
# fois=3 : grosse playlist trois fois plus longue (ajout=1 y ajoute aussi une chaîne et une série ; à donner en même temps).
ETAT = {"muet": 0, "panne": 0, "refus": 0, "ajout": 0, "fois": 1,
        # Replays : débit, en dixièmes de la vitesse de lecture (12 : à peine plus vite) ; une seule connexion à la fois ; reprise possible (« Range ») ;
        # dix minutes absentes à partir de celle-ci ; minutes données au plus par demande ; connexion coupée après tant de secondes
        "replay_lent": 0, "replay_unique": 0, "replay_plage": 0, "replay_manque": 0, "replay_morceau": 0, "replay_coupe": 0,
        "flux": 0}  # essai « image » : 1 à 6, voir flux.py

# ---- Replays : comme un vrai fournisseur (un fichier par minute, envoyés d'un trait, sans durée ni reprise possible) ----
# /tmp/media/archive : 90 minutes, dont la minute et la seconde sont écrites dans l'image (voir captures.yml)
ARCHIVE = os.path.join(MEDIA, "archive")
T0 = int(time.time()) // 60 * 60
EMISSIONS = [("Match d'essai", T0 - 150 * 60, T0 - 60 * 60), ("Le journal d'essai", T0 - 60 * 60, T0 - 30 * 60), ("Match en cours", T0 - 30 * 60, T0 + 60 * 60)]
REPLAYS = []  # demandes reçues
PLAGES = []  # morceaux de films et d'épisodes demandés
OUVERTS = {}  # replays en train d'être envoyés


def liste_replay():
    b = lambda t: base64.b64encode(t.encode()).decode()
    return {"epg_listings": [{"title": b(t), "description": b("Émission d'essai."), "start_timestamp": str(d), "stop_timestamp": str(f)} for t, d, f in EMISSIONS]}
FILM_NEUF = {"num": 0, "name": "|FR| Zz Film tout neuf (MULTI)", "stream_id": 5999, "stream_icon": f"http://10.0.2.2:{PORT}/logo/3.png", "rating": "8.1",
             "added": str(int(time.time()) + 3600), "category_id": "20", "container_extension": "mkv", "tmdb": ""}


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def send(self, body, ctype="application/json", code=200):
        if not isinstance(body, bytes):
            body = json.dumps(body, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def send_slow(self, body, ctype, debit):
        """Envoi à débit limité (octets par seconde)."""
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        pas = 128 * 1024
        for i in range(0, len(body), pas):
            self.wfile.write(body[i:i + pas])
            time.sleep(pas / debit)

    def file(self, path, ctype):
        size = os.path.getsize(path)
        m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range", ""))
        a = int(m.group(1)) if m else 0
        PLAGES.append({"fichier": os.path.basename(path), "debut": a, "heure": time.time()})
        b = int(m.group(2)) if m and m.group(2) else size - 1
        self.send_response(206 if m else 200)
        self.send_header("Content-Type", ctype)
        self.send_header("Accept-Ranges", "bytes")
        if m:
            self.send_header("Content-Range", f"bytes {a}-{b}/{size}")
        self.send_header("Content-Length", str(b - a + 1))
        self.end_headers()
        with open(path, "rb") as f:
            f.seek(a)
            left = b - a + 1
            while left > 0:
                d = f.read(min(65536, left))
                if not d:
                    break
                self.wfile.write(d)
                left -= len(d)

    def hls(self, name):
        """Liste HLS « en direct » : une fenêtre de 5 morceaux de 4 s qui avance avec le temps."""
        t0 = HLS_START.setdefault(name, time.time())
        lines = open(os.path.join(MEDIA, "hls", name + ".m3u8")).read().splitlines()
        key = next((l for l in lines if l.startswith("#EXT-X-KEY")), None)
        seg = [(lines[i], lines[i + 1]) for i in range(len(lines) - 1) if lines[i].startswith("#EXTINF")]
        last = min(len(seg), int((time.time() - t0) / 4) + 5)
        first = max(0, last - 5)
        out = ["#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-TARGETDURATION:5", f"#EXT-X-MEDIA-SEQUENCE:{first}"] + ([key] if key else [])
        for a, b in seg[first:last]:
            out += [a, "/hls/" + b]
        return self.send("\n".join(out).encode() + b"\n", "application/vnd.apple.mpegurl")

    def live(self, limit=None):
        self.send_response(200)
        self.send_header("Content-Type", "video/mp2t")
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True
        sent = 0
        with open(os.path.join(MEDIA, f"flux{ETAT['flux'] - 1}.ts" if ETAT["flux"] else "direct.ts"), "rb") as f:
            if limit:  # reprise après une coupure : la chaîne a continué entre-temps
                f.seek(int((time.time() % 200) * 125_000) // 188 * 188)
            while limit is None or sent < limit:
                d = f.read(188 * 200)
                if not d:
                    break
                if limit and sent + len(d) >= limit:
                    d = d[:len(d) - 77]  # coupée au milieu d'un paquet
                sent += len(d)
                self.wfile.write(d)
                time.sleep(0.05)

    def replay(self, minutes, debut):
        t = datetime.datetime.strptime(debut, "%Y-%m-%d:%H-%M").replace(tzinfo=zoneinfo.ZoneInfo("Europe/Paris")).timestamp()
        nom, d0, d1 = next((e for e in EMISSIONS if e[1] <= t < e[2]), ("", 0, 0))
        premier = int(t - d0) // 60
        # La minute en cours n'est pas encore rangée
        fichiers = [k for k in range(premier, min(premier + minutes, int(d1 - d0) // 60)) if d0 + (k + 1) * 60 <= time.time()]
        if ETAT["replay_morceau"]:
            fichiers = fichiers[:ETAT["replay_morceau"]]
        if ETAT["replay_manque"]:  # le fournisseur n'a rien gardé à partir de cette minute
            fichiers = [k for k in fichiers if k < ETAT["replay_manque"]]
        REPLAYS.append({"emission": nom, "minute": premier, "duree": minutes, "ouverts": len(OUVERTS), "plage": self.headers.get("Range", "")})
        print("REPLAY", REPLAYS[-1], flush=True)
        if ETAT["replay_unique"] and OUVERTS:
            return self.send(b"", "text/plain", 403)
        if not fichiers:
            return self.send(b"", "text/plain", 404)
        chemins = [os.path.join(ARCHIVE, f"arch{k:03d}.ts") for k in fichiers]
        taille = sum(os.path.getsize(c) for c in chemins)
        a = 0
        OUVERTS[id(self)] = premier
        try:
            if ETAT["replay_plage"]:
                m = re.match(r"bytes=(\d+)-", self.headers.get("Range", ""))
                a = int(m.group(1)) if m else 0
                self.send_response(206 if m else 200)
                self.send_header("Accept-Ranges", "bytes")
                if m:
                    self.send_header("Content-Range", f"bytes {a}-{taille - 1}/{taille}")
                self.send_header("Content-Length", str(taille - a))
            else:
                self.send_response(200)
                self.send_header("Transfer-Encoding", "chunked")
            self.send_header("Content-Type", "video/mp2t")
            self.end_headers()
            envoye, t1 = 0, time.time()
            for c in chemins:
                debit = os.path.getsize(c) / 60  # octets par seconde de vidéo
                with open(c, "rb") as f:
                    while True:
                        b = f.read(188 * 40)
                        if not b:
                            break
                        if a >= len(b):
                            a -= len(b)
                            continue
                        b, a = b[a:], 0
                        self.wfile.write(b if ETAT["replay_plage"] else b"%x\r\n%s\r\n" % (len(b), b))
                        envoye += len(b)
                        if ETAT["replay_coupe"] and envoye > ETAT["replay_coupe"] * debit:
                            ETAT["replay_coupe"] = 0  # une seule fois
                            print("REPLAY coupé", flush=True)
                            self.close_connection = True
                            self.connection.shutdown(socket.SHUT_RDWR)
                            return
                        if ETAT["replay_lent"]:
                            time.sleep(max(0.0, t1 + (envoye / debit - 3) / (ETAT["replay_lent"] / 10) - time.time()))
            if not ETAT["replay_plage"]:
                self.wfile.write(b"0\r\n\r\n")
        finally:
            OUVERTS.pop(id(self), None)

    def do_GET(self):
        try:
            u = urllib.parse.urlparse(self.path)
            q = dict(urllib.parse.parse_qsl(u.query))
            user = q.get("username")
            if u.path == "/essai":
                ETAT.update({k: int(v) for k, v in q.items()})
                if "fois" in q:
                    Gros.fait.clear()
                print("fournisseur :", ETAT, flush=True)
                return self.send(ETAT)
            if u.path in ("/player_api.php", "/xmltv.php"):
                for _ in range(600):
                    if not ETAT["muet"]:
                        break
                    time.sleep(0.5)
                if ETAT["panne"]:
                    return self.send(b"", "text/plain", 503)
                if ETAT["refus"]:
                    return self.send({"user_info": {"auth": 0}})
            if user in ("gros", "lent") and u.path in ("/player_api.php", "/xmltv.php"):
                print(f"{time.time():.3f}", user, q.get("action") or u.path, flush=True)
                if user == "lent":
                    time.sleep(1.5)
                quoi = "guide" if u.path == "/xmltv.php" else GROS_LISTES.get(q.get("action", ""))
                if quoi:
                    body = Gros.donne(quoi)
                    ctype = "application/xml" if quoi == "guide" else "application/json"
                    return self.send_slow(body, ctype, 4_000_000) if user == "lent" else self.send(body, ctype)
            if u.path == "/player_api.php":
                a = q.get("action", "")
                if q.get("password") != "secret":
                    return self.send({"user_info": {"auth": 0}})
                cats = lambda l: [{"category_id": i, "category_name": n, "parent_id": 0} for i, n in l]
                if a == "":
                    return self.send({"user_info": {"auth": 1, "status": "Active", "exp_date": str(int(time.time()) + 200 * 86400), "max_connections": "2", "active_cons": "1"},
                                      "server_info": {"timezone": "Europe/Paris"}})
                if a == "get_live_categories":
                    return self.send(cats(LIVE_CATS))
                if a == "get_live_streams":
                    return self.send(CHANNELS)
                if a == "get_vod_categories":
                    return self.send(cats(VOD_CATS))
                if a == "get_vod_streams":
                    return self.send([FILM_NEUF] * ETAT["ajout"] + MOVIES)
                if a == "get_series_categories":
                    return self.send(cats(SER_CATS))
                if a == "get_series":
                    return self.send(SERIES)
                if a == "get_vod_info":
                    return self.send(vod_info(int(q["vod_id"])))
                if a == "get_series_info":
                    return self.send(series_info(int(q["series_id"])))
                if a == "get_simple_data_table" and q.get("stream_id") == "1001" and os.path.isdir(ARCHIVE):
                    return self.send(liste_replay())
                return self.send({"epg_listings": []})
            if u.path == "/replays":
                return self.send(REPLAYS)
            if u.path == "/plages":
                return self.send(PLAGES)
            m = re.fullmatch(r"/timeshift/[^/]+/[^/]+/(\d+)/(\d{4}-\d\d-\d\d:\d\d-\d\d)/1001\.ts", urllib.parse.unquote(u.path))
            if m and os.path.isdir(ARCHIVE):
                return self.replay(int(m.group(1)), m.group(2))
            if u.path in ("/theintrodb", "/introdb"):
                n = int(q.get("episode", 0))
                if q.get("tmdb_id") == "1396" or q.get("imdb_id") == "tt0903747":
                    r = (FINS_1 if u.path == "/theintrodb" else FINS_2).get(n)
                elif u.path == "/theintrodb":
                    r = DEMON_SLAYER.get(n) if q.get("tmdb_id") == "85937" else None
                else:
                    self.send_response(302)
                    self.send_header("Location", f"https://api.introdb.app/segments?{u.query}")
                    self.send_header("Content-Length", "0")
                    return self.end_headers()
                print("GENERIQUES", self.path, "->", r, flush=True)
                return self.send(r or {}, code=200 if r else 404)
            if u.path == "/xmltv.php":
                return self.send(XML, "application/xml")
            if u.path == "/guide2.xml":
                return self.send(guide2(), "application/xml")
            if u.path.startswith("/decor/"):
                with open(os.path.join(MEDIA, "decor", os.path.basename(u.path)), "rb") as f:
                    return self.send(f.read(), "image/jpeg")
            if u.path.startswith("/logo/"):
                return self.send(logo(int(re.search(r"(\d+)", u.path).group(1))), "image/png")
            if u.path.startswith("/live/"):
                # La chaîne 1008 est volontairement en panne (écran d'erreur du lecteur)
                if "/1008." in u.path:
                    return self.send(b"", "text/plain", 404)
                # 1010 : seulement en HLS ; 1011 : HLS chiffré ; 1012 : la connexion est coupée toutes les 20 s environ
                for sid, name in (("1010", "clair"), ("1011", "code")):
                    if f"/{sid}." in u.path:
                        return self.hls(name) if u.path.endswith(".m3u8") else self.send(b"", "text/plain", 404)
                if "/1012." in u.path:
                    return self.live(limit=2_500_000)
                return self.live()
            if u.path.startswith("/hls/"):
                with open(os.path.join(MEDIA, "hls", os.path.basename(u.path)), "rb") as f:
                    return self.send(f.read(), "video/mp2t")
            if u.path.startswith(("/movie/", "/series/", "/timeshift/")):
                m = re.search(r"/97(\d\d)\.", u.path)
                if m and int(m[1]) < len(TAILLES):
                    return self.file(os.path.join(MEDIA, f"taille_{TAILLES[int(m[1])]}.mkv"), "video/x-matroska")
                # Premier film de FIXES : 2 h 09, s'il a été préparé (PARTIE=barre)
                long = os.path.join(MEDIA, "long.mkv")
                return self.file(long if "/9500." in u.path and os.path.exists(long) else os.path.join(MEDIA, "film.mkv"), "video/x-matroska")
            return self.send(b"", "text/plain", 404)
        except (BrokenPipeError, ConnectionResetError):
            pass


XML = xmltv()
HLS_START = {}
if __name__ == "__main__":
    print(f"{len(CHANNELS)} chaînes, {len(MOVIES)} films, {len(SERIES)} séries, guide {len(XML) // 1024} Ko", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
