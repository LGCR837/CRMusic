#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK_DIR="${ANDROID_HOME:-$HOME/AndroidEnv/android-sdk-linux}"
KEYSTORE="$PWD/release.keystore"
KS_ALIAS=crmusic
KS_PASS=20120218ppp

echo "========================================"
echo "  CRMusic Legacy Release Build"
echo "========================================"
echo "SDK:      $SDK_DIR"
echo "KEYSTORE: $KEYSTORE"
echo

BT_DIR=""
for d in "$SDK_DIR"/build-tools/*; do
    if [ -x "$d/apksigner" ] && [ -x "$d/zipalign" ]; then
        BT_DIR="$d"
        break
    fi
done
if [ -z "$BT_DIR" ]; then
    echo "[ERROR] No build-tools with apksigner found in $SDK_DIR/build-tools/"
    echo "        Download: https://dl.google.com/android/repository/build-tools_r30.0.3-linux.zip"
    echo "        Extract to: $SDK_DIR/build-tools/30.0.3"
    exit 1
fi
echo "BUILDTOOLS: $BT_DIR"
echo

if [ ! -f "$KEYSTORE" ]; then
    echo "[ERROR] release.keystore not found at $KEYSTORE"
    exit 1
fi

TARGET="$(grep '^target=' project.properties | cut -d= -f2)"
JAR="$SDK_DIR/platforms/$TARGET/android.jar"
PGJAR="$SDK_DIR/platforms/$TARGET/android-proguard51.jar"
if [ ! -f "$PGJAR" ] || [ "$JAR" -nt "$PGJAR" ]; then
    echo "[PATCH] Generating ProGuard-compatible copy: $PGJAR"
    python3 tools/patch_android_jar.py "$JAR" "$PGJAR"
fi

set +e
sed -i 's/^key\.store=/#key.store=/' ant.properties 2>/dev/null
ant -Dproject.target.classpath.value="$PGJAR" release
ANT_RC=$?
sed -i 's/^#key\.store=/key.store=/' ant.properties 2>/dev/null
set -e
if [ $ANT_RC -ne 0 ]; then
    echo "[ERROR] Build failed!"
    exit 1
fi

APK_ORIG=bin/MainActivity-release-unsigned.apk
APK_ALIGNED=bin/MainActivity-release-aligned.apk
APK_SIGNED=bin/MainActivity-release.apk

if [ -f bin/proguard/mapping.txt ]; then
    cp -f bin/proguard/mapping.txt mapping.txt
    echo "[MAP]  mapping.txt saved (keep it with each release!)"
fi

echo
echo "[SIGN] zipalign + APK Signature Scheme v1+v2..."
"$BT_DIR/zipalign" -f 4 "$APK_ORIG" "$APK_ALIGNED"

"$BT_DIR/apksigner" sign \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --ks "$KEYSTORE" \
    --ks-pass "pass:$KS_PASS" \
    --ks-key-alias "$KS_ALIAS" \
    --key-pass "pass:$KS_PASS" \
    --out "$APK_SIGNED" \
    "$APK_ALIGNED"

echo "[VERIFY] Checking signature..."
"$BT_DIR/apksigner" verify --min-sdk-version 3 "$APK_SIGNED"

rm -f "$APK_ALIGNED"

echo
echo "[OK] Build successful! APK v1+v2 signed (compatible with API 3 ~ Android 14+)"
echo "APK: $APK_SIGNED"
