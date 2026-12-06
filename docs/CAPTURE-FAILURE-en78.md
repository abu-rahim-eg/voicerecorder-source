# en78: capture failure must not look successful

Audit found recordWav returned normally on a rejected AudioRecord minimum
buffer configuration without setting recordingFailed. Replaced normal return
with require(min>0), reaching the existing worker exception handler, which
marks failure and logs it. Any zero-frame WAV completion now marks failure
unless the user explicitly discarded it. The existing empty-file cleanup stays.
No fallback settings, DSP, format conversion or UI feature added.

Source assertions verify both paths and existing worker failure handling.
Compile, JVM tests and lint are host-only checks, not Android recording proof.
No APK assembly, new device attempt or change to hearing-gated integrations.

First test run failed the Arabic-filename regression because UTF-8 locale was
omitted from the host test process. Re-run explicitly restores C.UTF-8; the
regression is preserved, not weakened. See final build result.
