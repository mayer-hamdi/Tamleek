#!/usr/bin/env bash
# Minimal WebView APK build without Gradle: javac -> d8 -> aapt2 -> zipalign -> apksigner
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
TOOLS="$HOME/workspace/android-tools"
export JAVA_HOME="$TOOLS/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$TOOLS/sdk"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="$HOME/workspace/meyer-unified/meyer-unified.apk"
KEYSTORE="$ROOT/debug.keystore"
WORK="$ROOT/work"
rm -rf "$WORK"
mkdir -p "$WORK/classes" "$WORK/dex" "$WORK/compiled"

# refresh assets from prototype
mkdir -p "$ROOT/assets/fonts"
cp "$HOME/workspace/meyer-unified/index.html" "$ROOT/assets/index.html"
cp "$HOME/workspace/meyer-unified/fonts/"*.woff2 "$ROOT/assets/fonts/"
cp "$HOME/workspace/meyer-unified/lessons-data.js" "$HOME/workspace/meyer-unified/studio-pdf.js" "$ROOT/assets/"; rm -f "$ROOT/assets/notebook-sync.js"
# PRIVATE: bundle the user's tier data file inside the APK assets so tiers are
# ready on install. Never commit/push this file or share the APK.
# prebuilt datavip.db already in assets (seeded natively); xlsx NOT bundled
rm -f "$ROOT/assets/datavip.xlsx"
mkdir -p "$ROOT/assets/vendor"
cp "$HOME/workspace/meyer-unified/vendor/pdf.min.js" "$HOME/workspace/meyer-unified/vendor/pdf.worker.min.js" "$ROOT/assets/vendor/"

# compile Java against android.jar
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d "$WORK/classes" \
  $(find "$ROOT/src" -name "*.java") 2>/dev/null || \
javac -encoding UTF-8 --release 8 -cp "$ANDROID_JAR" -d "$WORK/classes" \
  $(find "$ROOT/src" -name "*.java")

# dex
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class')

# compile + link resources + manifest + assets into unsigned APK
"$BT/aapt2" compile --dir "$ROOT/res" -o "$WORK/compiled"
"$BT/aapt2" link -o "$WORK/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -A "$ROOT/assets" \
  "$WORK"/compiled/*.flat \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 23 --version-name 3.2 \
  -0 db

# add classes.dex
(cd "$WORK/dex" && zip -q "$WORK/unsigned.apk" classes.dex)

# align then sign (debug key, generated once, kept in workspace, not committed)
"$BT/zipalign" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Meyer,C=EG"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$WORK/aligned.apk"

echo "=== apksigner verify ==="
"$BT/apksigner" verify --verbose --print-certs "$OUT"
echo "=== aapt dump badging ==="
"$BT/aapt" dump badging "$OUT" || "$BT/aapt2" dump badging "$OUT"
echo "=== contents ==="
unzip -l "$OUT"
ls -lh "$OUT"
