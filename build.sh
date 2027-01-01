#!/bin/bash
# Build manual do Mimi Player (sem Gradle): aapt2 + javac + d8 + zipalign + apksigner
set -e
cd "$(dirname "$0")"

export JAVA_HOME="$HOME/workspace/.tools/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/.tools/android-sdk"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="$HOME/workspace/your_files/mimi-player-android/Mimi-Player.apk"

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "== recursos =="
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/app-unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  build/res.zip \
  --java build/gen \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 30 \
  --version-name 3.0

echo "== java =="
find src build/gen -name '*.java' > build/sources.txt
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -nowarn \
  -classpath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

echo "== dex =="
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex \
  $(find build/classes -name '*.class')

cd build/dex && zip -q ../app-unsigned.apk classes.dex && cd ../..

echo "== alinhar e assinar =="
"$BT/zipalign" -f 4 build/app-unsigned.apk build/app-aligned.apk

if [ ! -f mimi.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore mimi.keystore \
    -alias mimi -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Mimi Player, O=Antonio, C=BR"
fi

mkdir -p "$(dirname "$OUT")"
"$BT/apksigner" sign --ks mimi.keystore --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" build/app-aligned.apk

echo "== verificar =="
"$BT/apksigner" verify --verbose "$OUT" | head -5
"$BT/aapt2" dump badging "$OUT" | head -8
ls -lh "$OUT"
