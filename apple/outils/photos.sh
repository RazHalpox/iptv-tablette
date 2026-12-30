#!/usr/bin/env bash
# Recopie les photos dans le journal du workflow, en texte codé. photos.sh DOSSIER TAILLE (le plus grand côté, en pixels)
for f in "$1"/*.png; do
  [ -f "$f" ] || continue
  j="${f%.png}.jpg"
  if command -v sips > /dev/null; then sips -s format jpeg -s formatOptions 60 -Z "$2" "$f" --out "$j" > /dev/null
  else convert "$f" -resize "$2x$2" -quality 60 "$j"; fi
  echo "@@@ $(basename "$j")"
  base64 < "$j" | tr -d '\n' | fold -w 6000
  echo
done
echo "@@@ fin"
