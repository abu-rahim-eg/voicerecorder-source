# VoiceRecorder expansion audit, 23 November 2026

## Scope and evidence

Target: the independent VoiceRecorder app, package `com.fathi.voicerecorder`, based on verified fix3 source. Language: Kotlin; UI: Jetpack Compose; build scripts: Gradle Kotlin DSL; platform resources: XML. This is not the separate Fathi Record application.

Compared against the supplied final Fathi Record creation instructions dated 23 November 2026. Those instructions are desired behavior, not evidence that another app implements it. No other project's source, models, signing identity or deleted assets were imported.

Statuses in the table are the en1 baseline, with later source changes recorded by checkpoint below it. They are not physical-device qualification. Prior fix3 compiled, assembled and passed 10 WAV regression tests and lint. Current expansion source has passed Kotlin compilation, 127 JVM tests and lint, but has not been assembled, installed or visually inspected. The earlier emulator failed during Android first boot before app launch, so UI, accessibility, hardware capture and background behavior remain unverified.

Latest user instruction overrides the reference's Arabic language option: app-authored text must be English only. Existing user recordings, user filenames, old log content and the legacy recordings directory are not deleted or translated.

## Baseline versus desired behavior

| Reference section | In current source | Partial / different | Missing work |
|---|---|---|---|
| 00 Local architecture | Recording and EQ use local Android/Kotlin processing | No model execution infrastructure | Engine/license/version/integrity inventory; staged architecture for editing |
| 01 UI | Three bottom tabs, black theme, recording timer reset, semantic labels on controls | Format uses dropdown; recording timer is plain text; initial record button stops rather than pauses; English conversion now in source | Swipe tabs; names-only searchable library; navy theme; meter; press-and-hold increment controls; final redesign after functions |
| 02 Recording | Foreground service; WAV/AAC/AMR/Opus; mic/camcorder/system/mixed source requests; WAV continuation before/after; storage permission checks | Stereo is not proven physical dual-mic; system capture uses Android consent but no per-app selector; continuation requires settings match and only WAV; foreground notification has no actions | Pause/resume; cancel-with-confirmation; timer; raw source; recording shortcut; headset change handling/capability refresh; per-app audio capture; notification actions/time; format-specific continuation independent of global settings |
| 03 Mic range | None | No digital input-level meter or gate | Entire range feature, measurement, state-preserving controls and fade behavior; numerical defaults need grounding and audition |
| 04 Auto-record | None | Recording service has start/stop only | Threshold-triggered pause/resume, separate wait and retained-silence controls, post-recording editor flow |
| 05 Gap removal | None | WAV streaming utilities are not silence processing | Detection, shortening, independent threshold, fades, report and audition controls |
| 06 Formats/capability | WAV 16/24/float32, AAC/M4A, AMR and Opus/OGG | Fixed format option lists; min-buffer checks are not actual successful capture; system capture forces 16-bit WAV | MP3 encoder and FLAC implementation; codec/license review; device-supported option discovery and recording trials; peak matching and level processing. Existing formats preserved unless user explicitly removes them |
| 07 Player | ExoPlayer playback, position slider, play/pause, 5-60-second seek interval, per-file live EQ | Only file player, no shared editing transport; seek long press selects interval instead of repeating; no loop or long-press restart | Shared player across editors, A/B and stage-aware comparison, loop, repeat seeking, live recomputation/version control |
| 08 Denoise/repair | None | EQ notch is an EQ band type, not a complete denoise or repair engine | Spectral profile, SpeexDSP, WebRTC NS, GTCRN, NSNet2 16/48k, DFN3, FullSubNet, spectral regions, repair tools, audition samples, model integrity/download/licensing and real engine controls |
| 09 EQ/presets | 30 bands plus add/remove; frequency, Q, gain, type, solo/enable; shelves/pass/notch and 12-96 dB/oct pass stages; output gain/bypass; settings stored | Gain is +/-24 rather than +/-30; saved EQ reloads instead of fresh neutral open; disable bypasses filter rather than isolating/muting a spectral band; storage is shared preferences not named preset files | Named preset selector/file format/overwrite policy; manual and repeating +/- controls; reset all including added bands; source-file analysis; temporary edit/accept/cancel semantics |
| 10 Enhancement chain | None | Recording EQ and per-file playback EQ do not constitute a rendered editing chain | Draft-based editor, ordered chunked stages, dependencies/invalidation, persistent original, safe final save; compressor, saturation, de-esser, normalization/true-peak limiter and comparison measurements; all audition requirements |
| 11 AI | None | No inference library/model bundled | Silero VAD, dereverb-room, source separation/stem editing and model manager. Engine choice/control ranges/license/version/memory behavior need source verification; new DSP must be auditioned before integration |
| 12 Library/log/work | List/play/seek/share/rename/delete/info; diagnostics view/copy/share/clear/export; source checkpoints; matching signing key retained | Fixed recordings directory, detailed list rows, no search; source-only checks do not prove each control; all-files-access permission is broad | Folder choice without moving files; search/names-only list; richer safe editing workflow; resource/failure tests and device/accessibility verification |
| 13 Acceptance | 10 JVM WAV parser/merge tests from fix3; byte-identical source and APK backups | Tests cover WAV operations only; no end-to-end Android audio/UI evidence | Acceptance matrix for each recording combination, background/notification/headset/permissions/storage failure, edit cancel/save/recompute correctness, model validation, English labels/focus and listening |

