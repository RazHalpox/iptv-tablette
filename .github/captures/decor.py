"""Film de démonstration (PARTIE=demo) : un lac au clair de lune, dont la lumière change au fil des minutes.

Les mires des autres essais se lisent bien mais ne sont pas jolies ; ici on veut montrer le lecteur en situation, et voir d'un coup
d'œil qu'un saut a changé d'endroit. Écrit court.mkv (26 minutes) dans le dossier courant.
"""
import math
import os
import random
import subprocess

from PIL import Image, ImageDraw, ImageFilter

L, H, EAU = 1280, 720, 470
random.seed(7)


def degrade(haut, bas, h, l=1):
    im = Image.new("RGB", (l, h))
    for y in range(h):
        k = y / max(1, h - 1)
        for x in range(l):
            im.putpixel((x, y), tuple(round(a + (b - a) * k) for a, b in zip(haut, bas)))
    return im


def montagnes(d, base, amplitude, couleur, graine):
    r = random.Random(graine)
    p = [r.uniform(0, 6.28) for _ in range(4)]
    pts = [(x, base - amplitude * (0.5 + 0.28 * math.sin(x / 190 + p[0]) + 0.16 * math.sin(x / 71 + p[1]) + 0.07 * math.sin(x / 23 + p[2]) + 0.03 * math.sin(x / 9 + p[3])))
           for x in range(0, L + 4, 4)]
    d.polygon([(0, EAU + 2)] + pts + [(L, EAU + 2)], fill=couleur)


ciel = degrade((10, 18, 52), (96, 84, 150), EAU).resize((L, EAU))
d = ImageDraw.Draw(ciel)
for _ in range(190):
    x, y, c = random.randrange(L), random.randrange(int(EAU * 0.75)), random.randrange(120, 255)
    d.ellipse((x, y, x + random.choice((1, 1, 2)), y + 1), fill=(c, c, 255))
halo = Image.new("L", (L, EAU), 0)
ImageDraw.Draw(halo).ellipse((860, 40, 1080, 260), fill=150)
ciel.paste((235, 230, 255), (0, 0), halo.filter(ImageFilter.GaussianBlur(46)))
d.ellipse((915, 95, 1025, 205), fill=(250, 246, 232))
for x, y, r in ((945, 130, 13), (985, 165, 9), (975, 118, 7), (950, 172, 6)):
    d.ellipse((x - r, y - r, x + r, y + r), fill=(233, 226, 212))
montagnes(d, EAU, 250, (58, 56, 112), 1)
montagnes(d, EAU, 170, (36, 38, 82), 2)
montagnes(d, EAU, 95, (18, 22, 52), 3)
fond = Image.new("RGB", (L, H))
fond.paste(ciel, (0, 0))
reflet = ciel.transpose(Image.FLIP_TOP_BOTTOM).crop((0, 0, L, H - EAU)).filter(ImageFilter.GaussianBlur(5))
fond.paste(Image.blend(reflet, Image.new("RGB", reflet.size, (14, 20, 52)), 0.45), (0, EAU))
fond.save("fond.png")

nuages = Image.new("RGBA", (L * 2, 260), (0, 0, 0, 0))
for _ in range(9):
    x, y, v = random.randrange(L * 2 - 420), random.randrange(20, 170), Image.new("L", (L * 2, 260), 0)
    e = ImageDraw.Draw(v)
    for _ in range(9):
        a, b, w, h = x + random.randrange(260), y + random.randrange(36), random.randrange(80, 170), random.randrange(18, 42)
        e.ellipse((a, b, a + w, b + h), fill=90)
    nuages.paste((226, 224, 250), (0, 0), v.filter(ImageFilter.GaussianBlur(11)))
nuages.save("nuages.png")

barque = Image.new("RGBA", (150, 150), (0, 0, 0, 0))
d = ImageDraw.Draw(barque)
d.polygon([(74, 8), (74, 98), (22, 98)], fill=(236, 232, 246, 255))
d.polygon([(80, 24), (80, 98), (122, 98)], fill=(205, 200, 226, 255))
d.line((77, 4, 77, 106), fill=(60, 44, 52, 255), width=4)
d.polygon([(10, 104), (140, 104), (118, 130), (34, 130)], fill=(74, 40, 46, 255))
barque.save("barque.png")

subprocess.run([
    "ffmpeg", "-y", "-v", "error", "-loop", "1", "-framerate", "12", "-i", "fond.png", "-loop", "1", "-framerate", "12", "-i", "nuages.png",
    "-loop", "1", "-framerate", "12", "-i", "barque.png", "-f", "lavfi", "-i", "sine=220", "-filter_complex",
    "[0][1]overlay=x='-mod(t*26,1280)':y=20[a];[a][2]overlay=x='mod(200+t*42,1430)-150':y='362+4*sin(t*1.7)'[b];"
    # La lumière passe de la nuit bleue à l'aube, puis au plein jour, et revient (un tour en 13 minutes)
    "[b]hue=h='70*sin(t/125)':s='1+0.25*sin(t/90)':b='0.55*sin(t/125)',format=yuv420p[v]",
    "-map", "[v]", "-map", "3:a", "-t", os.environ.get("DUREE", "1560"), "-c:v", "libx264", "-preset", "ultrafast", "-crf", "24", "-g", "24", "-c:a", "aac", "court.mkv"], check=True)
