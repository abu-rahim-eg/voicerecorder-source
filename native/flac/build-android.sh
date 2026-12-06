#!/bin/sh
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vrflac-arm64}
cmake -S "$root/native/flac" -B "$work" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release
cmake --build "$work" --target vrflac --parallel 2
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$root/app/src/main/jniLibs/arm64-v8a/libvrflac.so" "$work/libvrflac.so"
