#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME first}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.3.13750724}"
export ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export ANDROID_NDK="$ANDROID_NDK_HOME"
case "$(uname -s)" in
 Linux) host=linux-x86_64 ;;
 Darwin) host=darwin-x86_64 ;;
 *) echo 'Use Linux, WSL2 or macOS'; exit 1 ;;
esac
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$host/bin"
cd native
cargo test --locked
# Host build of the library for the Java checks.
cargo build --locked
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
build_abi(){
 local target="$1" abi="$2" prefix="$3" var
 var="CARGO_TARGET_$(echo "$target" | tr '[:lower:]-' '[:upper:]_')_LINKER"
 export "$var=$bin/${prefix}26-clang"
 rustup target add "$target"
 cargo build --locked --release --target "$target"
 mkdir -p "../app/src/main/jniLibs/$abi"
 cp "target/$target/release/libvela.so" "../app/src/main/jniLibs/$abi/"
}
build_abi aarch64-linux-android arm64-v8a aarch64-linux-android
build_abi armv7-linux-androideabi armeabi-v7a armv7a-linux-androideabi
cd ..
gradle --no-daemon :app:testReleaseUnitTest :app:assembleRelease
out=app/build/outputs/apk/release
rm -rf dist && mkdir dist
name="${VELA_NAME:-1.6}"
cp "$out/app-universal-release.apk" "dist/VelaTV-$name.apk"
cp "$out/app-arm64-v8a-release.apk" "dist/VelaTV-$name-ARM64.apk"
cp "$out/app-armeabi-v7a-release.apk" "dist/VelaTV-$name-ARM32.apk"
for abi in arm64-v8a armeabi-v7a; do unzip -tq "dist/VelaTV-$name.apk" "lib/$abi/libvela.so"; done
ls -l dist
# Optional lightweight install. All native Drive and Media3 functionality stays.
VELA_LITE=1 gradle --no-daemon :app:assembleRelease
cp "$out/app-universal-release.apk" "dist/VelaTV-$name-Lite.apk"
unzip -tq "dist/VelaTV-$name-Lite.apk" 'lib/arm64-v8a/libvela.so'
if unzip -Z1 "dist/VelaTV-$name-Lite.apk" | grep 'libvlc.*so$'; then exit 1; fi
