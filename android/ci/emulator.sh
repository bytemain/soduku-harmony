#!/usr/bin/env bash
set -euo pipefail
mkdir -p build/screens
image='system-images;android-35;default;x86_64'
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sudo chown "$USER" /dev/kvm
sdkmanager --install "$image" "emulator" > build/sdk.log || { tail -20 build/sdk.log; exit 1; }
avdmanager create avd -n sudoku --package "$image" --device pixel_6 --force <<<no
emulator -avd sudoku -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -cores 2 -memory 2048 >build/emulator.log 2>&1 &
emulator_pid=$!
cleanup() {
    timeout 10 adb logcat -b crash -d > build/screens/crashes.txt || true
    timeout 10 adb emu kill || true
    if [[ -s build/screens/crashes.txt ]]; then cat build/screens/crashes.txt; fi
}
trap cleanup EXIT
timeout 160 adb wait-for-device || { tail -50 build/emulator.log; exit 1; }
for attempt in {1..90}; do
    if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
    if ! kill -0 "$emulator_pid" || [[ "$attempt" == 90 ]]; then tail -50 build/emulator.log; exit 1; fi
    sleep 2
done
adb shell input keyevent 82
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r app/build/outputs/apk/debug/app-debug.apk
python3 ci/smoke.py
