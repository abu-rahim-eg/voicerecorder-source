# Settings declared sample-rate choices, en76

Settings rate picker now filters format rates using current source availability,
input declarations, PCM minimum buffer acceptance and selected encoder format
support. No capture trial or microphone opening. Refreshes asynchronously when
format/rate/depth/bitrate/source/stereo or input-device callback changes. Current
unsupported value is retained with explanation, never silently substituted by
this filter. Empty candidate set explicitly reports unresolved format support.
Missing input declaration arrays mean unspecified as existing API helper defines,
not positive proof. Platform routing can differ from declared input candidates.

Scope is Settings sample-rate picker only. Bitdepth/bitrate lists and Record-tab
quality picker remain existing lists. Format switch still uses existing normalize
behavior; not changed by this checkpoint. No final capture-start rejection or
short recording/decode/playback trial added. This is partial capability-aware
choice presentation, not verified support. No CPU/RAM benchmark or DSP change.

200 existing host tests, compile/lint pass. Underlying declaration tests preexist;
no actual Android callback/rate discovery/UI/TalkBack/capture acceptance. No APK,
emulator or held audition integration. Timer/preset unresolved.
