#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK_DIR="${ANDROID_HOME:-$HOME/AndroidEnv/android-sdk-linux}"

echo "========================================"
echo "  CRMusic Legacy Build Script"
echo "========================================"
echo "SDK:   $SDK_DIR"
echo "ANT:   $(ant -version 2>&1 | head -1)"
echo "JAVA:  $(java -version 2>&1 | head -1)"
echo

if [ ! -f "$SDK_DIR/tools/ant/build.xml" ]; then
    echo "[ERROR] Android SDK ant rules not found at $SDK_DIR/tools/ant/"
    exit 1
fi

TARGET="$(grep '^target=' project.properties | cut -d= -f2)"
if [ ! -d "$SDK_DIR/platforms/$TARGET" ]; then
    echo "[ERROR] Platform $TARGET not found at $SDK_DIR/platforms/"
    echo "        Download: https://dl.google.com/android/repository/platform-29_r05.zip"
    echo "        Extract to: $SDK_DIR/platforms/android-29"
    exit 1
fi

if [ ! -f build.xml ]; then
    echo "[ERROR] build.xml missing"
    exit 1
fi

echo "[BUILD] Compiling debug APK..."
ant debug

BT_DIR=""
for d in "$SDK_DIR"/build-tools/*; do
    if [ -x "$d/apksigner" ]; then BT_DIR="$d"; break; fi
done
DEBUG_KS="$HOME/.android/debug.keystore"
if [ -n "$BT_DIR" ] && [ -f "$DEBUG_KS" ]; then
    echo "[SIGN] Re-sign with v1+v2 (debug keystore)..."
    "$BT_DIR/apksigner" sign \
        --v1-signing-enabled true \
        --v2-signing-enabled true \
        --ks "$DEBUG_KS" \
        --ks-pass pass:android \
        --key-pass pass:android \
        bin/MainActivity-debug.apk
    "$BT_DIR/apksigner" verify bin/MainActivity-debug.apk
fi

echo
echo "[OK] Build successful!"
echo "APK: bin/MainActivity-debug.apk"