## Change in this checkpoint

- Converted app-authored labels, dialogs, notifications, control descriptions, log messages, format units and exported log filename to English.
- Kept package/application ID, signing configuration, format support and DSP behavior unchanged.
- Replaced Arabic continuation action values with paired English values at both caller and service. These are transient in-process commands, not recorded user filenames or stored preferences.
- New installs use `Recordings` as the output directory. If the existing legacy recordings directory exists, the app continues using it in place. The FileProvider still permits sharing from that exact legacy directory as well as the English directory. No migration/copy/delete is performed.
- Uses English date locale in the library. Existing user-provided filenames and past log entries can still contain Arabic and must remain intact.
- No new audio processing added and no model downloaded.

## Implementation order

1. English conversion and baseline audit, current checkpoint.
2. Source-level regression checks for legacy folder selection, paired continuation commands, authored-string coverage and unchanged signing identity; compile/lint only if permitted, no APK assembly without a separate request.
3. Library/search and shared transport improvements, preserving current functions and user data; recording lifecycle and capability handling next.
4. DSP engine research and samples per independent feature, with verified version/license and real supported controls. Do not add placeholder engines that pretend to work.
5. Draft-based chunked editor and ordered processing stages, with stale-result prevention, cancellation and safe save tests.
6. Device UI/accessibility/audio qualification and explicit build request before a new installer.

## Open load-bearing decisions

The supplied reference itself leaves defaults/ranges undefined for mic range, automatic recording, silence policy, engine controls and dynamics processors. Do not invent these values silently. First recover source user decisions where available, then request only unresolved choices. Source separation model/stem options, MP3 encoder and inference runtimes require verification. New processing cannot be called accepted before listening samples and user approval.

Existing eight fix3 lint warnings do not disappear because strings were translated. Broad all-files access and legacy storage remain architectural limitations. Debug signer is the existing key for this independent build, not another project's release key.


## Checkpoint en2 follow-up

- en1 source compilation, 10 WAV JVM tests and lint succeeded together (55 seconds); no APK assembled. This does not establish visible layout or runtime accessibility.
- Added case-insensitive library search and names-only recording rows. Full file metadata remains available in the information dialog. Search filters do not rename/move/copy files.
- Added explicit delete-failure feedback instead of silently treating deletion failure as success.
- Added playback loop, a separate restart action and playback-error diagnostic feedback. Existing 5-60 second seek-interval selection remains available. Hold-to-repeat seeking and hold-to-restart are still outstanding.
- en2 awaits its own compile/lint/tests and runtime/visual inspection. These controls do not imply the shared multi-editor player is implemented.

- en2 compileDebugKotlin + testDebugUnitTest + lintDebug succeeded (50 seconds), ten tests pass, no lint errors. No APK assembly/delivery or runtime/visual proof.


## Checkpoint en3 recording lifecycle

- Added a synchronized IDLE/RECORDING/PAUSED/FINISHING session state machine using Android monotonic elapsed time. It prevents overlapping starts and excludes paused time from the counter.
- Record control now pauses/resumes; separate finish/save and confirmed discard controls remain distinct. Discard of a continuation skips merging and removes only the newly captured temporary recording, not the existing recording.
- PCM recording keeps reading while paused but does not write those frames. Compressed recording calls the platform MediaRecorder pause/resume methods. These platform paths need real Android capture tests, including quick repeated actions and storage failures.
- Notification now offers pause/resume and finish/save actions, opens the app, and uses a chronometer while recording. No unconfirmed one-tap destructive notification discard action was added.
- Added four pure JVM session tests: pause duration, invalid/overlapping transitions, cancellation retention/reset and nonnegative time. Along with ten existing WAV tests, 14 tests pass. Kotlin compilation and lint pass together (50 seconds), no lint errors; eight prior warnings remain. No APK assembled.
- This does not complete auto-recording, timer, wake/power management, headset behavior or actual background/notification qualification. Actual UI pixels and accessibility remain unverified.

