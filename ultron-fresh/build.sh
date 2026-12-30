#!/bin/bash
set -eo pipefail
export JAVA_HOME=$HOME/workspace/.toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/workspace/.toolchain/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
APP=$HOME/workspace/ultron-fresh/app/src/main
OUT=$HOME/workspace/ultron-fresh/build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
$BT/aapt2 compile --dir "$APP/res" -o "$OUT/compiled.zip"
sed 's|<manifest |<manifest package="com.thiruvallur.ultron" android:versionCode="10" android:versionName="2.0" |' "$APP/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
$BT/aapt2 link -o "$OUT/unsigned.apk" -I "$AJAR" --manifest "$OUT/AndroidManifest.xml" \
  --java "$OUT/gen" -A "$APP/assets" --min-sdk-version 26 --target-sdk-version 34 "$OUT/compiled.zip"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR:$HOME/workspace/ultron-fresh/app/libs/sherpa-onnx.jar:$HOME/workspace/ultron-fresh/app/libs/kotlin-stdlib.jar" -d "$OUT/classes" @"$OUT/sources.txt"
$BT/d8 --lib "$AJAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class') "$HOME/workspace/ultron-fresh/app/libs/sherpa-onnx.jar" "$HOME/workspace/ultron-fresh/app/libs/kotlin-stdlib.jar"
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex
cd "$HOME/workspace/ultron-fresh" && python3 -c "import zipfile;z=zipfile.ZipFile('$OUT/unsigned.apk','a');[z.write('app/libs/arm64-v8a/'+n,'lib/arm64-v8a/'+n) for n in ['libonnxruntime.so','libsherpa-onnx-jni.so']]"
$BT/zipalign -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
if [ ! -f "$HOME/workspace/ultron-fresh/debug.keystore" ]; then
  keytool -genkeypair -keystore "$HOME/workspace/ultron-fresh/debug.keystore" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
mkdir -p "$HOME/workspace/your_files"
$BT/apksigner sign --ks "$HOME/workspace/ultron-fresh/debug.keystore" --ks-pass pass:android --key-pass pass:android \
  --out "$HOME/workspace/your_files/Ultron-Fresh-v10.apk" "$OUT/aligned.apk"
$BT/apksigner verify --print-certs "$HOME/workspace/your_files/Ultron-Fresh-v10.apk"
$BT/aapt2 dump badging "$HOME/workspace/your_files/Ultron-Fresh-v10.apk" > "$OUT/badging.txt"; head -5 "$OUT/badging.txt"
ls -la "$HOME/workspace/your_files/Ultron-Fresh-v10.apk"
sha256sum "$HOME/workspace/your_files/Ultron-Fresh-v10.apk"
