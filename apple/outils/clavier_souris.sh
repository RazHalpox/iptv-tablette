#!/usr/bin/env bash
# Se sert de l'appli comme quelqu'un : tape la playlist au clavier, clique, fait défiler (sur Linux, avec xdotool).
# Utilisation (dans xvfb-run, écran de 1280x800) : clavier_souris.sh DOSSIER_DES_PHOTOS
D=$1; mkdir -p "$D"
rm -rf /tmp/lunar2; export LUNAR_DOSSIER=/tmp/lunar2
openbox > /dev/null 2>&1 &
sleep 1
gradle :lunar:run -Pessai --no-daemon --console=plain -q > /tmp/clavier.log 2>&1 &
for k in $(seq 1 90); do W=$(xdotool search --name "^Lunar TV$" 2>/dev/null | tail -1); [ -n "$W" ] && break; sleep 1; done
sleep 6
xdotool windowmove "$W" 0 0; xdotool windowsize "$W" 1280 780; xdotool windowfocus "$W"; sleep 2
photo() { sleep "${2:-1.5}"; import -window root "$D/$1.png" && echo "   photo $1"; }
clic() { xdotool mousemove "$1" "$2"; sleep 0.2; xdotool click "${3:-1}"; sleep 0.6; }
photo c01_debut
# Champs de la playlist : adresse, utilisateur, mot de passe (Tab passe de l'un à l'autre)
clic 640 575; xdotool type --delay 25 "http://127.0.0.1:8080"; xdotool key Tab; xdotool type --delay 25 "essai"; xdotool key Tab; xdotool type --delay 25 "secret"
photo c02_saisie
xdotool key Return; sleep 14
photo c03_apres_connexion
grep -v "^@@" /tmp/clavier.log | tail -5
W=$(xdotool search --name "^Lunar TV$" | tail -1)
echo "fenêtre $W : $(xdotool getwindowgeometry "$W" | tr '\n' ' ')"
clic 686 543; sleep 1 # « Plus tard »
clic 80 282; photo c04_direct 2
clic 700 300 3; photo c05_clic_droit
xdotool key Escape; photo c06_echap
clic 700 300; sleep 6; xdotool mousemove 600 500; sleep 6; photo c07_lecture_sans_commandes 1
xdotool mousemove_relative 30 20; photo c08_souris_bouge 0.7
for k in 1 2 3; do xdotool click 5; sleep 0.1; done; photo c09_molette 0.3
xdotool click --repeat 2 --delay 90 1; photo c10_double_clic 2.5
xdotool key Escape; photo c11_echap 2.5
xdotool key g; photo c12_guide 2
xdotool key Escape; sleep 1; xdotool key Up; photo c13_chaine_suivante 5
xdotool key l; photo c14_liste 1.5
xdotool key Escape; sleep 1; xdotool key Escape; photo c15_retour 2
xdotool mousemove 700 500; for k in $(seq 1 12); do xdotool click 5; done; photo c16_defilement
clic 80 170; sleep 1; xdotool key Escape; xdotool key Escape; xdotool key Escape; photo c17_accueil_echap 2
clic 80 222; sleep 1; clic 640 90; xdotool type --delay 40 "avengers"; photo c18_recherche 4
echo "--- journal"; grep -iE "exception|error|erreur" /tmp/clavier.log | head -20; tail -3 /tmp/clavier.log
xdotool windowclose "$W" 2>/dev/null; sleep 2; pkill -f "com.razhalpox.iptvtablette.MainKt"; exit 0
