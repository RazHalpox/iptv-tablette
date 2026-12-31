#!/usr/bin/env bash
# Faux fournisseur et vidéos d'essai : les mêmes que pour les captures d'écran de l'appli Android, sur cette machine.
set -e
D=$(cd "$(dirname "$0")/../.." && pwd)
mkdir -p /tmp/media /tmp/faux && cd /tmp/media
if [ ! -f direct.ts ]; then
  ffmpeg -v error -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 120 -c:v libx264 -preset ultrafast -b:v 900k -g 50 -pix_fmt yuv420p -c:a aac direct.ts
  mkdir -p hls && (cd hls && openssl rand 16 > cle.key && printf 'http://127.0.0.1:8080/hls/cle.key\ncle.key\n' > cle.info
    ffmpeg -v error -i ../direct.ts -c copy -f hls -hls_time 4 -hls_list_size 0 -hls_segment_filename 'clair%03d.ts' clair.m3u8
    ffmpeg -v error -i ../direct.ts -c copy -f hls -hls_time 4 -hls_list_size 0 -hls_key_info_file cle.info -hls_segment_filename 'code%03d.ts' code.m3u8)
  # Un sous-titre toutes les 3 secondes, comme dans un vrai film (un seul très long ne se verrait plus après une reprise de lecture)
  python3 - > s.srt <<'FIN'
def h(s): return "%02d:%02d:%02d" % (s // 3600, s // 60 % 60, s % 60)
for n, s in enumerate(range(1, 1416, 3), 1): print("%d\n%s,000 --> %s,000\nSous-titre d'essai, %s\n" % (n, h(s), h(s + 3), h(s)))
FIN
  ffmpeg -v error -f lavfi -i testsrc2=size=640x360:rate=12 -f lavfi -i sine=440 -i s.srt -i s.srt -map 0:v -map 1:a -map 1:a -map 2:s -map 3:s \
    -metadata:s:a:0 language=fre -metadata:s:a:1 language=eng -metadata:s:s:0 language=fre -metadata:s:s:1 language=eng \
    -t 1420 -c:v libx264 -preset ultrafast -b:v 200k -g 24 -pix_fmt yuv420p -c:a aac -c:s srt film.mkv
fi
if [ ! -f film.mp4 ]; then # pour le lecteur d'Apple, qui ne lit pas les mkv
  ffmpeg -v error -f lavfi -i testsrc2=size=1280x720:rate=24 -f lavfi -i sine=440 -f lavfi -i sine=880 -i s.srt -map 0:v -map 1:a -map 2:a -map 3:s \
    -metadata:s:a:0 language=fra -metadata:s:a:1 language=eng -metadata:s:s:0 language=fra -disposition:a:1 0 \
    -t 600 -c:v libx264 -preset ultrafast -b:v 400k -g 48 -pix_fmt yuv420p -c:a aac -c:s mov_text -movflags +faststart film.mp4
fi
# Un petit film par taille d'image, pour la vignette de qualité du lecteur (mkv pour VLC, mp4 pour le lecteur d'Apple)
for t in 3840x1740 3840x2160 1920x800 1440x1080 1280x536 720x576; do
  [ -f taille_$t.mp4 ] && continue
  ffmpeg -v error -f lavfi -i testsrc2=size=$t:rate=5 -f lavfi -i sine=440 -t 60 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -g 10 -c:a aac taille_$t.mkv
  ffmpeg -v error -i taille_$t.mkv -c copy -movflags +faststart taille_$t.mp4
done
export PARTIE=qualite # ces films apparaissent dans la liste du faux fournisseur
python3 - "$D/.github/captures/serveur.py" <<'FIN'
import sys
s = open(sys.argv[1], encoding="utf-8").read().replace("10.0.2.2", "127.0.0.1")
a = '            if u.path.startswith(("/movie/", "/series/", "/timeshift/")):\n'
assert a in s, "le faux fournisseur a changé"
s = s.replace(a, a + '                if u.path.endswith(".mp4"):\n                    t = re.search(r"/97(\\d\\d)\\.", u.path)\n                    return self.file(os.path.join(MEDIA, f"taille_{TAILLES[int(t[1])]}.mp4" if t else "film.mp4"), "video/mp4")\n')
open("/tmp/faux/serveur.py", "w", encoding="utf-8").write(s)
FIN
nohup python3 /tmp/faux/serveur.py > /tmp/faux/serveur.log 2>&1 &
for k in $(seq 1 60); do curl -s -o /dev/null "http://127.0.0.1:8080/player_api.php" && break; sleep 2; done
cat /tmp/faux/serveur.log
