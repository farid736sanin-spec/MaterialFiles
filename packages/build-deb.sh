#!/usr/bin/env bash
# Package Material Files Teal APK into a simple .deb that installs the APK under /opt.
# Do not run automatically; invoke explicitly: ./packages/build-deb.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/packages/MaterialFiles"
APK="$OUT/MaterialFiles.apk"
[[ -f "$APK" ]] || { echo "Missing $APK — run packages/build-release.sh first" >&2; exit 1; }

STAGE=$(mktemp -d)
NAME=materialfiles-teal
VER=1.7.5
mkdir -p "$STAGE/DEBIAN" "$STAGE/opt/$NAME"
cp -f "$APK" "$STAGE/opt/$NAME/MaterialFiles.apk"
cat > "$STAGE/DEBIAN/control" <<CTRL
Package: $NAME
Version: $VER
Section: utils
Priority: optional
Architecture: all
Maintainer: Bored Programmer <local@localhost>
Description: Material Files Teal customized Android APK (install on device via adb)
 This package only ships the APK file; it is not a native Linux desktop app.
CTRL
dpkg-deb --build "$STAGE" "$OUT/${NAME}_${VER}_all.deb"
rm -rf "$STAGE"
ls -lh "$OUT/${NAME}_${VER}_all.deb"
