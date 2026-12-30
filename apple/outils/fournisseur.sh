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
  printf '1\n00:00:01,000 --> 00:20:00,000\nSous-titre d essai\n' > s.srt
  ffmpeg -v error -f lavfi -i testsrc2=size=640x360:rate=12 -f lavfi -i sine=440 -i s.srt -i s.srt -map 0:v -map 1:a -map 1:a -map 2:s -map 3:s \
    -metadata:s:a:0 language=fre -metadata:s:a:1 language=eng -metadata:s:s:0 language=fre -metadata:s:s:1 language=eng \
    -t 1420 -c:v libx264 -preset ultrafast -b:v 200k -g 24 -pix_fmt yuv420p -c:a aac -c:s srt film.mkv
fi
sed 's/10\.0\.2\.2/127.0.0.1/g' "$D/.github/captures/serveur.py" > /tmp/faux/serveur.py
nohup python3 /tmp/faux/serveur.py > /tmp/faux/serveur.log 2>&1 &
for k in $(seq 1 60); do curl -s -o /dev/null "http://127.0.0.1:8080/player_api.php" && break; sleep 2; done
cat /tmp/faux/serveur.log
