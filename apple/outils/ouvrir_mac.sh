#!/usr/bin/env bash
# Ouvre l'appli comme un double-clic dans le Finder (icône dans le Dock…) et recopie ce qu'elle écrit.
# Utilisation : ouvrir_mac.sh "/chemin/Lunar TV.app"
S=$(mktemp)
V=()
for n in LUNAR_ESSAI LUNAR_DOSSIER LUNAR_VLC_JOURNAL; do [ -n "${!n:-}" ] && V+=(--env "$n=${!n}"); done
open -n "${V[@]}" --stdout "$S" --stderr "$S" "$1" || exit 1
exec tail -n +1 -F "$S"
