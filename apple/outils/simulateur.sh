#!/usr/bin/env bash
# Lance l'appli dans un iPhone et un iPad simulés : parcours automatique (voir Essai.kt), puis essai au doigt (ios/Essais).
P=ios/build/xcode/Build/Products
APPLI=$P/Debug-iphonesimulator/LunarTV.app
mkdir -p /tmp/photos
xcrun simctl list devices available | grep -E "iPhone|iPad|-- iOS" | head -30

preparer() { # nom de l'appareil
  export APPAREIL=$(xcrun simctl list devices available -j | python3 -c "
import json, sys
l = [d for v in json.load(sys.stdin)['devices'].values() for d in v if d['name'].startswith('$1')]
print(l[-1]['udid'] if l else '')")
  [ -n "$APPAREIL" ] || { echo "pas de $1"; return 1; }
  echo "=== $1 : $APPAREIL"
  xcrun simctl boot "$APPAREIL"; xcrun simctl bootstatus "$APPAREIL" > /dev/null
  xcrun simctl spawn "$APPAREIL" defaults write .GlobalPreferences AppleLanguages -array fr-FR
  xcrun simctl spawn "$APPAREIL" defaults write .GlobalPreferences AppleLocale fr_FR
  sleep 20 # le temps que l'appareil simulé finisse de s'installer : il ne répond pas bien avant
}

plantages() {
  find ~/Library/Logs/DiagnosticReports -name "LunarTV*" -newer /tmp/photos/depart 2>/dev/null | while read -r r; do echo "--- plantage : $r"; python3 - "$r" <<'FIN'
import json, sys
t = open(sys.argv[1]).read(); e, c = t.split("\n", 1); c = json.loads(c)
print(c.get("exception"), c.get("termination"), c.get("asi"))
f = next((x for x in c["threads"] if x.get("triggered")), c["threads"][0])
for x in f["frames"][:28]: print("  ", x.get("symbol", "?")[:150], x.get("sourceFile", ""), x.get("sourceLine", ""))
FIN
  done
  touch /tmp/photos/depart
}

parcourir() { # préfixe des photos, parcours
  xcrun simctl install "$APPAREIL" "$APPLI" || return
  python3 outils/essai.py ios "/tmp/photos/$1" "$(cat "$2")" -- xcrun simctl launch --console-pty --terminate-running-process "$APPAREIL" com.razhalpox.lunartv
  for f in "/tmp/photos/$1"/*.png; do [ -f "$f" ] && mv "$f" "/tmp/photos/$1_$(basename "$f")"; done; rmdir "/tmp/photos/$1" 2>/dev/null
  plantages
}

au_doigt() {
  xcrun simctl terminate "$APPAREIL" com.razhalpox.lunartv 2>/dev/null
  xcrun simctl uninstall "$APPAREIL" com.razhalpox.lunartv
  local x=$(ls $P/*.xctestrun | head -1)
  perl -e 'alarm shift; exec @ARGV' 900 xcodebuild test-without-building -xctestrun "$x" -destination "id=$APPAREIL" 2>&1 | grep -E "^@@|^   |error:|Test Case|failed|passed|\*\*" | cut -c1-260
  plantages
}
touch /tmp/photos/depart
journal() { # ce que dit VLC des sous-titres
  LIMITE=60 SIMCTL_CHILD_LUNAR_VLC_JOURNAL=1 python3 outils/essai.py ios /tmp/photos/j "attendre 6; onglet MOVIES; lire_film 1; lecture; texte 0; attendre 4; photo vlc" -- \
    xcrun simctl launch --console-pty --terminate-running-process "$APPAREIL" com.razhalpox.lunartv > /tmp/journal.log 2>&1
  mv /tmp/photos/j/vlc.png /tmp/photos/tel_18_vlc_texte.png; rm -rf /tmp/photos/j
  grep -E "^@@" /tmp/journal.log | cut -c1-200
  grep -iE "freetype|subsdec|spu|font|text|blend|vout|opengl|error|warning" /tmp/journal.log | sed -E 's/^[0-9: .-]+LunarTV\[[0-9:]+\] //; s/0x[0-9a-f]+//g' | sort | uniq -c | sort -rn | head -70 | cut -c1-230
}
if preparer "iPhone 17"; then parcourir tel outils/parcours_ios.txt; journal; au_doigt; xcrun simctl shutdown "$APPAREIL"; fi
if preparer "iPad Pro 11"; then parcourir ipad outils/parcours_ipad.txt; au_doigt; xcrun simctl shutdown "$APPAREIL"; fi
rm -f /tmp/photos/depart
exit 0
