# Enhancement stage comparison, en65

Adds whole-chain and per-stage aligned input/output/removed listening through
existing ContinuousPreview. EQ input is the accepted denoise result when that
stage exists, not always raw original. Pair inventory changes only after stage
acceptance and downstream pairs disappear when an earlier result is replaced.
Input/output/removed switching inside a selected pair avoids re-inference. Pair
selection restarts the local worker with preserved position/play intent. Meter
mixes are baked into accepted stage output; settings still require a new render.
Removed means aligned stage input minus output, may contain removed speech, and
is not isolated noise. Hardware clamps playback; float masters remain unclipped.

Exposes NSNet2 16k native minimum mask gain -120..0 dB, existing default -80 dB,
inside the partial chain. 48k does not show that unsupported control. Speex still
separate. Preview pauses with background; closed readers are awaited off the UI
thread before deleting their old transaction, or at disposal. No live inference,
full requested chain, Android audible/pixel/focus/TalkBack acceptance or APK.

One new host test covers immediate-stage input pairing, remove-EQ retaining
denoise and replacing denoise invalidating downstream comparison. Actual worker
shutdown, playback glitches/latency and lifecycle still need Android tests.
