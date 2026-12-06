# Accepted draft recovery design

This is internal source infrastructure. No recovery screen, model pipeline or processor-settings restoration is implemented yet.

## Commit boundary

1. New processing output remains an unaccepted pending file.
2. Acceptance validates WAV framing and nonempty audio, moves the output to a unique stage path and syncs its file descriptor.
3. A bounded-memory SHA256 identity is calculated. The journal records original canonical path/length/hash, stage indices and stage path/length/hash, revision and schema version.
4. The replacement inventory is written to a new same-directory temporary file, synced and atomically renamed over the prior inventory.
5. Only after that commit does live state adopt the replacement and remove obsolete stages logically. File cleanup is best-effort after logical invalidation.

A process death before the journal rename leaves the prior accepted inventory authoritative. Unreferenced stage/pending files are not promoted. A process death after the rename leaves the new inventory authoritative even if obsolete-file cleanup has not run.

Invalidation also commits the reduced inventory before mutating live stage state. An invalidated result cannot reappear merely because deleting its old file failed.

## Recovery inspection

Discovery scans immediate non-symlink draft directories only. Inspection is read-only, bounds journal size, requires schema/revision/stage validity, checks original identity and validates every referenced stage's WAV/data/hash and canonical workspace boundary. Failure returns an issue and no usable snapshot. It never deletes evidence or quietly reverts to a different audio result.

A valid snapshot identifies the last committed audio, not unfinished settings or jobs. A future recovery interface should offer separate-file export or explicit discard. It must explain that parameter-level reediting cannot be restored until processor settings and versions are journaled. No automatic cleanup age or timeout has been invented.

## Save boundary

Separate save checks current source identity, streams to a sibling temporary file, syncs it, validates WAV plus full copied identity, then moves without replacement. Saves inside the disposable workspace and over the original/existing output are rejected.

## Qualification still needed

- True process termination/restart on Android and device filesystem errors, not only independent host journal reads.
- Power-loss durability: file fsync plus atomic rename does not by itself prove parent-directory metadata persistence on every Android filesystem.
- Large-library recovery cost: full hashes read audio sequentially using bounded memory but still need I/O budget and background I/O budget and UI design.
- Recovery ownership when multiple live editors exist; no concurrent-reader/writer recovery UI is currently exposed.
- Persisted processor parameters, stage ordering schema, model/version identities, cancellation and output lifecycle before resuming a processing chain.
- SAF/content-URI storage design and user-visible recovery actions.

Acceptance also checks that the processing input still matches its expected committed identity. A changed source cannot be committed as if the job used the unchanged input. This detects final identity mismatch, not adversarial modify-and-restore races during a read.

An internal export operation now re-inspects the journal and exports the latest committed audio under a new filename using the same checked-copy implementation as live save. It supports cancellation and does not promote processor settings, pending files or invalid snapshots. No recovery UI is connected yet.

Live accept/save operations now expose cooperative hash/copy cancellation. Initial journal failure removes its newly created workspace. Original integrity is calculated before workspace creation; pending symbolic links are rejected before promotion. These are internal APIs, not connected editor controls.

Workspace deletion uses a no-follow file-tree visitor, including construction rollback. External linked directories are not traversed. Concurrent adversarial path replacement is outside this guarantee.
