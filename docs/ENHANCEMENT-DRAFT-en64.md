# Partial enhancement draft workflow, en64

WAV library entry opens an ordered denoise then EQ chain, both stages off by
default. Original is read-only. A neutral EQ render creates an explicit same-rate,
same-channel float working copy; EditDraft accepts float stages and invalidates
downstream accepted audio on an earlier change. Supported chain engines are
already approved GTCRN and NSNet2 16/48k. Rate/channel mismatches fail, never
silently resample. Speex remains separate because its input requires PCM16.
NSNet2 16k uses its existing -80 dB native floor in this partial chain. Per-stage
app mix is explicit 0..100, not a native engine parameter. No new engine added.

EQ editor opens neutral temporary settings, accepts into chain only with Use in
draft; cancel changes nothing. Any chain setting change revokes save readiness.
Render creates a fresh complete transaction before replacing the prior accepted
draft. Source-connected preview offers original/result, seek, loop and playback;
original can continue while rendering but selecting result switches media. This
is not continuous live inference, stage-specific A/B or removed-audio playback.
Float sample peak shown; overrange save requires explicit checkbox. Final save is
separate and verified, with original identity checked. Close cancels and removes
work files after worker completion; original and previously saved copy remain.

This is a PARTIAL chain, not completion of requested enhancement: dereverb,
gap shortening, VAD, compressor, saturation, de-esser, LUFS/truepeak/limiter,
peak matching and post-recording launch are absent. No preset destination selected.
Four host transaction tests cover neutral conversion/separate save, ordered EQ
input and earlier invalidation, failed stage preservation and occupied/changed
original save refusal. UI controls/engine inference/cancellation/codec playback
have not been exercised on Android or visually inspected. No APK or emulator.
Initial lint caught repeat constants, corrected before final successful run.
