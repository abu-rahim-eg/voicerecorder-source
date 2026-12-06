#!/bin/sh
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK28.2.13676358}"
root=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
export CARGO_BUILD_JOBS=1
export CARGO_INCREMENTAL=0
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$bin/aarch64-linux-android29-clang"
export CC_aarch64_linux_android="$bin/aarch64-linux-android29-clang"
export AR_aarch64_linux_android="$bin/llvm-ar"
cd "$root/boundary"
cargo build --locked --lib --target aarch64-linux-android
mkdir -p "$root/../../app/src/main/jniLibs/arm64-v8a"
"$bin/llvm-strip" --strip-unneeded -o "$root/../../app/src/main/jniLibs/arm64-v8a/libvrdeepfilter.so" "${CARGO_TARGET_DIR:-target}/aarch64-linux-android/debug/libvrdeepfilter.so"
