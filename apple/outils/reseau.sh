#!/usr/bin/env bash
# Connexions ratées pendant les essais : la faute de l'appli, de l'appareil simulé ou du réseau de la machine ?
# Les mêmes connexions, au même moment, sur le Mac et dans un iPhone simulé ; tout ce qui passe par le réseau est noté à côté.
D=$(cd "$(dirname "$0")" && pwd)
mkdir -p /tmp/reseau && cd /tmp/reseau
swiftc -O "$D/reseau.swift" -o sur_mac && xcrun -sdk iphonesimulator swiftc -O -target arm64-apple-ios16.0-simulator "$D/reseau.swift" -o sur_iphone || exit 1
CARTE=$(route -n get default | awk '/interface:/ {print $2}')
echo "carte réseau : $CARTE, $(ifconfig "$CARTE" | grep -oE 'mtu [0-9]+'), $(sysctl net.inet.tcp.tso)"
sudo tcpdump -i "$CARTE" -s 100 -w /tmp/reseau/tout.pcap 'tcp port 443' 2> /dev/null &
APPAREIL=$(xcrun simctl list devices available -j | python3 -c "
import json, sys
l = [d for v in json.load(sys.stdin)['devices'].values() for d in v if d['name'].startswith('iPhone 17')]
print(l[-1]['udid'])")
xcrun simctl boot "$APPAREIL"; xcrun simctl bootstatus "$APPAREIL" > /dev/null
./sur_mac mac "${1:-300}" & M=$!
xcrun simctl spawn "$APPAREIL" "$PWD/sur_iphone" iphone "${1:-300}" & I=$!
wait $M $I
sudo pkill tcpdump; sleep 2
echo "--- ce qui est passé par le réseau"
sudo chmod a+r tout.pcap
tcpdump -r tout.pcap -nn -tt 2>/dev/null | python3 "$D/reseau.py"
echo "--- ce que dit l'iPhone simulé"
xcrun simctl spawn "$APPAREIL" log show --last 8m --style compact --predicate 'process == "sur_iphone" AND (messageType == error OR messageType == fault)' 2>/dev/null |
  sed -E 's/(https?:[^ ?]*)\?[^ ,})"]*/\1/g; s/^[^ ]+ [^ ]+ +//; s/0x[0-9a-f]+/0x/g; s/\[C[0-9.]+/[C/g; s/<[0-9A-F-]{36}>\.<[0-9]+>/<>/g; s/\[[0-9]+:[0-9a-f]+\]//' | cut -c1-260 | sort | uniq -c | sort -rn | head -30
exit 0
