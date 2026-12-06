# Local Vorbis source path, 2026-11-24

A2 has a VorbisEncoder and bundled libvorbis/libogg with a global native handle. This independent app uses fresh official pinned releases and a new instance-owned bridge, not A2 global state. Vorbis and Opus remain different choices even though both use .ogg.

## Provenance and license

- https://xiph.org/downloads/ lists libvorbis1.3.7 and libogg1.3.6 and their release hashes.
- https://www.xiph.org/vorbis/ identifies the BSD-licensed reference encoder/decoder.
- https://github.com/xiph/vorbis documents the library dependency on libogg and local build approaches.
- https://github.com/xiph/ogg/ documents the container library and build paths.
- https://github.com/xiph/ogg/releases records1.3.6 changes.
- Downloaded source: https://downloads.xiph.org/releases/vorbis/libvorbis-1.3.7.tar.xz SHA256 b33cc4934322bcbf6efcbacf49e3ca01aadbea4114ec9589d1b1e9d20f72954b
- Downloaded source: https://downloads.xiph.org/releases/ogg/libogg-1.3.6.tar.xz SHA256 5c8253428e181840cd20d41f3ca16557a9cc04bad4a3d04cce84808677fa1061

Both archives were hash-checked before extraction. Full original source and COPYING files are retained under native/. COPYING is also copied to packaged license assets. BSD3 conditions require retained notices and disclaimer and prohibit implied endorsement. No paid SDK, cloud processing or royalty account is used by this path. This is not legal advice for other bundled components.

## Build and integration

native/CMakeLists.txt and native/build-android.sh build libvrvorbis.so using NDK28.2.13676358 for arm64-v8a, armeabi-v7a, x86 and x86_64, Android29 minimum, with16KiB page alignment. All four native builds completed. Main app currently filters arm64-v8a. No APK was assembled.

Recording uses a temporary16-bit WAV at44.1/48kHz, mono/stereo. Selected64,96,128,160 or192kbps is an encoder target, not a promise of exact resulting file size. Capture effects use the existing PCM path. Finish encodes locally, flushes EOS, syncs and walks every Ogg page checking checksum, sequence, serial, Vorbis identification and final granule frame count before no-replace publication. Source identity must remain unchanged. Failure retains WAV using the existing encoded-capture recovery path. System-audio capture remains WAV.

## Validation boundaries

Host JNI generated mono/stereo48kHz one-second fixtures. Independent ffprobe identified Vorbis, correct channels/rate and one-second container duration. Independent ffmpeg decoded both without errors. These are host structural/codec smoke checks, not Android capture, Android decoder or audible quality acceptance. No human listening pass is claimed. The app checks structure and duration, not lossless equality, because Vorbis is lossy. Android codec loading, provider behavior, foreground/battery lifecycle, actual input routing and listening review remain device acceptance work.

Additional host grid:20 configurations (44.1/48kHz,1/2channels,64/96/128/160/192kbps) encoded through the JNI bridge and independently decoded by ffmpeg with no reported errors. Reproduce with JAVA_HOME set to JDK17 and native/tests/vorbis-host-smoke.sh. The44.1kHz harness intentionally writes44000 frames, not44100; only the separate48kHz fixtures assert exactly one second. This grid checks accepted settings and decodability, not audible quality.