## Checkpoint en4
- Prevented a PCM read spanning pause/resume from being written if it began while paused; avoids leaking a pre-resume buffered chunk into saved audio.
- Added preliminary codec/VAD/dereverb research with fetched official references, licensing contradictions and exact unresolved qualification steps. No codec/model/runtime integrated.
- Kotlin compilation, 14 tests and lint pass (50 seconds), no APK assembly. Visual/runtime qualification remains open.

## Checkpoint en5
- Added immutable per-session capture settings. WAV continuation now derives rate/channels/depth from the validated target file without rewriting global format preferences. System-audio continuation rejects incompatible non-16-bit targets explicitly; 24-bit capture checks Android version. Other target formats still unsupported.
- Added three tests for target-derived format and preservation of selected/global configuration, including unsupported system-audio bit depths.
- Added an internal codec capability inventory/query helper using actual MediaCodecList data. It is not a new format button or a guarantee of successful encoding. No FLAC/MP3 encoder has been integrated.
- Player seek now repeats while held; a separate interval control preserves 5-60-second selection. Holding play/pause restarts playback. These gestures and spacing need Android pixel/accessibility tests.
- Captured PCM read is no longer saved if recording was stopped while the read was in flight. Pause-boundary behavior still requires actual audio testing.
- Kotlin compile, 17 JVM tests and lint pass together, 50 seconds, zero lint errors. No APK assembled; no new platform/UI qualification.

## Checkpoint en6 draft-storage foundation
- Added an internal file-backed EditDraft transaction component, not a visible enhancement window or DSP engine. Original is read-only; intermediate valid WAV stages live in a separate workspace; changed earlier stages invalidate downstream results; revision tokens reject stale parallel results.
- Saves use streamed copying, WAV validation, fsync and a distinct output filename without overwriting an existing recording/output. Closing a draft cleans its own workspace only.
- New tests cover cancel/original-byte preservation, earlier-stage invalidation and stale rejection, separate save/no-overwrite, malformed stage rejection and competing results. Five draft tests plus prior 17 tests now pass, 22 total. Kotlin compile and lint pass (51 seconds). No APK assembled.
- Still needs crash/restart recovery design, filesystem fault injection, Android storage/runtime tests and connection to actual processing stages/UI. No claim of a working enhancement pipeline or live preview.


## Checkpoint en7 pause boundary regression
- Replaced the PCM paused boolean snapshot with a recording-session boundary token. Every start, pause, resume and finish changes the token, so a read spanning a full pause/resume pair is rejected even when state is RECORDING again by the time the read finishes.
- Added a regression test for the fast pause/resume case and finish rejection. 23 JVM tests, Kotlin compilation and lint pass (53 seconds). This is source-state coverage, not actual capture latency/audio acceptance. No APK assembled or runtime/UI test attempted.
- Extended engine research with fetched SpeexDSP header, DeepFilterNet owner runtime/Android wrapper and GTCRN owner streaming docs. Separated declared controls from wrapper support and desktop benchmark from Android qualification. No DSP integration or model download.


## Checkpoint en8 draft cleanup fault tests
- Changed draft invalidation to remove all downstream stages from logical state before attempting cleanup. A failed stale-file deletion can no longer leave a mixture of old/new accepted stages or discard the replacement. Leftovers remain isolated in the temporary workspace for close to remove.
- Added deletion-failure injection coverage: accepted stage order/input selection and original bytes remain correct when every per-stage cleanup returns failure. Close removes the full workspace. Close can now be retried if recursive cleanup fails.
- Rejects saving a final file inside the disposable editing workspace, where close would otherwise remove it. Added a regression test.
- Kotlin compilation, 25 JVM tests and lint pass (53 seconds). No APK, UI or audio qualification. Crash/restart recovery and real platform filesystem failures remain open. EditDraft is still internal infrastructure, not an exposed editor.


## Checkpoint en9 raw-source and route-declaration refresh
- Added an explicit unprocessed microphone request, gated by AudioManager's positive support declaration. Unsupported/missing declaration is rejected with explanation, not silently replaced with processed input. Source is rechecked when recording starts, including WAV continuation. App EQ remains a separate option; hardware purity is not promised.
- Foreground service type now derives from the immutable capture configuration instead of re-reading mutable global source settings.
- Settings observes audio-device add/remove callbacks while open, updates the reported input-device count and reevaluates the selected source declaration. It neither silently switches an active capture nor claims the device count is a count of physical microphones. Automatic capability-filtered rate/format lists and real trials are still outstanding.
- Fixed the source-availability check so system-only recording does not incorrectly require a declared hardware microphone.
- Added raw-property and continuation-preservation regression coverage. 26 JVM tests, Kotlin compilation and lint pass (52 seconds). No APK assembled. Raw routing/audio, device changes and actual UI pixels/accessibility still require Android acceptance.


