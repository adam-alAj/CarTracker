#!/bin/sh
# Pack the private setup code into an unsigned APK, then align and sign it.
# Usage: embed_setup.sh unsigned.apk setup.txt keystore.p12 password.txt out.apk
# Needs zip, zipalign and apksigner.
set -eu
[ $# -eq 5 ] || { sed -n 3p "$0"; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/assets"; cp "$2" "$tmp/assets/setup.txt"; cp "$1" "$tmp/in.apk"
(cd "$tmp" && zip -q in.apk assets/setup.txt)
zipalign -f -p 4 "$tmp/in.apk" "$tmp/aligned.apk"
apksigner sign --ks "$3" --ks-pass "file:$4" --out "$5" "$tmp/aligned.apk"
rm -f "$5.idsig"
