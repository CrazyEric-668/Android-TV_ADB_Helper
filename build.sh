#!/usr/bin/env bash
# Build script for TV ADB Helper (v2.2)
# Requires: JDK 8+ and Android SDK (platform + build-tools)
# Compatible with Android 4.4 (API 19) and above.
# IMPORTANT: uses the bundled helper.jks so the signature stays identical
# across versions -> in-place upgrade / overwrite install works.
set -euo pipefail

: "${ANDROID_HOME:=$(dirname "$(dirname "$0")")/android-sdk}"

if [ -f "$ANDROID_HOME/platforms/android-6.0/android.jar" ]; then
  PLATFORM="$ANDROID_HOME/platforms/android-6.0/android.jar"
else
  PLATFORM=$(ls "$ANDROID_HOME"/platforms/*/android.jar 2>/dev/null | sort -V | tail -1)
fi

BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ 2>/dev/null | sort -V | tail -1)
BT="${BT%/}"
PY=$(command -v python3 || command -v python)

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="$PROJECT_DIR/build"
OUT_DIR="$PROJECT_DIR/output"
SRC="$PROJECT_DIR/src/com/sharp/adbhelper/MainActivity.java"
MANIFEST="$PROJECT_DIR/AndroidManifest.xml"
KEYSTORE="$PROJECT_DIR/helper.jks"
OUT_APK="TV_ADB_Helper_v2.4.apk"

if [ -z "$PLATFORM" ] || [ ! -f "$PLATFORM" ]; then
  echo "ERROR: android.jar not found under $ANDROID_HOME/platforms"; exit 1
fi
if [ -z "$BT" ] || [ ! -f "$BT/lib/dx.jar" ]; then
  echo "ERROR: build-tools with dx.jar not found under $ANDROID_HOME/build-tools"; exit 1
fi
if [ ! -f "$KEYSTORE" ]; then
  echo "ERROR: bundled helper.jks missing! Do NOT regenerate it - overwriting requires the SAME key."
  exit 1
fi

rm -rf "$BUILD_DIR" "$OUT_DIR"
mkdir -p "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$OUT_DIR"

echo "[1/6] Compiling Java..."
javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options \
  -cp "$PLATFORM" -d "$BUILD_DIR/classes" "$SRC"

echo "[2/6] Generating classes.dex..."
(cd "$BUILD_DIR/classes" && \
  FILES=$(find . -name '*.class' | sed 's|^\./||') && \
  java -cp "$BT/lib/dx.jar" com.android.dx.command.Main \
    --dex --output="$BUILD_DIR/dex/classes.dex" $FILES)

echo "[3/6] Linking manifest (minSdk 19)..."
"$BT/aapt2" link -o "$OUT_DIR/unsigned.apk" -I "$PLATFORM" \
  --manifest "$MANIFEST" --min-sdk-version 19

echo "[4/6] Adding classes.dex..."
"$PY" -c "
import zipfile, sys
with zipfile.ZipFile(sys.argv[1], 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(sys.argv[2], 'classes.dex')
" "$OUT_DIR/unsigned.apk" "$BUILD_DIR/dex/classes.dex"

echo "[5/6] Aligning..."
"$BT/zipalign" -f 4 "$OUT_DIR/unsigned.apk" "$OUT_DIR/aligned.apk"

echo "[6/6] Signing with BUNDLED key (v1 enabled for Android 4.4)..."
java -jar "$BT/lib/apksigner.jar" sign \
  --ks "$KEYSTORE" --ks-key-alias helper \
  --ks-pass pass:123456 --key-pass pass:123456 \
  --v1-signing-enabled true \
  --out "$OUT_DIR/$OUT_APK" "$OUT_DIR/aligned.apk"

echo "=== Verification ==="
java -jar "$BT/lib/apksigner.jar" verify --verbose "$OUT_DIR/$OUT_APK" 2>/dev/null | grep -E "Verifies|v1 scheme|v2 scheme"
"$BT/aapt2" dump badging "$OUT_DIR/$OUT_APK" 2>/dev/null | head -2
echo "--- signing cert fingerprint ---"
java -jar "$BT/lib/apksigner.jar" verify --print-certs "$OUT_DIR/$OUT_APK" 2>/dev/null | grep -i "SHA-256"
ls -lh "$OUT_DIR/$OUT_APK"