## Checkpoint en10 bounded WAV output validation
- Validates output rate, channels, supported bit depth and whole-frame data length before writing any header bytes. Invalid output parameters now leave the existing file unchanged.
- Rejects an oversized combined RIFF before creating/copying the merge workspace, rather than discovering the size failure after copying gigabytes. Added a sparse-file regression: original length/header stay intact and no workspace is created.
- 28 JVM tests, Kotlin compilation and lint pass (51 seconds), no APK assembly. Tests are host filesystem/source coverage, not phone storage qualification.


## Checkpoint en11 accepted draft journal
- Added versioned accepted-audio inventories with original/stage SHA256 identities, file sync and same-directory atomic journal replacement. Accept/invalidate commits inventory before live stage mutation or obsolete-file cleanup. Unaccepted work is never promoted during recovery inspection.
- Added read-only draft discovery/inspection with bounded journal size, strict schema/stage/path checks, original integrity and validated nonempty WAV stage hashes. Missing/corrupt/changed data returns an issue without automatic deletion or silent fallback. No recovery UI or processor-settings resume exists yet.
- Separate saves now verify source identity and full copied identity before publishing, preventing a changed draft from being saved as the accepted result.
- Seven journal tests cover committed-versus-pending state, corrupt stage, changed original, durable invalidation despite deletion failure, malformed inventory/orphans, workspace boundary and changed-stage save rejection. 35 JVM tests, Kotlin compilation and lint pass (54 seconds).
- docs/DRAFT-RECOVERY.md records process-interruption boundaries and unresolved Android power-loss/directory-sync, background I/O/cancellation, ownership, processor metadata and UI work. Host reconstruction tests are not real phone crash qualification. No APK assembled.


## Checkpoint en12 current capture declaration inspection
- Settings can inspect the selected configuration off the UI thread without starting capture, requesting permissions or creating audio. It shows matching current input-route declarations, encoder declarations, PCM minimum buffer result, issues and an explicit not-trial-verified warning. Device declarations are never promoted to successful recording acceptance.
- Matching keeps rate/channels/encoding from the same input route rather than combining incompatible facts across devices. Empty Android declaration arrays mean arbitrary values, not unsupported. Checks AMR-NB using its actual 8kHz mono behavior. Does not hide existing formats based solely on these declarations or equate MediaCodec and MediaRecorder paths.
- Added three pure declaration tests and changed-input draft acceptance rejection. 39 JVM tests, Kotlin compilation and lint pass (57 seconds). No APK assembled. Actual settings pixels/accessibility, device declarations, capture/save/decode/playback trial and UI cancellation are not runtime-qualified.
- Grounding: https://developer.android.com/reference/android/media/AudioDeviceInfo , https://developer.android.com/reference/android/media/MediaCodecInfo.AudioCapabilities and https://developer.android.com/reference/android/media/AudioRecord .


## Checkpoint en13 read-only WAV sample measurements
- Added streaming per-channel sample peak, RMS and signed full-scale sample counts for supported PCM16/24/float32 WAV. Uses fixed-size frame-aligned buffers and compensated sums; detects non-finite float samples, cancellation and ordinary size/mtime changes during measurement.
- File menu exposes measurement for WAV with background work and close-to-cancel. Labels explicitly distinguish sample peak/RMS from true peak/LUFS and do not equate full-scale samples with audible clipping. This is measurement only, no new DSP, limiter or normalization effect.
- Eight tests cover signed/stereo isolation, 24-bit rails, float over-range, silence, cancellation, NaN rejection, chunk boundaries and concurrent size change. 47 JVM tests, Kotlin compilation and lint pass (57 seconds). No APK assembled; measurement dialog pixels/TalkBack and device I/O behavior are still unverified.


## Checkpoint en14 EQ persistence and explicit neutral reset
- Extracted strict preference snapshot decoding. Full validation completes before applying anything, so a corrupt trailing band cannot partly change output gain/bypass. Rejects NaN/infinity, invalid booleans, duplicate IDs, nonpositive frequency/Q and unsupported slope values without overwriting existing settings. Existing seven-field band rows retain their old default slope. Empty band lists now round-trip rather than silently restoring 30 bands.
- Added reset-all-to-neutral that includes added bands and preserves their frequencies/bandwidths/count. Clears gains/solo/bypass/output gain and sets each band to enabled Bell, so pass/notch types cannot leave a supposedly neutral reset filtering audio. Existing redistribution remains a separate action.
- Authored numeric UI formatting now explicitly uses English/US numeric formatting regardless of device language. User filenames and recordings remain unchanged.
- Seven snapshot/reset tests plus prior tests, 54 total, Kotlin compilation and lint pass (58 seconds). No new DSP algorithm, APK or visual/device acceptance. Existing EQ disable still bypasses rather than mutes a spectral region; named preset files, temporary accept/cancel semantics, neutral-on-new-open policy and wider controls remain unfinished.


