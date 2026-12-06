# Approved SpeexDSP in enhancement chain, en70

Partial chain now offers SpeexDSP with actual suppression -100..0 dB, default
-15, AGC off, independent per-channel native state. Reads exact original PCM16
at8/16/32/44.1/48 kHz as first-stage input, never rounds the float workspace back
to16-bit. Existing qualified Speex renderer performs its delay compensation and
returns same-rate/channel/frame-count float output. Aligned app mix combines with
neutral float base before accepted stage. EQ receives that accepted result.
NonPCM16 original is rejected with explanation; no silent conversion or resample.
Both stages still start disabled; approved model engines remain selectable.

Original identity verified around first-stage render. Output alignment mismatch
fails before stage acceptance. Two host tests use a controlled Kotlin renderer,
not native Speex: exact original PCM input/float output/mix and EQ chaining,
and mismatched output rejection retaining prior accepted audio. Previously
qualified native Speex evidence still separate from Android acceptance.

200 JVM tests plus compile/lint pass. No new DSP engine or new listening approval
assumed. Actual Android native loading/processing/A-B/UI/TalkBack/capture remains
unverified; no APK/emulator. Other requested chain stages still absent.
