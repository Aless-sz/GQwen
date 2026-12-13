#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
image="system-images;android-35;google_apis;x86_64"
sdkmanager "platform-tools" "emulator" "$image" >/dev/null
echo no | avdmanager create avd -n phone --package "$image" --device pixel_6 --force
emulator -avd phone -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3050 -cores 2 > /tmp/phone.log 2>&1 &
trap 'adb logcat -d -b crash | tail -70 || true; tail -20 /tmp/phone.log; adb emu kill || true' EXIT
timeout 130 adb wait-for-device
timeout 170 bash -c 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done'
adb shell input keyevent 82
adb shell wm size 1080x2388
adb shell wm density 420
adb shell cmd uimode night yes
sleep 4
adb install -r build/smoke.apk
python3 -u tests/probe.py