## Checkpoint en15 preset storage and explicit EQ cancel
- Added internal named preset storage using the validated snapshot format. New saves refuse name collisions; explicit replace requires the chosen existing file identity, stages/syncs a complete replacement and uses atomic rename. Names cannot escape the supplied directory. No preset directory migration or new user-file location chosen yet, and no preset picker exposed until its complete flow is connected.
- Added five tests for all-band roundtrip, duplicate-name refusal, guarded replacement, corrupt save/load preservation, name/path constraints and symlink boundary. Prior mutable snapshot tests support restoring the pre-open configuration.
- EQ dialog dismissal/cancel now restores its opening snapshot instead of silently saving. Save remains explicit and reports persistence failure without claiming success. Persistence runs off the UI thread and save/cancel is gated while it is in progress.
- 59 JVM tests, Kotlin compilation and lint pass (64 seconds). No APK assembled. Dialog layout/focus/runtime behavior and platform preference failures remain unverified. Preset selector/collision UI and neutral-on-new-open policy still unfinished; no claim of full preset delivery.


## Checkpoint en16 existing EQ PCM conversion fixes
- Neutral/bypassed PCM16 recording blocks now remain byte-identical instead of being rescaled by 32767/32768. Active output uses the correct signed scale with rounding and endpoint clamp. Playback PCM conversion uses the same corrected scale; no new effect algorithm added.
- EQ state arrays rebuild when channel count/sample rate changes, preventing stale mono state from being indexed as stereo. Invalid/partial-frame PCM blocks are rejected before modifying bytes.
- Four tests include all 65,536 signed PCM16 values for neutral/bypass identity, active gain endpoint behavior, mono-to-stereo reconfiguration and invalid buffer preservation. The first gain test exposed rounding-at-endpoint loss; changed conversion from truncation to rounding and reran successfully.
- 63 JVM tests, Kotlin compilation and lint pass (63 seconds), no APK. Existing EQ listening/live transitions and Media3 runtime remain unverified. This is a source regression fix, not acceptance of new processing quality.


## Checkpoint en17 model-artifact integrity foundation
- Added internal model storage validation/install component requiring filename, exact bytes, SHA256, HTTPS source, revision and license metadata. It does not claim those strings prove trust/license approval, and no actual model registry is selected.
- Valid existing artifacts skip opening the input source; missing/corrupt files can be streamed to a same-directory pending file with bounded size, cancellation, full hash, file sync and atomic replacement only after validation. Failed/cancelled installs preserve the prior artifact and remove their pending file. Symlink/path escape rejected.
- Five synthetic-fixture tests cover once-only install, truncation/extra bytes/hash mismatch, cancellation, metadata and symlink boundaries. 68 JVM tests, Kotlin compilation and lint pass (63 seconds).
- No network downloader, permissions, model binary, inference library or DSP integration added. No APK. Android filesystem/power-loss qualification, source-authenticity review, user-facing download/status UI and chosen engine/model licensing remain open.


## Checkpoint en18 separate recovered-audio export
- Added internal recovery export that re-inspects the full accepted journal immediately before choosing its latest committed audio. Invalid snapshots cannot export, and originals/accepted workspaces are never overwritten.
- Shared checked-copy component streams, supports cancellation, validates WAV plus copied hash, syncs output and publishes under a new name only. Live draft save now uses the same implementation. No recovery UI or processor-settings resume yet.
- Three tests cover valid committed export/original preservation/no overwrite, cancelled export cleanup and corrupt-stage refusal. 71 JVM tests, Kotlin compilation and lint pass (62 seconds), no APK. Host tests are not Android crash/power-loss/storage acceptance.


## Checkpoint en19 journal write-failure regression coverage
- Added injectable journal commit failure to the internal draft component. Tests prove a failed new acceptance or invalidation retains the prior live accepted stage and unchanged recoverable journal, with original audio intact. No prior accepted audio is deleted before a successful journal commit.
- 73 JVM tests, Kotlin compilation and lint pass (63 seconds), no APK. Still host fault injection rather than Android storage/power-loss acceptance.


