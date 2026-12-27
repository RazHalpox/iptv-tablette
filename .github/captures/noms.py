"""Exploration : ce que TMDB répond quand on cherche une personne (réglage de la recherche par acteur)."""
import json, os, sys, urllib.parse, urllib.request
KEY = os.environ.get("TMDB_KEY", "").strip()


def get(path, extra=""):
    url = f"https://api.themoviedb.org/3/{path}?language=fr-FR{extra}"
    head = {"Accept": "application/json"}
    if len(KEY) > 40:
        head["Authorization"] = "Bearer " + KEY
    else:
        url += "&api_key=" + KEY
    with urllib.request.urlopen(urllib.request.Request(url, headers=head), timeout=20) as r:
        return json.load(r)


for q in """tom cruise|cruise|tom cru|dicaprio|di caprio|leonardo di caprio|omar sy|omar|jean dujardin|dujardin|louis de funes|de funes|belmondo|depardieu|kad merad|philippe lacheau|lacheau|christian clavier|clavier|dany boon|the rock|jcvd|jean claude van damme|van damme|zendaya|chris|max|lucy|will|leon|dune|avatar|batman|harry potter|rocky|alien|titanic|taxi|star wars|le grinch|joker|napoleon|gladiator|scream|matrix|christopher nolan|nolan|tarantino|quentin tarantino|spielberg|clint eastwood|eastwood|scarlett johansson|tom holland|gal gadot|jackie chan|bruce lee|jet li|jamel debbouze|jamel|alain delon|marion cotillard|lea seydoux|robert de niro|deniro|al pacino|50 cent|kevin hart|pitt|hanks|denzel|statham|jason statham|canal|tf1|sport|m6|tom cruze|brad pit|vin diesel|vin|mbappe|dexter|harry|james bond|la haine|the crown|will smith|michael jordan|jean reno|reno""".split("|"):
    r = get("search/person", "&include_adult=false&query=" + urllib.parse.quote(q)).get("results", [])
    print(f"{q:22} ({len(r):2}) " + " ; ".join(f"{p['name']} {p.get('popularity', 0):.1f} {(p.get('known_for_department') or '?')[:3]}" for p in r[:7]), flush=True)
for n in ("quentin tarantino", "clint eastwood", "tom cruise"):
    p = get("search/person", "&query=" + urllib.parse.quote(n))["results"][0]
    c = get(f"person/{p['id']}/combined_credits")
    print(n, "| rôles", len(c["cast"]), "| réalisés", len([x for x in c["crew"] if x.get("job") == "Director" and x.get("media_type") == "movie"]),
          "| emplois séries", sorted({x.get("job") for x in c["crew"] if x.get("media_type") == "tv"})[:12])
