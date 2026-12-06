# Recording discard confirmation choice, en72

Confirmation remains on by default. Its Do not ask again checkbox is persisted
only when user confirms Discard. Keep recording, outside dismissal and back do
not persist the unchecked safety preference. Settings can restore confirmation.
If disabled explicitly, record-screen discard button dispatches cancel without
another prompt; no notification destructive action added. Confirmation captures
session start identity, so a stale dialog does not intentionally cancel a later
recording. It also refuses dispatch once final encoding has begun. Existing
service cancellation still protects continuation original, discarding only new
capture. This is not a race-proof cross-process action-token implementation.

200 existing host tests plus compile/lint pass; new source invariants check safe
default, both control surfaces and session guard. Actual Android discard UI,
preferences, lifecycle/accessibility and file effects still need device tests.
No APK, emulator, new DSP or other decision assumed.
