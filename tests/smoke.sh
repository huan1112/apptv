#!/usr/bin/env bash
# Opens the app on an Android TV emulator before a release. Runs on the GitHub runner (needs KVM).
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME first}"
sdk=$(ls -d "$ANDROID_HOME"/cmdline-tools/latest/bin/sdkmanager "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager 2>/dev/null | head -1)
avd="$(dirname "$sdk")/avdmanager"
list=$("$sdk" --list 2>/dev/null | grep -oE 'system-images;android-[0-9]+;(android-tv|google-tv);x86(_64)?' | sort -u)
echo "TV images on offer:"; echo "$list"
image=''
for api in 31 30 33 34 29; do
  for abi in x86 x86_64; do
    found=$(echo "$list" | grep -E "android-$api;(android-tv|google-tv);$abi\$" | head -1 || true)
    if [ -n "$found" ]; then image=$found; break 2; fi
  done
done
[ -n "$image" ] || { echo 'No x86 Android TV image'; exit 1; }
abi=${image##*;}
case "$abi" in x86) triple=i686-linux-android ;; x86_64) triple=x86_64-linux-android ;; esac
echo "Using $image"

# The same release build as the TV gets (R8 and all), only for the emulator's processor.
ndk="$ANDROID_HOME/ndk/27.3.13750724"
export ANDROID_NDK_HOME="$ndk" ANDROID_NDK_ROOT="$ndk" ANDROID_NDK="$ndk"
var="CARGO_TARGET_$(echo "$triple" | tr '[:lower:]-' '[:upper:]_')_LINKER"
export "$var=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/${triple}26-clang"
rustup target add "$triple"
(cd native && cargo build --locked --release --target "$triple")
mkdir -p "app/src/main/jniLibs/$abi"
cp "native/target/$triple/release/libvela.so" "app/src/main/jniLibs/$abi/"
VELA_SMOKE="$abi" gradle --no-daemon :app:assembleRelease
apk=$(ls app/build/outputs/apk/release/*.apk | head -1)

(yes || true) | "$sdk" emulator platform-tools "$image" > /tmp/sdk-emu.log || { tail -20 /tmp/sdk-emu.log; exit 1; }
# avdmanager and the emulator must agree on where the virtual device lives.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$avd" create avd -n tv -k "$image" -d tv_1080p --force
export PATH="$ANDROID_HOME/platform-tools:$PATH"
# Let adb initialize its normal key pair before the emulator starts.
# Racing first adb startup with the emulator can leave a fresh runner unauthorized.
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd tv -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > /tmp/emulator.log 2>&1 &
emu=$!
trap 'kill $emu 2>/dev/null || true' EXIT
booted=''
for i in $(seq 1 120); do
  booted=$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  [ "$booted" = 1 ] && break
  kill -0 $emu 2>/dev/null || break
  sleep 5
done
[ "$booted" = 1 ] || { echo 'The emulator did not start:'; "$ANDROID_HOME/emulator/emulator" -accel-check || true; tail -60 /tmp/emulator.log; exit 1; }
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 0; done
sleep 20
python3 tests/smoke.py "$apk"
