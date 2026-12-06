# Source audit, en207

No device or audio acceptance claimed. No APK. No existing recordings touched.

## Fixed

RecordingDestination verification loops now refuse repeated zero-length reads instead of spinning indefinitely. Cancellation still runs between read operations, not inside a provider's blocked call. Source file copy is likewise guarded against no-progress loops. This follows the same policy already tested in explicit primary full-content verification.

## Confirmed boundaries

- EqAudioProcessor drains one old fixed snapshot before changing settings. New settings validate before input consumption. Direct Media3 class tests preserve frame counts, flush/EOS and dry stereo timeline. No crossfade or audible smoothness guarantee.
- EqCaptureStream takes a recording-start snapshot and drains through CaptureTailGuard once. Failed sinks are never retried. Neutral adapter now enforces closed state too.
- Primary publication requires verified new empty target, byte/hash/source checks, registry and phase journal. Pending/created remains uncertain. Local reconciliation only advances existing exact verified metadata.
- Primary files support read/open/share verification only. Existing local recovery remains visible. No implicit URI editing copy or provider mutation was added.
- Source support-policy objects are not proof of user consent or current provider capabilities.

## Still open

Provider operations may block; no hard I/O timeout. Full URI editing/rename/delete/continuation parity is unavailable. Primary mode keeps local recovery and is not SAF-only storage. Process death between provider create and URI persistence can leave an unknown target, which must not be retried/deleted automatically. UI pixels/TalkBack, Android routing/capture/decoders/provider behavior, sustained CPU/GC and human listening remain unverified. GPL room distribution and other component redistribution requirements still need review; showing licenses does not clear distribution.
