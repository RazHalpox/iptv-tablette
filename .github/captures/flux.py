"""Prépare les chaînes de l'essai « image » : les mêmes images, dans des flux de plusieurs sortes.

flux0 : H.264 dont chaque image est annoncée par un séparateur (le cas général) ; flux1 : le même sans séparateurs ;
flux2 : H.264 entrelacé (chaînes HD classiques) ; flux3 : HEVC ; flux4 : MPEG-2 ; flux5 : une radio, sans image.
"""
import subprocess


def encoder(nom, *codec, image=True):
    entree = ["-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=25"] if image else []
    subprocess.run(["ffmpeg", "-v", "error", "-y", *entree, "-f", "lavfi", "-i", "sine=440:r=44100", "-t", "180", *codec, nom], check=True)


def sans_separateurs(source, cible):
    """ffmpeg en met toujours : ils deviennent ici des zéros, permis avant chaque unité."""
    b = bytearray(open(source, "rb").read())
    for k in range(0, len(b), 188):
        avec = b[k + 3] >> 4 & 3
        if not b[k + 1] & 0x40 or not avec & 1:
            continue
        i = k + (5 + b[k + 4] if avec == 3 else 4)
        if b[i:i + 3] != b"\0\0\1" or b[i + 3] & 0xF0 != 0xE0:
            continue
        i += 9 + b[i + 8]
        if b[i:i + 5] == b"\0\0\0\1\x09":
            b[i + 3] = b[i + 4] = b[i + 5] = 0
    open(cible, "wb").write(b)


X264 = ["-c:v", "libx264", "-preset", "ultrafast", "-b:v", "1500k", "-g", "50"]
encoder("flux0.ts", *X264, "-c:a", "aac")
sans_separateurs("flux0.ts", "flux1.ts")
encoder("flux2.ts", *X264, "-flags", "+ilme+ildct", "-x264opts", "tff=1", "-c:a", "ac3")
encoder("flux3.ts", "-c:v", "libx265", "-preset", "ultrafast", "-x265-params", "log-level=error:keyint=50", "-b:v", "1500k", "-c:a", "aac")
encoder("flux4.ts", "-c:v", "mpeg2video", "-b:v", "4M", "-g", "12", "-c:a", "mp2")
encoder("flux5.ts", "-c:a", "aac", image=False)
