#!/usr/bin/env bash
# Lance l'appli dans un iPhone et un iPad simulés : parcours automatique (voir Essai.kt), puis essai au doigt (ios/Essais).
# simulateur.sh final : seulement le parcours automatique de l'iPhone, avec la version définitive (projet_ios.sh simulateur-final)
P=ios/build/xcode/Build/Products
APPLI=$P/$([ "${1:-}" = final ] && echo Release || echo Debug)-iphonesimulator/LunarTV.app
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

internet() { # ce que répondent les mêmes serveurs au Mac lui-même (voir l'étape « internet » du parcours)
  for a in https://image.tmdb.org/ https://api.themoviedb.org/3/configuration https://api.github.com/rate_limit; do
    echo "   Mac : $a $(curl -sS -o /dev/null -m 20 -w '%{http_code} en %{time_total} s' "$a" 2>&1)"
  done
}

journal_reseau() { # ce que dit Apple des connexions ratées, les plus fréquentes d'abord (sans la fin des adresses, où se trouve la clé TMDB)
  xcrun simctl spawn "$APPAREIL" log show --last 15m --style compact --predicate 'process == "LunarTV" AND (messageType == error OR messageType == fault) AND (subsystem == "com.apple.network" OR subsystem == "com.apple.CFNetwork" OR subsystem == "com.apple.securityd")' 2>/dev/null |
    sed -E 's/(https?:[^ ?]*)\?[^ ,})"]*/\1/g; s/(api_key|Bearer)[= ][^ ,&})"]*//g; s/^[^ ]+ [^ ]+ +//; s/0x[0-9a-f]+/0x/g; s/\[C[0-9.]+/[C/g; s/<[0-9A-F-]{36}>\.<[0-9]+>/<>/g; s/\[[0-9]+:[0-9a-f]+\]//' | cut -c1-260 | sort | uniq -c | sort -rn | head -30
}

parcourir() { # préfixe des photos, parcours
  xcrun simctl install "$APPAREIL" "$APPLI" || return
  internet
  LIMITE=700 python3 outils/essai.py ios "/tmp/photos/$1" "$(cat "$2")" -- xcrun simctl launch --console-pty --terminate-running-process "$APPAREIL" com.razhalpox.lunartv | tee /tmp/parcours.log
  if grep -qE "^@@reseau|^@@internet .*Exception" /tmp/parcours.log; then echo "--- connexions ratées"; internet; journal_reseau; fi
  for f in "/tmp/photos/$1"/*.png; do [ -f "$f" ] && mv "$f" "/tmp/photos/$1_$(basename "$f")"; done; rmdir "/tmp/photos/$1" 2>/dev/null
  plantages
}

au_doigt() {
  xcrun simctl terminate "$APPAREIL" com.razhalpox.lunartv 2>/dev/null
  xcrun simctl uninstall "$APPAREIL" com.razhalpox.lunartv
  local x=$(ls $P/*.xctestrun | head -1)
  rm -f /tmp/photos/code_affiche.txt
  python3 outils/transfert.py 840 & local autre=$!
  perl -e 'alarm shift; exec @ARGV' 900 xcodebuild test-without-building -xctestrun "$x" -destination "id=$APPAREIL" 2>&1 | grep -E "^@@|^   |error:|Test Case|failed|passed|\*\*" | grep -vE "^ +t = " | cut -c1-260
  kill $autre 2>/dev/null
  plantages
}
touch /tmp/photos/depart
if [ "${1:-}" = final ]; then
  if preparer "iPhone 17"; then parcourir final outils/parcours_ios.txt; fi
  rm -f /tmp/photos/depart
  exit 0
fi
if preparer "iPhone 17"; then parcourir tel outils/parcours_ios.txt; au_doigt; xcrun simctl shutdown "$APPAREIL"; fi
if preparer "iPad Pro 11"; then parcourir ipad outils/parcours_ipad.txt; au_doigt; xcrun simctl shutdown "$APPAREIL"; fi
rm -f /tmp/photos/depart
exit 0