## Checkpoint en20 navigation and transport lifecycle
- Replaced tab switching with a three-page horizontal pager bound to the same bottom navigation. Adds requested swipe navigation without architecture migration. Actual swipe/slider gesture interaction, focus and visible layout remain unverified.
- Media3 EQ processor resets filter history on flush/reset, avoiding old-stream filter tails after seek/reconfiguration. Added a pure chain-history reset test; actual Media3 callback/seek behavior still needs Android evidence.
- Serialized diagnostic init/log/clear operations, including timestamp formatter and disk writes, avoiding concurrent formatter/file races. No change to user-owned old log text.
- Narrowed draft precommit rollback scope so a committed audio target is never deleted by postcommit cleanup exception handling. Existing journal failure tests remain passing.
- 74 JVM tests, Kotlin compilation and lint pass; full pass 62 seconds, final extra-test pass 28 seconds. No APK or runtime/visual claim. Included prior researched NSNet2 stereo/control caveats.


## Checkpoint en21 safe recording names and library errors
- Rename now rejects path/control characters explicitly instead of silently substituting slash with an underscore, preserves Unicode user text and original extension case, rejects symlink destinations, and uses no-replace Files.move rather than a platform rename that might replace an existing destination. Invalid/failed rename logs a cause.
- Library reload failures now show a diagnostic error rather than escaping the coroutine silently; cancellation remains cancellation.
- Three name/path tests plus prior tests, 77 total, full Kotlin compile/test/lint rerun pass (70 seconds). First test pass caught dangling-symlink handling; fixed. A follow-up Unicode path test exposed the host shell's ASCII filesystem locale; reran the full suite with C.UTF-8 and UTF-8 JVM encoding successfully. This environmental adjustment is not an Android compatibility claim.
- No APK; file/menu pixels, Android filesystem behavior and user accessibility remain unverified.


## Checkpoint en22 existing EQ range safety and timer input validation
- Saved EQ values now must be finite and within the existing editor ranges (not invented wider controls): frequency 20-20000Hz, band/output gain +/-24dB, Q 0.1-10, slope in existing increments. A finite but enormous number can no longer reach filter coefficient overflow through saved preferences.
- Preparation snapshots bands for a processing block and removes deleted-band cache entries, reducing cross-thread mutation/stale-cache risk. This is not full concurrent-engine/UI qualification.
- Added exact bounded decimal timer-hours parsing and documented requested minute choices. No timer UI or auto-finish wired: active-time versus wall-time choice is held by main, alongside preset destination. Rejects invalid/overflow/submillisecond inputs instead of silently starting with a guessed duration.
- Five new tests, 82 total, Kotlin compilation and lint pass (67 seconds), no APK. Actual EQ listening/UI/device acceptance remains open.


## Checkpoint en23 source handoff and CI build gate
- Replaced the stale Arabic README, which still described old storage/build behavior, with English project/verification/signing/acceptance guidance. Does not translate or alter user files.
- Existing CI previously assembled an APK on every source push. Default push/manual workflow now runs source checks, compilation, tests and lint only; APK assembly/upload requires explicit manual build_apk input. Source instructions emphasize that this switch is not owner authorization and a fresh CI debug signer is not update-compatible.
- No workflow uploaded or executed, no APK assembled and no private key added. YAML parses locally. Added source invariants for default non-build CI/signing exclusions and a per-entry manifest verification script. Current application tests remain the 82 host JVM tests from en22, not a new device result.


## Checkpoint en24 explicit stage-format integrity
- Validates original WAV before creating an editing workspace. Invalid original input no longer creates an empty abandoned workspace.
- Accepted stages and recovery inspections must preserve original sample rate/channels/depth/encoding. A future engine cannot silently turn stereo into mono or leave a 16k model output mislabeled as the original-rate editor result. Explicit conversion must be designed separately before a differing format is accepted.
- Three tests for original validation, implicit format-change refusal and self-consistent-but-wrong recovered stage. 85 JVM tests, Kotlin compile/lint pass (66 seconds), no APK or device acceptance.
- Engine doc includes exact research-only NSNet2 checksums/contracts and synthetic host chunk/reset non-equivalence. Models are not inside the source archive or integrated into app.


## Checkpoint en25 broader host regression coverage
- Added existing biquad coefficient tests across supported sample rates, endpoint frequencies/Q/gain, filter types and pass slopes. Neutral gain-type response checked against unchanged input. These prove finite numerical output on chosen fixtures, not response quality/listening or new DSP approval.
- Added malformed WAV chunk/alignment/duplicate-format tests and 1,000 deterministic header mutation trials checking bounded valid offsets or safe rejection with input bytes unchanged. This is not exhaustive fuzz/security qualification.
- 90 JVM tests, Kotlin compile/lint pass (29 seconds incremental after 27-second coefficient pass), no APK.
- Added structured research-only NSNet2 artifact/contracts/synthetic host trial evidence JSON. No model binary is in source; no Android or listening acceptance implied.


