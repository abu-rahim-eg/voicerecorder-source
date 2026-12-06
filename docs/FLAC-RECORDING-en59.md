# FLAC recording source path, en59

Adds FLAC to recording settings at 44.1/48 kHz, mono/stereo, 16-bit.
Microphone capture uses a temporary PCM WAV, followed by level 5 device FLAC
encoding. Separate export retains its adjustable level 0..8. Before publication,
FlacWavExport independently decodes and compares every PCM byte, length, sample
rate, channel count and bit depth. A mismatch fails instead of saving as lossless.
Only successful publication permits deleting the captured WAV. Failure retains
a recovered WAV for review. System capture still produces WAV, not FLAC or MP3.
The format is stored by enum name, not ordinal, preserving existing preferences.

FLAC and MP3 final encoding now have a separate notification and screen status.
Capture clock freezes on finish; pause/finish/discard controls are hidden or
disabled during encoding. Service destruction requests cancellation, and an
interrupted encoding retains PCM. No claim of process-death recovery is made.

Host Kotlin compilation, JVM tests and lint are not an Android encoding trial.
MediaCodec availability, native FLAC metadata behavior, actual lossless roundtrip,
UI pixels, accessibility and background execution remain unverified. No APK
assembled and no further emulator attempt. No new DSP or timer-basis decision.
