#!/bin/sh
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK28.2.13676358}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/voicerecorder-lame-native}
mkdir -p "$work/source"
tar -xzf "$root/native/lame/lame-4.0.tar.gz" -C "$work/source"
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
for pair in arm64-v8a:aarch64-linux-android armeabi-v7a:armv7a-linux-androideabi x86:i686-linux-android x86_64:x86_64-linux-android; do
 abi=${pair%%:*};target=${pair#*:};build="$work/$abi";mkdir -p "$build";cd "$build"
 CC="$ndk/bin/${target}29-clang" AR="$ndk/bin/llvm-ar" RANLIB="$ndk/bin/llvm-ranlib" NM="$ndk/bin/llvm-nm" STRIP="$ndk/bin/llvm-strip" CFLAGS='-O2 -fPIC' LDFLAGS='-Wl,-z,max-page-size=16384' "$work/source/lame-4.0/configure" --host="$target" --disable-decoder --disable-frontend --disable-static --enable-shared --disable-asm --disable-nasm --disable-cpml
 make -j1
 output="$root/app/src/main/jniLibs/$abi";mkdir -p "$output"
 "$ndk/bin/llvm-strip" --strip-unneeded -o "$output/libmp3lame.so" "$build/libmp3lame/.libs/libmp3lame.so"
 "$ndk/bin/${target}29-clang" -shared -fPIC -O2 -I"$work/source/lame-4.0/include" "$root/native/lame/lame_jni.c" -L"$output" -lmp3lame -Wl,-z,max-page-size=16384 -Wl,-soname,libvrlame.so -o "$output/libvrlame.so"
 "$ndk/bin/llvm-strip" --strip-unneeded "$output/libvrlame.so"
done