## Checkpoint en26 continuation target integrity
- Continuation records original content identity on the worker before capture, then merge refuses a target changed since that point. Before atomic publication merge rechecks the target identity, preserving both original/addition on detected conflict. Self-merge paths are rejected.
- Hashing is off the service main thread, and oversized RIFF merge rejects before expensive hashing/copy. Long-file hashing still needs cancellable progress and Android I/O qualification; narrow check-to-rename races are not claimed eliminated.
- Two new preservation tests, 92 total, Kotlin compile/lint pass (67 seconds final rerun). No APK or phone/background/capture acceptance. No timer or preset destination assumption applied.


## Checkpoint en27 interrupted continuation recovery visibility
- Interrupted/failed noncancelled continuation audio is preserved under a unique visible recovered filename rather than left only under the library-hidden temp prefix. Original is untouched and diagnostics say the additional audio needs review, not that it is valid or complete.
- Merge-failure recovery also uses no-replace unique naming, preventing an older recovery file from being overwritten by a repeated failure. If move fails, it retains the temporary input and reports that actual filename.
- Two preservation/symlink tests, 94 total, Kotlin compile/lint pass (65 seconds). No APK. Actual capture exceptions, corrupted partial containers, Android rename behavior and recovery UX remain unverified. Explicit user discard still deletes only the current new audio; it is not reclassified as recovery.


## Checkpoint en28 cleanup resilience and model-origin validation
- AudioRecord release failures are logged independently so one cleanup exception cannot prevent the other recorder/projection cleanup and WAV header finalization attempt. Actual platform exception behavior remains unverified.
- Model metadata URLs now require parsed HTTPS authority without embedded credentials/fragments rather than a string-prefix check. One new URL-shape test, 95 JVM tests total, compile/lint pass (65 seconds).
- Added exact research-only GTCRN contract/hash/state evidence and synthetic host cache-retention results. No actual model binaries, native runtimes or new DSP packaged. Source tests do not prove Android capture/UI/listening acceptance. No APK.


## Checkpoint en29 cancellable file integrity
- Added cooperative cancellation to bounded hash reads, recovery inspection and checked-copy pre/post verification. Cancellation stays cancellation, not a false corrupt-draft warning. Continuation pre-capture hashing now responds to stop without opening capture afterward.
- Two cancellation/original-preservation tests,97 total, compile/lint pass64seconds. No APK or Android proof. Journal commit/atomic rename itself remains a bounded noncancelled commit section.
- Added pinned Silero model contract/hash/synthetic-silence evidence and resolved stale README license-alt-text confusion through exact source. No models/runtimes/DSP packaged or speech/listening acceptance.


## Checkpoint en30 editing cancellation and construction cleanup
- Live accepted-stage integrity checks and separate save now accept cooperative cancellation. Cancellation before journal commit removes only the new uncommitted stage; prior accepted audio/journal remain authoritative. The journal rename remains a bounded commit section.
- Original hashing occurs before workspace creation; initial journal failure cleans the newly created workspace rather than leaving an unusable draft. Linked pending outputs cannot be promoted.
- Four new tests cover target-hash cancellation rollback, cancelled save, injected initial journal failure and linked-output rejection.101 JVM tests, compile and lint pass65seconds. No Android process-death/filesystem proof or APK.


## Checkpoint en31 strict RIFF termination and paired merge identity
- Reject one-to-seven incomplete trailing chunk-header bytes inside the declared RIFF boundary. A full empty ancillary chunk after data remains supported; legacy terminal odd data still supported.
- Continuation merge hashes and rechecks the addition as well as the original before atomic publication, detecting changed additional recording instead of publishing unchecked data. This is change detection, not protection against malicious modify-and-restore races.
- Two targeted parser regressions;103 JVM tests, Kotlin compile/lint pass66seconds. No APK or real-device capture/filesystem proof.


## Checkpoint en32 no-follow draft cleanup
- Replaced recursive workspace deletion with a no-follow file-tree visitor. Linked directories/files and broken links are removed as entries, never traversed into external recordings. Used for close and initial-journal rollback.
- Two regressions preserve an outside recording behind a linked directory and remove a broken link safely.105 JVM tests, Kotlin compile and lint pass65seconds. Device filesystem qualification remains open; this does not protect against adversarial path swaps during traversal.


## Checkpoint en33 bounded identity verification
- Shared integrity hashing now requires a regular file, bounds bytes read to initial length, and requires exact byte count/unchanged length/modification time before returning identity. A concurrently growing file cannot keep verification reading indefinitely. Normal same-length edits changing mtime are detected; adversarial restored timestamps/content races are not guaranteed detected.
- Recovery discovery propagates cancellation between/within draft inspections.
- Two deterministic mutation/growth regressions;107 JVM tests, compile/lint pass66seconds. No APK/device proof.


