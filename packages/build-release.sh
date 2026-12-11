#!/usr/bin/env bash
# Build Material Files Teal release APK on Linux and copy into packages/MaterialFiles/
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/packages/MaterialFiles"
mkdir -p "$OUT"

export ANDROID_HOME="${ANDROID_HOME:-/home/user/development/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME="${JAVA_HOME:-/home/user/development/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"

cd "$ROOT"
chmod +x gradlew

echo "==> Building release APK..."
./gradlew :app:assembleRelease --no-daemon

APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$APK" ]]; then
  echo "No APK produced at $APK" >&2
  exit 1
fi

echo "==> Building release bundle..."
./gradlew :app:bundleRelease --no-daemon || true
AAB="$ROOT/app/build/outputs/bundle/release/app-release.aab"

cp -f "$APK" "$OUT/MaterialFiles.apk"
cp -f "$APK" "$OUT/MaterialFiles-Teal.apk"
if [[ -f "${AAB:-}" ]]; then
  # Keep .aab for Play upload — do NOT sideload this file on a phone.
  cp -f "$AAB" "$OUT/MaterialFiles.aab"
fi

# Preview icon if available
ICON="$(find app/src/main/res/mipmap-xxxhdpi -name 'launcher_icon.png' 2>/dev/null | head -n1 || true)"
if [[ -n "$ICON" ]]; then
  cp -f "$ICON" "$OUT/launcher_icon.png"
fi

(
  cd "$OUT"
  sha256sum MaterialFiles.apk MaterialFiles-Teal.apk > SHA256SUMS 2>/dev/null || true
  if [[ -f MaterialFiles.aab ]]; then
    sha256sum MaterialFiles.aab >> SHA256SUMS
  fi
)

cat > "$OUT/INSTALL.txt" <<'EOF'
Install MaterialFiles.apk (or MaterialFiles-Teal.apk) — same file.

Do NOT install MaterialFiles.aab (Play App Bundle; phones cannot sideload it).

Requirements:
- Android 6.0+ (API 23)
- Transfer via USB / adb / Files app — avoid WhatsApp (often corrupts APKs)

adb install -r MaterialFiles.apk

Package id: me.boredprogrammer.materialfilesteal
EOF

ls -lh "$OUT"/MaterialFiles.* "$OUT"/INSTALL.txt "$OUT"/SHA256SUMS 2>/dev/null || ls -lh "$OUT"

if command -v paplay >/dev/null 2>&1; then
  paplay /usr/share/sounds/freedesktop/stereo/complete.oga 2>/dev/null || true
elif command -v aplay >/dev/null 2>&1; then
  aplay /usr/share/sounds/alsa/Front_Left.wav 2>/dev/null || true
fi

echo "Release APK: $OUT/MaterialFiles.apk"
echo "Note: Material Files is Android-only; this builds the APK on Linux (not a desktop binary)."
echo "Debian (optional): ./packages/build-deb.sh"
