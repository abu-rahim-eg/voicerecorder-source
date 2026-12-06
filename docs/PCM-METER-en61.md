# Digital recording meter, en61

PCM capture paths now calculate interleaved sample peak before app EQ: WAV,
MP3/FLAC temporary PCM, and supported system/mixed PCM capture. Mixed input is
measured after the existing system/microphone mix, before app EQ. Not physical
room SPL, RMS, true peak, LUFS, microphone calibration or noise gating. No audio
samples are changed. Supports signed PCM16/24 and IEEE float32. Nonfinite float
input is unavailable, not false silence. Overrange float peak remains in the
numeric value while the display bar is bounded.

Record screen reads the latest chunk at its existing 200 ms update cadence.
Bar range is display-only -90..0 dBFS, not a processing threshold. Readings older
than one second are unavailable. Pause, finish/encoding and idle clear the meter.
Legacy MediaRecorder AAC/AMR/Opus paths show unavailable, not estimated dBFS.
No microphone range, automatic recording or peak-hold control is implied.

Six host regressions cover rails/stereo, 24-bit sign extension, half scale,
float overrange, silence/count boundaries, nonfinite and invalid frames.
The first compile found an internal/public type visibility mismatch, corrected
before the successful compile/test/lint run. Android capture values, meter pixels,
layout/focus/TalkBack and background behavior have not been inspected or accepted.
No APK assembly or emulator retry.
