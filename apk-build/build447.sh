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
OUT="$HOME/workspace/meyer-unified/meyer-life-4.47.apk"
KEYSTORE="$ROOT/debug.keystore"
WORK="/tmp/meyer-build-447"
rm -rf "$WORK"
mkdir -p "$WORK/classes" "$WORK/dex" "$WORK/compiled" "$WORK/gen" "$WORK/libs"
for a in api provider aidl shared; do unzip -oq "$ROOT/libs/shizuku-$a.aar" classes.jar -d "$WORK/libs/$a"; done
SHIZUKU_CP="$WORK/libs/api/classes.jar:$WORK/libs/provider/classes.jar:$WORK/libs/aidl/classes.jar:$WORK/libs/shared/classes.jar"
"$BT/aidl" -I"$ROOT/src" -o"$WORK/gen" "$ROOT/src/com/meyer/unified/IVdService.aidl"

# refresh assets from prototype
mkdir -p "$ROOT/assets/fonts"
cp "$HOME/workspace/meyer-unified/index.html" "$ROOT/assets/index.html"
cp "$HOME/workspace/meyer-unified/maier-face.png" "$ROOT/assets/maier-face.png"
cp "$HOME/workspace/meyer-unified/fonts/"*.woff2 "$ROOT/assets/fonts/"
cp "$HOME/workspace/meyer-unified/lessons-data.js" "$HOME/workspace/meyer-unified/studio-pdf.js" "$ROOT/assets/"; rm -f "$ROOT/assets/notebook-sync.js"
cp "$HOME/workspace/meyer-unified/"{sender-gaps.js,knowledge.js,knowledge-data.js,calculators.js,misc-data.js,misc.js,content.js,content-data.js} "$ROOT/assets/"
mkdir -p "$ROOT/assets/books/data" "$ROOT/assets/reports" "$ROOT/assets/listen-audio"
cp "$HOME/workspace/meyer-unified/gaps/books/books.js" "$HOME/workspace/meyer-unified/gaps/books/books-manifest.js" "$ROOT/assets/books/"
cp "$HOME/workspace/meyer-unified/gaps/books/data/"*.js "$ROOT/assets/books/data/"
cp "$HOME/workspace/cloudflare-backup-23dec2026/meyer-app/assets/reports/"*.pdf "$ROOT/assets/reports/" 2>/dev/null || true
# report PDFs bundled deflated as .rpt.js (aapt stores .pdf/.bin/.rpt uncompressed);
# MainActivity.openReport copies them out and opens as real PDFs
for f in "$ROOT/assets/reports/"*.pdf; do [ -f "$f" ] && mv -f "$f" "${f%.pdf}.rpt.js"; done
# listening audio: Opus mono 10k speech (15 ready parts), ~half the 24k mp3 size
for f in "$HOME/workspace/cloudflare-backup-23dec2026/meyer-app-assets/data/listen/"{sales-2,sales-3,sales-4,sales-5,sales-6,sales-7,sales-8,sales-9,sales-10,investment-1,investment-2,investment-3,investment-4,investment-5,investment-6}.mp3; do
  o="$ROOT/assets/listen-audio/$(basename "$f" .mp3).opus"; [ -f "$o" ] || ffmpeg -v error -y -i "$f" -ac 1 -ar 16000 -c:a libopus -b:a 10k -application voip "$o"; done
rm -f "$ROOT/assets/listen-audio/"*.mp3
# PRIVATE: bundle the user's tier data file inside the APK assets so tiers are
# ready on install. Never commit/push this file or share the APK.
# prebuilt datavip.db already in assets (seeded natively); xlsx NOT bundled
rm -f "$ROOT/assets/datavip.xlsx"
# compact the bundled leads DB (tier dictionary, indexes rebuilt on device)
python3 "$ROOT/prepare-db.py" "$ROOT/assets/datavip.db"
mkdir -p "$ROOT/assets/vendor"
cp "$HOME/workspace/meyer-unified/vendor/pdf.min.js" "$HOME/workspace/meyer-unified/vendor/pdf.worker.min.js" "$ROOT/assets/vendor/"

# compile Java against android.jar
javac -encoding UTF-8 --release 8 -cp "$ANDROID_JAR:$SHIZUKU_CP" -d "$WORK/classes" \
  $(find "$ROOT/src" "$WORK/gen" -name "*.java")

# dex
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class') \
  "$WORK/libs/api/classes.jar" "$WORK/libs/provider/classes.jar" \
  "$WORK/libs/aidl/classes.jar" "$WORK/libs/shared/classes.jar"

# compile + link resources + manifest + assets into unsigned APK
"$BT/aapt2" compile --dir "$ROOT/res" -o "$WORK/compiled"
"$BT/aapt2" link -o "$WORK/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -A "$ROOT/assets" \
  "$WORK"/compiled/*.flat \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 73 --version-name 4.47

# add classes.dex
(cd "$WORK/dex" && zip -q "$WORK/unsigned.apk" classes*.dex)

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
