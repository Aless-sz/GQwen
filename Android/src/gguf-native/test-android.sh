#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
# Public standard runner; no paid device pool and no model weights.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
image='system-images;android-36;google_apis;x86_64'
timeout 300 sdkmanager "$image"
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | timeout 60 avdmanager create avd -n gallery-pilot --package "$image" --device pixel_6 --force
emulator -avd gallery-pilot -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -no-metrics -memory 3050 -cores 2 > /tmp/gallery-pilot-emulator.log 2>&1 &
trap 'timeout 8 adb logcat -d -b crash | tail -70 || true; tail -30 /tmp/gallery-pilot-emulator.log; timeout 8 adb emu kill || true' EXIT
timeout 60 adb wait-for-device
timeout 220 bash -c 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done'
adb shell input keyevent 82
mapfile -t apks < <(find app/build/outputs/apk/debug -maxdepth 1 -name '*.apk')
mapfile -t tests < <(find app/build/outputs/apk/androidTest/debug -maxdepth 1 -name '*.apk')
test "${#apks[@]}" -eq 1
test "${#tests[@]}" -eq 1
timeout 120 adb install -r "${apks[0]}"
timeout 120 adb install -r "${tests[0]}"
timeout 120 adb shell am instrument -w -r -e class com.alesssz.gqwen.GgufPilotInstrumentedTest com.alesssz.gqwen.gallery.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/gallery-pilot-instrumentation.txt
grep -F 'OK (2 tests)' /tmp/gallery-pilot-instrumentation.txt
