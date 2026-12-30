#!/usr/bin/env bash
# Lance l'appli dans un iPhone et un iPad simulés, et la photographie (voir Essai.kt).
APPLI=ios/build/xcode/Build/Products/Debug-iphonesimulator/LunarTV.app
xcrun simctl list devices available | grep -E "iPhone|iPad" | head -30
essayer() { # nom de l'appareil, préfixe des photos, parcours
  export APPAREIL=$(xcrun simctl list devices available -j | python3 -c "
import json, sys
l = [d for v in json.load(sys.stdin)['devices'].values() for d in v if d['name'].startswith('$1')]
print(l[-1]['udid'] if l else '')")
  [ -n "$APPAREIL" ] || { echo "pas de $1"; return; }
  echo "=== $1 : $APPAREIL"
  xcrun simctl boot "$APPAREIL"; xcrun simctl bootstatus "$APPAREIL" > /dev/null
  xcrun simctl spawn "$APPAREIL" defaults write .GlobalPreferences AppleLanguages -array fr-FR
  xcrun simctl spawn "$APPAREIL" defaults write .GlobalPreferences AppleLocale fr_FR
  xcrun simctl install "$APPAREIL" "$APPLI" || return
  python3 outils/essai.py ios "/tmp/photos/$2" "$(cat "$3")" -- xcrun simctl launch --console-pty --terminate-running-process "$APPAREIL" com.razhalpox.lunartv
  for f in "/tmp/photos/$2"/*.png; do [ -f "$f" ] && mv "$f" "/tmp/photos/$2_$(basename "$f")"; done; rmdir "/tmp/photos/$2" 2>/dev/null
  # Plantage éventuel
  find ~/Library/Logs/DiagnosticReports -name "LunarTV*" -newer "$APPLI" 2>/dev/null | tail -1 | while read -r r; do echo "--- plantage : $r"; head -c 6000 "$r"; done
  xcrun simctl shutdown "$APPAREIL"
}
mkdir -p /tmp/photos
essayer "iPhone 17" tel outils/parcours.txt
essayer "iPad Pro 11" ipad outils/parcours.txt
exit 0
