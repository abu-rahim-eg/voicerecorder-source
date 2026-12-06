# en82 copy from system audio picker

Recordings Add audio file opens OpenDocument audio/*, then copy confirmation.
Original URI read only; never delete/move source, no transcode. Plain Unicode
filename retained, editable; temp_ reserved. Six existing library extensions
only, no claim all audio formats play/edit. Collision explicitly Replace,
Cancel or same stem with next free (1)/(2). No automatic overwrite. Copies64KiB
chunks into hidden same-folder scratch, syncs, readback SHA verifies. Replacement
requires unchanged pre-inspected identity and atomic move; unsupported atomic
operation fails rather than destructive fallback. New/numbered default move
without REPLACE_EXISTING refuses collisions. Original source never modified.
Exact same-content replacement no-op. Failed/cancelled copy cleans scratch.
List reload after successful import; picker grant not persisted beyond copy.

5 new host regressions cover source retention, collisions/numbering, changed
replacement refusal, explicit replacement, read failure/cancellation cleanup,
reserved/path/unsupported names. First host pass interrupted during lint;
subsequent correction of UI busy flag introduced an extra brace, fixed before
final compile/test/lint pass. No APK/device retry or actual picker/storage/UI
pixels/TalkBack/codec acceptance. Source-only, not visually accepted.
