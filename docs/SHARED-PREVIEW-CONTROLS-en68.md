# Shared preview controls, en68

Denoise and partial enhancement now use one playback control component showing
filename, position/total seconds and percent, seek slider, centered play/pause,
five-second back/forward with hold repeat, long-press play/pause restart and loop.
Buttons have explicit preview playback semantics, not recording service actions.
Repeat callbacks read latest position and stop when released. Both screens poll
actual player state, using ContinuousPreview when active or ExoPlayer otherwise.
Existing stage/input/output/removed and mix controls remain separate.

This shares preview controls, not a single application-wide player instance.
Main player remains its existing implementation and export dialogs still do not
have audition transport. The control strip stays in each dialog's scroll content,
not yet pinned to bottom. No promise of focus stability or clickless playback.
Existing198 JVM tests plus compile/lint pass; source invariants inspect both call
sites, repeat/restart and recording-command exclusion. Actual gestures, pixels,
TalkBack, lifecycle and playback remain unverified on Android. No APK/emulator.
