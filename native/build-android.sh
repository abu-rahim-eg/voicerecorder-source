#!/bin/sh
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK28.2.13676358}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
work=${1:-/tmp/voicerecorder-speex-native}
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
 cmake -S "$root/native" -B "$work/$abi" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release
 cmake --build "$work/$abi" --parallel 1
 mkdir -p "$root/app/src/main/jniLibs/$abi"
 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$root/app/src/main/jniLibs/$abi/libvrspeex.so" "$work/$abi/libvrspeex.so"
 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$root/app/src/main/jniLibs/$abi/libvrloudness.so" "$work/$abi/libvrloudness.so"
 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$root/app/src/main/jniLibs/$abi/libvrvorbis.so" "$work/$abi/libvrvorbis.so"
 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$root/app/src/main/jniLibs/$abi/libvrwebrtc.so" "$work/$abi/libvrwebrtc.so"
done
