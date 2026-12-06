# SAF primary library, staged source plan

Status: PARTIAL. Explicit opt-in primary designation for future new captures now registers verified provider URIs and exposes open/share with visible local recovery. Default selected destination remains an additional verified copy. Full URI-backed editable-library parity and publication crash journal remain open. Do not migrate, copy, hide, rename or delete existing recordings.

## Current ownership

- Recording and continuation produce filesystem File objects.
- RecordingsRepo and Recording represent File only. Playback, shares, rename/delete, enhancements, recovery and post-recording handoff rely on those paths.
- LinkedAudioLibrary and LinkedAudioControl use read-only content URIs. They support explicit import copies for editing but are not a primary recording library.
- RecordingDestination snapshots the selected tree, inventories collisions, creates a new document, verifies name/new identity/empty size, copies and checks full hash/size plus unchanged source. It retains local audio. Provider behavior is not device-verified.

## Required implementation boundary

A real primary mode must be separately selected and visibly explain that only future new captures are affected. Snapshot mode/tree per capture. Continuations of existing recordings retain their existing owner/location. The additional-copy default must not silently become primary.

Introduce a sealed recording-location model for local File versus provider URI, with stable local IDs and explicit capabilities, rather than fabricating paths. Each operation must branch on supported capability. Remote playback/share should use the granted URI. Existing file-only editing/continuation must be unavailable with an explanation, or require a user-requested separate editing copy. Never make an implicit copy from an existing primary URI merely by opening it.

For each new capture, use an app-private staging/recovery area with a durable journal tying stage identity to intended new-document target. Only newly captured staged audio can be published. Verify the remote object fully before marking it primary. Keep a separately labeled local recovery copy until explicit retention/deletion semantics are settled and implemented safely. Do not hide it as if it had disappeared. Never remove the only verified copy. Source implementation alone is not provider reliability proof.

Persist the primary URI registry before reporting success. Validate registry reload, revoked grants, provider offline/missing/renamed objects and unknown MIME/size. A failed registry save must leave local recovery reachable, not orphan the recording. Publication/cancel/process death require idempotency: do not retry create blindly, and do not delete an ambiguously owned provider document. Exact URI IDs and verified hashes belong in the capture journal.

## Acceptance cases

No existing user files touched; two captures with changed destination retain their own snapshots; same-name provider collision; canceled creation/write/verification; process death after create, after copy and before registry commit; primary registry corruption; grant revocation; provider returning old or renamed documents; partial writes/reads; full disk; unsupported provider operations; remote playback/share; edits offered only as explicit separate copies; recovery remains visible. Check foreground notification, battery lifecycle and TalkBack on device after APK authorization.

## Still open

Full URI-backed library refactor and operation capability routes. User-facing semantics for local recovery retention in primary mode. Real provider and Android testing. GPL room-model distribution compliance remains unrelated and open.


Implementation boundary at en191: local recovery stays in its existing list and is never silently hidden/deleted. Registry save failure retains local audio and reports a destination error, but a remote copy may remain unregistered. Until a publication journal is added, this is a known partial primary mode, not complete process-death recovery. No existing recordings are touched.

At en192 a synced atomic phase journal is wired: pending before create, created after provider returns a provably new empty object, verified after full-copy checks, registered after URI registry commit. All stages use one stable UUID. Unfinished phases appear in the primary list, with local path and known URI, without automatic recreate/delete. A process death between provider creation and URI persistence can still leave an unknown URI: pending is explicitly uncertain and must be inspected, not retried blindly. A journal save failure leaves local audio; owned failed writes may be removed by existing publication cleanup, so a created URI is a breadcrumb and not an availability claim. Full editable URI-backed library parity is still open.
