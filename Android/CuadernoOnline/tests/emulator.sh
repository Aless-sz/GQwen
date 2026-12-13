#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
image="system-images;android-36;google_apis;x86_64"
timeout 220 sdkmanager "$image" >/tmp/install.log || { tail -c 1024 /tmp/install.log; exit 2; }
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | timeout 50 avdmanager create avd -n phone --package "$image" --device pixel_6 --force -p "$ANDROID_AVD_HOME/phone.avd"
test -f "$ANDROID_AVD_HOME/phone.avd/config.ini"
if ! test -f "$ANDROID_AVD_HOME/phone.ini"; then
  printf "avd.ini.encoding=UTF-8\\npath=%s/phone.avd\\ntarget=android-36\\n" "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/phone.ini"
fi
emulator -list-avds | grep -w phone
emulator -avd phone -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -no-metrics -memory 3050 -cores 2 > /tmp/phone.log 2>&1 &
trap 'timeout 6 adb logcat -d -b crash | tail -70 || true; tail -20 /tmp/phone.log; timeout 6 adb emu kill || true' EXIT
for i in {1..45}; do
  if adb devices | grep -q "emulator-"; then break; fi
  sleep 1
done
timeout 25 adb wait-for-device
timeout 170 bash -c 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done'
adb shell input keyevent 82
adb shell wm size 1080x2388
adb shell wm density 420
adb shell cmd uimode night yes
sleep 4
timeout 45 adb install -r app/build/outputs/apk/debug/app-debug.apk
python3 -u tests/probe.py
