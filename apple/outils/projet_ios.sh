#!/usr/bin/env bash
# Fabrique l'appli iPhone et iPad. Utilisation : projet_ios.sh simulateur|simulateur-final|appareil
# simulateur-final : la version définitive (optimisée, comme le .ipa), mais pour un appareil simulé
# (il faut un Mac avec Xcode, XcodeGen, et Java 21 avec Gradle)
set -euo pipefail
SORTE=$1
A=$(cd "$(dirname "$0")/.." && pwd)
cd "$A"
bash outils/vlckit.sh
if [ "$SORTE" = simulateur ]; then
  CIBLE=IosSimulatorArm64; MODE=Debug; SDK=iphonesimulator; DOSSIER=iosSimulatorArm64/debugFramework; ESSAI=-Pessai
elif [ "$SORTE" = simulateur-final ]; then
  CIBLE=IosSimulatorArm64; MODE=Release; SDK=iphonesimulator; DOSSIER=iosSimulatorArm64/releaseFramework; ESSAI=
else
  CIBLE=IosArm64; MODE=Release; SDK=iphoneos; DOSSIER=iosArm64/releaseFramework; ESSAI=
fi
gradle ":lunar:link${MODE}Framework${CIBLE}" $ESSAI --no-daemon --console=plain
rm -rf "ios/build/commun/$SDK" && mkdir -p "ios/build/commun/$SDK"
cp -R "lunar/build/bin/$DOSSIER/LunarCommun.framework" "ios/build/commun/$SDK/"
cd ios
export LUNAR_VERSION=$(tr -d ' \n\r' < ../../version.txt) LUNAR_BUILD=${GITHUB_RUN_NUMBER:-1}
# VLCKit est livré en bibliothèque à incorporer (dynamique) ou à souder dans l'appli (statique) selon les versions
if file build/MobileVLCKit.xcframework/*/MobileVLCKit.framework/MobileVLCKit | grep -q "dynamically linked"; then export LUNAR_VLC_DEDANS=true; else export LUNAR_VLC_DEDANS=false; fi
xcodegen generate --quiet
if [ "$SORTE" = simulateur ]; then
  xcodebuild -project LunarTV.xcodeproj -scheme LunarTV -configuration Debug -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
    -derivedDataPath build/xcode ARCHS=arm64 ONLY_ACTIVE_ARCH=NO CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO COMPILER_INDEX_STORE_ENABLE=NO build-for-testing
elif [ "$SORTE" = simulateur-final ]; then
  xcodebuild -project LunarTV.xcodeproj -scheme LunarTV -configuration Release -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
    -derivedDataPath build/xcode ARCHS=arm64 ONLY_ACTIVE_ARCH=NO CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO COMPILER_INDEX_STORE_ENABLE=NO build
else
  # Sans signature : Sideloadly, AltStore ou Xcode la mettent au moment de l'installation
  xcodebuild -project LunarTV.xcodeproj -scheme LunarTV -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
    -derivedDataPath build/xcode ARCHS=arm64 ONLY_ACTIVE_ARCH=NO CODE_SIGNING_ALLOWED=NO COMPILER_INDEX_STORE_ENABLE=NO build
  P=build/Payload
  rm -rf "$P" && mkdir -p "$P" && cp -R build/xcode/Build/Products/Release-iphoneos/LunarTV.app "$P/"
  (cd build && rm -f LunarTV.ipa && zip -qry LunarTV.ipa Payload)
  ls -la build/LunarTV.ipa
fi
