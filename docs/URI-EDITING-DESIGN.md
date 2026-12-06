# URI-backed editing capability design

Design and source policy only. No existing recording is moved, copied, overwritten or deleted by this work. No new provider mutation is enabled.

## Separate capability from permission

A provider flag describes an advertised capability. It does not authorize an operation and does not prove transactional behavior, object identity, availability or correct overwrite semantics. RecordingCapabilities is a conservative application-support matrix, not user consent. Existing local confirmation and identity checks still apply.

Local files retain current tools. Primary and linked URI documents remain read-only in this design. Open/share/verification use current provider validation. In-place edits, continuation, rename and delete are refused until a transactional route exists. The existing explicit linked-file import workflow is separate; selecting or playing a URI must not silently create a local editing copy. No primary editing-copy action is added here.

## Required native URI editing route

1. Add a location abstraction carrying stable app ID, URI, original verified identity, current metadata and operation capabilities. Never manufacture a filesystem path from a URI or document ID.
2. Open streams/file descriptors using granted provider access, off UI. Check format, seek requirements, provider cancellation behavior and exact current content identity before preview. A nonseekable provider needs a disclosed separate workflow, not hidden copying.
3. DSP preview must write only a new app-owned draft. Creating such a draft from an existing recording is a copy-like effect and must be separately requested before execution. This assignment does not execute it.
4. Save-as-new requires explicit destination/name/collision review. Verify written bytes/format and unchanged original before publication. Never silently replace because a provider appends a number or changes a name.
5. Replace-in-place must remain unsupported unless the provider supplies a verified atomic replacement mechanism and recovery works across process death. A writable stream with truncation is not atomic replacement. Never use it on the sole original.
6. Continuation needs a separately reviewed draft and verified merge publication, not direct append to an existing provider stream.
7. Rename and delete need exact URI identity, provider support, explicit reviewed action and postcondition checks. These operations are not implemented by the current registry.

## Recovery and convergence

Keep a durable intent/phase journal containing source identity, target identity and user-selected action before effects. After interruption, inspect both current objects. Never recreate, overwrite or delete from ambiguous pending state. A completed provider write but failed registry update must remain recoverable without duplication. Local metadata reconciliation is not proof of current provider contents.

## Tests before enabling mutations

Provider returns old ID; name normalization; unknown size; same-name collisions; nonseekable descriptors; partial/truncated writes; grants revoked midstream; read blocking; cancellation; same-size original mutation; process death at each phase; local draft cleanup ownership; registry corruption; no automatic copies on browse/play; original bytes unchanged on every failed or canceled path. Android tests and human review remain gated by APK authorization.

## Current boundary

Only source-level support decisions and design are added. Existing primary open/share/full-content verification and local recovery remain as implemented. GPL room distribution review remains open. No legal clearance, device acceptance or full URI edit parity is claimed.

## Source-only executor at en213

UriSaveAsNewExecutor coordinates reviewed plan validation, pre-create source verification, destination inventory, strict new-ID/name/zero-size evidence, bounded streaming, destination hash and final unchanged-source verification. UriNewDocumentOwnership owns data-level collision checks. JournaledUriDocuments binds phase calls to UriTransactionJournal, which stores synced atomic append-only metadata. This is not an Android provider adapter. The executor has no production/UI call site and was exercised only with in-memory fixtures plus temporary metadata journals, never existing recordings.

Failure is uncertain, with no delete/recreate retry. A provider create can succeed before returning or before the URI is durable, and cannot be assumed absent after an exception. The coordinator's evidence checks cannot make a lying/broken provider trustworthy. A future adapter must inspect real metadata, maintain ownership, honor caller authority, run off UI, and meet the existing no-implicit-copy restrictions before runtime use. Source tests do not clear device/provider behavior.
