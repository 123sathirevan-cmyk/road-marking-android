#!/bin/bash
set -eo pipefail
export JAVA_HOME=$HOME/workspace/.toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/workspace/.toolchain/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
PROJ=$HOME/workspace/loan-reminder-apk
APP=$PROJ/app/src/main
OUT=$PROJ/build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
$BT/aapt2 compile --dir "$APP/res" -o "$OUT/compiled.zip"
sed 's|<manifest |<manifest package="com.thiruvallur.loanreminder" android:versionCode="1" android:versionName="1.0" |' "$APP/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
$BT/aapt2 link -o "$OUT/unsigned.apk" -I "$AJAR" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34 "$OUT/compiled.zip"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" -d "$OUT/classes" @"$OUT/sources.txt"
$BT/d8 --lib "$AJAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex
$BT/zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
$BT/zipalign -c -p 4 "$OUT/aligned.apk" && echo "zipalign OK"
if [ ! -f "$PROJ/loan-reminder.keystore" ]; then
  keytool -genkeypair -keystore "$PROJ/loan-reminder.keystore" -storepass "$LOAN_KEYSTORE_PASS" -keypass "$LOAN_KEYSTORE_PASS" -alias loanreminder -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Loan Reminder,O=Thiruvallur Road Marking Works,C=IN" >/dev/null 2>&1
  chmod 600 "$PROJ/loan-reminder.keystore"
fi
mkdir -p "$HOME/workspace/your_files"
$BT/apksigner sign --ks "$PROJ/loan-reminder.keystore" --ks-pass env:LOAN_KEYSTORE_PASS --key-pass env:LOAN_KEYSTORE_PASS --out "$HOME/workspace/your_files/Loan-Reminder-v1.apk" "$OUT/aligned.apk"
$BT/apksigner verify --print-certs "$HOME/workspace/your_files/Loan-Reminder-v1.apk"
$BT/aapt2 dump badging "$HOME/workspace/your_files/Loan-Reminder-v1.apk" | head -8
$BT/aapt2 dump permissions "$HOME/workspace/your_files/Loan-Reminder-v1.apk"
unzip -l "$HOME/workspace/your_files/Loan-Reminder-v1.apk"
ls -la "$HOME/workspace/your_files/Loan-Reminder-v1.apk"
sha256sum "$HOME/workspace/your_files/Loan-Reminder-v1.apk"
