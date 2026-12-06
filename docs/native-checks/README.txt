Native check results, NDK 28.2.13676358, clang target API 29, -Os, gc-sections, 16 KB page alignment.
Stripped libvrsonic.so (Sonic C core + JNI), bytes: arm64-v8a 15,640; armeabi-v7a 13,048; x86_64 15,464.
Unstripped: 19,376 / 17,636 / 18,640.
Gradle debug build (arm64-v8a only) produced 77,488 bytes WITH debug info (not the shipped size).
NOT run on Android (no device/emulator here).
