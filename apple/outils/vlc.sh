#!/usr/bin/env bash
# Prépare le VLC livré avec l'appli Mac : celui de VideoLAN, sans ce qui ne sert pas à lire une vidéo.
# Utilisation : vlc.sh DOSSIER (lunar/build/vlc)
set -euo pipefail
PUCE=$(uname -m) # arm64 (puces Apple) ou x86_64 (Intel)
[ "$PUCE" = arm64 ] && SORTE=arm64 || SORTE=intel64
CIBLE="$1/macos-$([ "$PUCE" = arm64 ] && echo arm64 || echo x64)/vlc"
SITE=https://get.videolan.org/vlc/last/macosx
NOM=$(curl -fsSL "$SITE/" | grep -oE "vlc-[0-9.]+-$SORTE\.dmg" | sort -u | tail -1)
echo "VLC : $NOM"
T=$(mktemp -d)
curl -fsSL -o "$T/vlc.dmg" "$SITE/$NOM"
# Somme de contrôle publiée par VideoLAN
if curl -fsSL -o "$T/somme" "$SITE/$NOM.sha256"; then
  [ "$(shasum -a 256 "$T/vlc.dmg" | cut -d' ' -f1)" = "$(cut -d' ' -f1 "$T/somme")" ] || { echo "::error::VLC : fichier abîmé"; exit 1; }
fi
hdiutil attach -nobrowse -readonly -mountpoint "$T/volume" "$T/vlc.dmg" > /dev/null
V="$T/volume/VLC.app/Contents/MacOS"
rm -rf "$CIBLE" && mkdir -p "$CIBLE/lib" "$CIBLE/plugins"
cp "$V"/lib/libvlc.dylib "$V"/lib/libvlccore.dylib "$CIBLE/lib/"
cp "$V"/plugins/*.dylib "$CIBLE/plugins/"
hdiutil detach "$T/volume" > /dev/null
cd "$CIBLE/plugins"
# Fenêtres de VLC, envoi vers d'autres appareils, gravure, visualisations, encodeurs, disques, caméras…
rm -f libmacosx_plugin.dylib libminimal_macosx* liblua_plugin.dylib lib*stream_out* libmux_* libaccess_output* libx26* libvisual* libglspectrum* \
  libprojectm* libgoom* libskins* libncurses* librc_plugin* liboldrc* libhttp_plugin.dylib.old libdvd* liblibbluray* libbluray* libcdda* libvcd* libscreen* \
  libavcapture* libaccess_srt* libaccess_output_srt* libspatialaudio* libgme* libfluidsynth* libsid* libmod_plugin* libtheora_enc* libdaap* libmtp* \
  libupnp* libsap* libpodcast* libbonjour* libchromecast* libmicrodns* libdemux_chromecast* libsyphon* libcaca* libaa_plugin* libequalizer* libscaletempo_pitch* || true
ls | wc -l
du -sh "$CIBLE"
