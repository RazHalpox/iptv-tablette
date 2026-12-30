#!/usr/bin/env bash
# Télécharge VLC pour iPhone et iPad (VLCKit, fabriqué par VideoLAN) dans apple/ios/build.
set -euo pipefail
ADRESSE=https://download.videolan.org/pub/cocoapods/prod/MobileVLCKit-3.7.2-3e42ae47-79128878.tar.xz
SOMME=77b867667e5e62aa4062e71b7a4f76a0e2f505425916091c0eb0f94d9ad4af80 # publiée avec le paquet CocoaPods
D=$(cd "$(dirname "$0")/../ios" && pwd)/build
mkdir -p "$D" && cd "$D"
[ -d MobileVLCKit.xcframework ] && exit 0
curl -fsSL --retry 3 -o vlckit.tar.xz "$ADRESSE"
echo "$SOMME  vlckit.tar.xz" | shasum -a 256 -c -
rm -rf paquet && mkdir paquet && tar xf vlckit.tar.xz -C paquet
mv "$(find paquet -maxdepth 3 -name MobileVLCKit.xcframework | head -1)" .
rm -rf paquet vlckit.tar.xz
ls MobileVLCKit.xcframework
for f in MobileVLCKit.xcframework/*/MobileVLCKit.framework/MobileVLCKit; do file "$f" | cut -c1-200; du -sh "$f"; done
