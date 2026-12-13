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
"$B/aapt2" compile --dir res -o "$OUT/res.zip"
"$B/aapt2" link --rename-manifest-package com.alesssz.gqwen.local -I "$J" --manifest AndroidManifest.xml --java "$OUT/java" -A assets -o "$OUT/base.apk" "$OUT/res.zip"
javac -encoding UTF-8 --release 11 -classpath "$J" -d "$OUT/classes" $(find "$OUT/java" src -name '*.java')
jar cf "$OUT/app.jar" -C "$OUT/classes" .
"$B/d8" --min-api 31 --lib "$J" --output "$OUT/dex" "$OUT/app.jar"
(cd "$OUT/dex" && zip -q "$OUT/base.apk" classes*.dex)
name=GQwen-0.2.0-arm64
if [[ "${1:-}" == "--ui-test" ]]; then
  name=smoke
else
  test -s native/bin/libgqwen.so
  mkdir -p "$OUT/lib/arm64-v8a"
  cp native/bin/libgqwen.so "$OUT/lib/arm64-v8a/"
  (cd "$OUT" && zip -q -0 base.apk lib/arm64-v8a/libgqwen.so)
fi
"$B/zipalign" -f -P 16 4 "$OUT/base.apk" "$OUT/aligned.apk"
if [[ "$name" != "smoke" ]]; then cp "$OUT/aligned.apk" build/GQwen-unsigned.apk; fi
# Disposable CI key. Never publish the private key.
export SIGN_PASS="$(openssl rand -hex 24)"
keytool -genkeypair -keystore "$OUT/debug.p12" -storepass:env SIGN_PASS -alias test \
  -keyalg RSA -keysize 3072 -validity 365 -dname "CN=GQwen Test" -noprompt
"$B/apksigner" sign --ks "$OUT/debug.p12" --ks-pass env:SIGN_PASS --out "build/$name.apk" "$OUT/aligned.apk"
unset SIGN_PASS
"$B/apksigner" verify --verbose --print-certs "build/$name.apk"
"$B/zipalign" -c -P 16 4 "build/$name.apk"
"$B/aapt" dump permissions "build/$name.apk" | tee "$OUT/permissions"
test "$(grep -c '^uses-permission:' "$OUT/permissions")" = 1
grep -q 'android.permission.INTERNET' "$OUT/permissions"
(cd build && sha256sum "$name.apk" | tee "$name.sha256")