## Checkpoint en34 editing job identity
- Acceptance now requires the exact outstanding job object issued by this draft. A copied/modified job cannot change stage/revision/output, point stale cleanup at already committed audio, or commit twice. Legitimate stale jobs are still discarded without changing accepted state.
- Two job-forgery/double-accept regressions;109 JVM tests, compile/lint pass66seconds. This is an internal API invariant, not a security boundary against code with arbitrary filesystem access. No APK/device proof.


## Checkpoint en35 explicit pending job discard
- Internal draft API can abandon a specific pending result without invalidating accepted audio or another outstanding job. Job authority is revoked before cleanup, so failed deletion cannot make an abandoned output acceptable again. Cleanup deletes only the pending entry and never traverses a linked target.
- Two pending-discard/link-preservation regressions;111 JVM tests, compile/lint pass67seconds. No connected editor UI, APK or Android acceptance.


## Checkpoint en36 bounded unambiguous draft inventory
- Journal reading now bounds bytes during the read, not just an initial file-size check, supports cancellation before parsing, rejects duplicate property keys and linked inventories/directories. Oversized journal writes are rejected before temporary file/publication, preserving previous valid inventory.
- Three regressions cover duplicate-field read-only rejection, oversized commit preserving prior journal and linked-inventory refusal.114 JVM tests, compile/lint pass68seconds. No APK, recovery UI or Android filesystem/power-loss acceptance.


## Checkpoint en37 bounded separate save
- Separate audio copy now limits actual copied bytes to the accepted source length, rejecting a growing file immediately and rejecting early EOF before sync/verification/publication. Existing destination and source are never replaced; failed temporary output is removed.
- Two deterministic copy-time growth/shrink regressions;116 JVM tests, compile/lint pass66seconds. No connected editor UI, APK or device acceptance.


## Checkpoint en38 concrete codec/runtime qualification
- Reproduced GTCRN owner demo off-app, delivered a private paired audition, and verified both ONNX variants produce identical output. No listening approval or integration yet. Corrected reconstruction preserves complete duration and passes short endpoint-impulse boundary trials.
- Inspected exact Android ONNX Runtime AAR1.23.2/1.32.0 manifests, ABI/library sizes and arm64 ELF segment alignment. Newer package automatically initializes telemetry transport and network permissions; no runtime selected or added. Complete bundled attribution and Android execution remain open.
- Qualified FLAC platform controls/container/input-depth path against Android docs and pinned AOSP source. No successful Android encoding trial, new app format, runtime or DSP integration. Details and exact source URLs in CODEC-RUNTIME-QUALIFICATION-20261123.md.
- Documentation/evidence only since en37; last source validation remains116 JVM tests plus Kotlin compile/lint. No APK assembled.


## Checkpoint en39 pinned MP3 host qualification and GTCRN control distinction
- Verified LAME4.0archive integrity against independent distinfo, built decoder-free/frontend-free host library, and encoded/independently decoded three synthetic stereo rates with exact tagged sample counts. Source/API/flush/tag/license distinctions documented. No Android dependency or format added.
- Documented that GTCRN has no native user parameter inputs; simplified export is not a sound preset, trained checkpoints are distinct candidates, and any dry/wet control would be app-authored and needs separate qualification. No approval inferred.
- Documentation/evidence only; latest source validation remains116 JVM tests/compile/lint. No APK or DSP integration.


## Checkpoint en40 engine-independent preview controls preparation
- Added a pure original/processed comparison state model: shared position, play/pause/loop intent, render readiness/failure, stale-result invalidation and Apply readiness. Parameter change revokes processed output immediately; no old result may masquerade as current.
- Six tests cover A/B continuity, stale/duplicate completion, duration mismatch, failure/retry, seek/loop and close.122 JVM tests, Kotlin compile/lint pass67seconds.
- Not wired to UI, playback, files or any new engine. No audible/visual/Android acceptance, residual feature, training or APK. Engine scope and removed-audio meaning remain held pending clarification. EFFECT-PREVIEW-CONTROLS.md separates current preparation from proposed interaction.


## Checkpoint en41 aligned removed-audio renderer
- User confirmed original-minus-aligned-processed residual listening and approved GTCRN/NSNet2. Implemented streaming PCM16/24/float input difference rendering to separate float WAV, preserving overrange values instead of silently clipping. Requires complete matching timeline, checks input identities, cancellation and no overwrite. Caller still owns proof of alignment; equal lengths alone do not prove it.
- Five tests cover exact differences, zero residual, incomplete result rejection, cancellation and nonfinite rejection.127 JVM tests, compile/lint pass69seconds. No connected UI/engine yet, no APK. Residual may contain removed speech and is not pure isolated noise.
