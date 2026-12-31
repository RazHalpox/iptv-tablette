"""Images claires pour l'essai de la ligne des saisons (PARTIE=saisons) : ciel d'été, nuages et collines, dans /tmp/media/decor.

Une image de fond claire est le cas difficile : une bande sombre ou un reste de texte s'y voit tout de suite.
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

L, H = 1280, 720
SORTIE = "/tmp/media/decor"
os.makedirs(SORTIE, exist_ok=True)


def degrade(haut, bas, l, h):
    im = Image.new("RGB", (1, h))
    for y in range(h):
        im.putpixel((0, y), tuple(round(a + (b - a) * y / (h - 1)) for a, b in zip(haut, bas)))
    return im.resize((l, h))


def nuage(im, x, y, taille, r):
    v = Image.new("L", im.size, 0)
    d = ImageDraw.Draw(v)
    for _ in range(16):
        a, b = x + r.uniform(-1, 1) * taille, y + r.uniform(-0.18, 0.12) * taille
        w = taille * r.uniform(0.25, 0.6) * (1 - 0.5 * abs(a - x) / taille)
        d.ellipse((a - w, b - w * 0.55, a + w, b + w * 0.5), fill=235)
    v = v.filter(ImageFilter.GaussianBlur(taille / 16))
    im.paste((176, 196, 232), (0, round(taille * 0.07)), v)
    im.paste((255, 255, 255), (0, 0), v.filter(ImageFilter.GaussianBlur(2)))


def colline(d, base, haut, couleur, graine):
    r = random.Random(graine)
    p = [r.uniform(0, 6.28) for _ in range(3)]
    d.polygon([(0, H)] + [(x, base - haut * (0.6 * math.sin(x / 260 + p[0]) + 0.3 * math.sin(x / 97 + p[1]) + 0.1 * math.sin(x / 31 + p[2]))) for x in range(0, L + 8, 8)] + [(L, H)], fill=couleur)


def paysage(graine, haut=(38, 92, 205), bas=(196, 228, 255)):
    r = random.Random(graine)
    im = degrade(haut, bas, L, H)
    for _ in range(7):
        nuage(im, r.randrange(L), r.randrange(40, 380), r.randrange(110, 230), r)
    d = ImageDraw.Draw(im)
    colline(d, 560, 46, (92, 168, 120), graine)
    colline(d, 610, 40, (58, 140, 92), graine + 1)
    colline(d, 665, 30, (34, 108, 70), graine + 2)
    return im


paysage(5).save(f"{SORTIE}/fond.jpg", quality=90)
paysage(11, (28, 70, 178), (170, 214, 255)).crop((400, 0, 880, 720)).resize((500, 750), Image.LANCZOS).save(f"{SORTIE}/affiche.jpg", quality=90)
TEINTES = [((38, 92, 205), (196, 228, 255)), ((236, 128, 84), (255, 222, 170)), ((92, 70, 190), (238, 190, 226)), ((20, 120, 170), (190, 240, 236)), ((58, 104, 200), (255, 236, 200)), ((196, 84, 132), (255, 214, 190))]
for k, (a, b) in enumerate(TEINTES):
    im = paysage(20 + k, a, b)
    im.save(f"{SORTIE}/grand{k}.jpg", quality=90)
    im.resize((480, 270), Image.LANCZOS).save(f"{SORTIE}/ep{k}.jpg", quality=88)
