"""Archive d'une chaîne, pour les replays : 90 minutes de vidéo en morceaux d'une minute (archive/arch000.ts à arch089.ts).

La minute et la seconde sont écrites dans l'image en chiffres, et en carrés noirs et blancs que replay.py sait relire."""
import os
import subprocess

X, PAS, COTE, Y = 16, 28, 24, 80  # premier carré, écart, côté, hauteur, dans une image de 480 × 270


def carre(i, quand=None):
    s = f"drawbox=x={X + i * PAS}:y={Y}:w={COTE}:h={COTE}:color=white:t=fill"
    return s + (f":enable='{quand}'" if quand else "")


# Carrés : 0 et 15 blancs, 1 noir (repères), 2 à 8 la minute, 9 à 14 la seconde (en binaire)
filtres = ["drawbox=x=0:y=70:w=480:h=44:color=black:t=fill", carre(0), carre(15)]
filtres += [carre(2 + b, f"mod(floor(t/60/{2 ** (6 - b)}),2)") for b in range(7)]
filtres += [carre(9 + b, f"mod(floor(mod(t,60)/{2 ** (5 - b)}),2)") for b in range(6)]
filtres += ["drawtext=text='%{pts\\:hms}':fontsize=56:fontcolor=white:x=(w-tw)/2:y=160", "drawbox=x='mod(t*40,440)':y=240:w=40:h=14:color=red:t=fill"]
os.makedirs("archive", exist_ok=True)
subprocess.run(["ffmpeg", "-v", "error", "-f", "lavfi", "-i", "color=c=0x405060:s=480x270:r=10", "-f", "lavfi", "-i", "sine=440:r=44100",
                "-t", "5400", "-vf", ",".join(filtres), "-c:v", "libx264", "-preset", "ultrafast", "-crf", "28", "-g", "20",
                "-force_key_frames", "expr:gte(t,n_forced*60)", "-c:a", "aac", "-b:a", "64k",
                "-f", "segment", "-segment_time", "60", "-segment_format", "mpegts", "-reset_timestamps", "0", "archive/arch%03d.ts"], check=True)
print(len(os.listdir("archive")), "minutes d'archive")

# Mise au point de l'essai (PARTIE=replay_videos) : la même minute encodée de plusieurs façons
if "replay_videos" in os.environ.get("PARTIE", ""):
    def variante(nom, taille, ips, fond=None, plus=()):
        ech = f"scale={taille}:flags=neighbor,fps={ips}"
        src = ["-f", "lavfi", "-i", "color=c=0x405060:s=480x270:r=1"]
        vf = ",".join(filtres) + "," + ech
        if fond:  # images plus lourdes, qui changent tout le temps
            src += ["-f", "lavfi", "-i", f"testsrc2=size={taille}:rate={ips}", "-f", "lavfi", "-i", "sine=440:r=44100"]
            graphe = ["-filter_complex", f"[0:v]{vf}[a];[1:v]crop=iw:ih/5:0:0[b];[a][b]overlay=0:0[v]", "-map", "[v]", "-map", "2:a"]
        else:
            src += ["-f", "lavfi", "-i", "sine=440:r=44100"]
            graphe = ["-vf", vf]
        subprocess.run(["ffmpeg", "-v", "error", *src, *graphe, "-t", "60", "-c:v", "libx264", "-preset", "ultrafast", "-crf", "28", "-g", str(ips * 2), *plus,
                        "-c:a", "aac", "-b:a", "64k", f"archive/{nom}.ts"], check=True)

    variante("v1_480x270_10", "480x270", 10)
    variante("v2_480x270_25", "480x270", 25)
    variante("v3_640x360_10", "640x360", 10)
    variante("v4_640x360_25", "640x360", 25)
    variante("v5_640x360_25_fond", "640x360", 25, True)
    variante("v6_1280x720_25_fond", "1280x720", 25, True)
