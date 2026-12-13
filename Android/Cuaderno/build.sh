#!/usr/bin/env bash
# Build with the stock Android SDK. No Maven, remote plugins or signing credentials.
set -euo pipefail
cd "$(dirname "$0")"
B="$ANDROID_HOME/build-tools/36.0.0"
J="$ANDROID_HOME/platforms/android-36/android.jar"
if [[ ! -x "$B/aapt2" || ! -f "$J" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-36' 'build-tools;36.0.0'
fi
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT"/{classes,dex,java} build
abi="$1"
source native/prepare.sh
"$B/aapt2" compile --dir res -o "$OUT/res.zip"
"$B/aapt2" link -I "$J" --manifest AndroidManifest.xml --java "$OUT/java" -o "$OUT/base.apk" "$OUT/res.zip"
javac -encoding UTF-8 --release 11 -classpath "$J" -d "$OUT/classes" $(find "$OUT/java" src -name '*.java')
jar cf "$OUT/app.jar" -C "$OUT/classes" .
"$B/d8" --min-api 31 --lib "$J" --output "$OUT/dex" "$OUT/app.jar"
(cd "$OUT/dex" && zip -q "$OUT/base.apk" classes*.dex)
name=Cuaderno-0.1.0-$abi
# Store the Python sources without compression so zipimport needs no extension module at startup.
(cd "$OUT" && zip -q -0 -r base.apk assets && zip -q -r base.apk lib)
"$B/zipalign" -f -P 16 4 "$OUT/base.apk" "$OUT/aligned.apk"
# Disposable CI key. Never publish the private key.
export SIGN_PASS="$(openssl rand -hex 24)"
keytool -genkeypair -keystore "$OUT/debug.p12" -storepass:env SIGN_PASS -alias test \
  -keyalg RSA -keysize 3072 -validity 365 -dname "CN=Cuaderno Test" -noprompt
"$B/apksigner" sign --ks "$OUT/debug.p12" --ks-pass env:SIGN_PASS --out "build/$name.apk" "$OUT/aligned.apk"
unset SIGN_PASS
"$B/apksigner" verify --verbose --print-certs "build/$name.apk"
"$B/zipalign" -c -P 16 4 "build/$name.apk"
"$B/aapt" dump permissions "build/$name.apk" | tee "$OUT/permissions"
test "$(grep -c '^uses-permission:' "$OUT/permissions")" = 0
(cd build && sha256sum "$name.apk" | tee "$name.sha256")
