#!/bin/bash
set -eo pipefail
export JAVA_HOME=$HOME/workspace/.toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/workspace/.toolchain/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
APP=$HOME/workspace/milk-bubble/app/src/main
OUT=$HOME/workspace/milk-bubble/build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
$BT/aapt2 compile --dir "$APP/res" -o "$OUT/compiled.zip"
sed 's|<manifest |<manifest package="com.thiruvallur.milkbubble" android:versionCode="1" android:versionName="1.0" |' "$APP/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
$BT/aapt2 link -o "$OUT/unsigned.apk" -I "$AJAR" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34 "$OUT/compiled.zip"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" -d "$OUT/classes" @"$OUT/sources.txt"
$BT/d8 --lib "$AJAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex
$BT/zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
$BT/zipalign -c -p 4 "$OUT/aligned.apk"
if [ ! -f "$HOME/workspace/milk-bubble/debug.keystore" ]; then
  keytool -genkeypair -keystore "$HOME/workspace/milk-bubble/debug.keystore" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
mkdir -p "$HOME/workspace/your_files"
$BT/apksigner sign --ks "$HOME/workspace/milk-bubble/debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$HOME/workspace/your_files/Milk-Bubble-v1.apk" "$OUT/aligned.apk"
$BT/apksigner verify --print-certs "$HOME/workspace/your_files/Milk-Bubble-v1.apk"
$BT/aapt2 dump badging "$HOME/workspace/your_files/Milk-Bubble-v1.apk" | head -5
unzip -l "$HOME/workspace/your_files/Milk-Bubble-v1.apk"
ls -la "$HOME/workspace/your_files/Milk-Bubble-v1.apk"
sha256sum "$HOME/workspace/your_files/Milk-Bubble-v1.apk"
