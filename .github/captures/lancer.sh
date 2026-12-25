#!/usr/bin/env bash
# Prépare l'appareil simulé, installe la version d'essai et lance le parcours.
set -u
adb wait-for-device
if [ "$1" = "tablette" ]; then
  # Même définition et même finesse d'écran que la Honor MagicPad 4
  adb shell wm size 3000x1920
  adb shell wm density 400
fi
adb shell settings put global hidden_api_policy 1 || true
# L'appareil simulé est lent au démarrage : pas de fenêtre « ne répond pas » par-dessus l'appli
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
# Boîtier simulé jamais configuré : sans ça, la touche Accueil ne fait rien (Android 8)
if [ "$1" = "tele" ]; then
  adb shell settings put global device_provisioned 1
  adb shell settings put secure user_setup_complete 1
  adb shell settings put secure tv_user_setup_complete 1
fi
adb install -r -g app-debug.apk
sleep 20
timeout 1900 python3 .github/captures/scenario.py "$1"
adb logcat -d -b crash -t 300 | tail -120
exit 0
