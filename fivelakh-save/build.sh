#!/bin/bash
set -eo pipefail
export JAVA_HOME=$HOME/workspace/.toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/workspace/.toolchain/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
PROJ=$HOME/workspace/fivelakh-save-apk
APP=$PROJ/app/src/main
OUT=$PROJ/build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
$BT/aapt2 compile --dir "$APP/res" -o "$OUT/compiled.zip"
sed 's|<manifest |<manifest package="com.jack.fivelakh" android:versionCode="12" android:versionName="2.1" |' "$APP/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
$BT/aapt2 link -o "$OUT/unsigned.apk" -I "$AJAR" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen" -A "$APP/assets" --min-sdk-version 24 --target-sdk-version 34 "$OUT/compiled.zip"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" -d "$OUT/classes" @"$OUT/sources.txt"
$BT/d8 --lib "$AJAR" --min-api 24 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex
$BT/zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
$BT/zipalign -c -p 4 "$OUT/aligned.apk" && echo "zipalign OK"
# Signing password: from environment, or a local private file (never in GitHub).
# NOTE: original v1.9 keystore is not available, so this is a NEW signature:
# the APK cannot update over v1.9; uninstall old first (export backup if wanted).
if [ -z "$FIVELAKH_KEYSTORE_PASS" ] && [ -f "$PROJ/.keystore-pass" ]; then
  FIVELAKH_KEYSTORE_PASS=$(cat "$PROJ/.keystore-pass")
fi
if [ ! -f "$PROJ/fivelakh.keystore" ]; then
  if [ -z "$FIVELAKH_KEYSTORE_PASS" ]; then
    FIVELAKH_KEYSTORE_PASS=$(head -c 24 /dev/urandom | base64 | tr -d '/+=' | head -c 24)
    printf '%s' "$FIVELAKH_KEYSTORE_PASS" > "$PROJ/.keystore-pass"
    chmod 600 "$PROJ/.keystore-pass"
  fi
  keytool -genkeypair -keystore "$PROJ/fivelakh.keystore" -storepass "$FIVELAKH_KEYSTORE_PASS" -keypass "$FIVELAKH_KEYSTORE_PASS" -alias fivelakh -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=FiveLakhSave,O=Thiruvallur Road Marking Works,C=IN" >/dev/null 2>&1
  chmod 600 "$PROJ/fivelakh.keystore"
fi
if [ -z "$FIVELAKH_KEYSTORE_PASS" ]; then echo "Set FIVELAKH_KEYSTORE_PASS env var to sign"; exit 1; fi
mkdir -p "$HOME/workspace/your_files"
$BT/apksigner sign --ks "$PROJ/fivelakh.keystore" --ks-pass "pass:$FIVELAKH_KEYSTORE_PASS" --key-pass "pass:$FIVELAKH_KEYSTORE_PASS" --out "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk" "$OUT/aligned.apk"
$BT/apksigner verify --print-certs "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk"
$BT/aapt2 dump badging "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk" | head -8
$BT/aapt2 dump permissions "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk"
unzip -l "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk"
ls -la "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk"
sha256sum "$HOME/workspace/your_files/Savings-5-Lakh-v2.1.apk"
