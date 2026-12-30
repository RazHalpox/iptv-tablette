#!/usr/bin/env bash
# Recopie les photos dans le journal du workflow, en texte codé. photos.sh DOSSIER LARGEUR
for f in "$1"/*.png; do
  [ -f "$f" ] || continue
  j="${f%.png}.jpg"
  if command -v sips > /dev/null; then sips -s format jpeg -s formatOptions 60 --resampleWidth "$2" "$f" --out "$j" > /dev/null
  else convert "$f" -resize "$2x" -quality 60 "$j"; fi
  echo "@@@ $(basename "$j")"
  base64 < "$j" | tr -d '\n' | fold -w 6000
  echo
done
echo "@@@ fin"
