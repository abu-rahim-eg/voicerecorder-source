# VoiceRecorder device acceptance plan

Prepared against source checkpoint en160. This is a test plan, not a pass report.
No APK has been built or installed for this plan. Source compilation, 360 JVM tests and earlier lint checks do not establish Android or listening acceptance.

## Gate and evidence

- Do not build an APK until the owner's explicit build gate is met.
- Use the independent `com.fathi.voicerecorder` application and its existing signing identity. Never install over Fathi Record or alter its source, identity, settings or recordings.
- Back up the test library and settings first. Use disposable copies for destructive tests. Preserve Arabic filenames, legacy folders and existing recordings.
- For each case record: source checkpoint, device/Android version, available RAM/storage, selected source/rate/depth/channels/format, output filename, expected result, observed result, timestamp and pass/fail/blocked.
- Capture actual screenshots for layout, scrolling, contrast, labels and dialogs. Test TalkBack focus order, slider values, direct entry, switch state, long-press actions and error announcements. Semantics in source are not proof.
- Listen on headphones at safe volume. Record false positives and audible artifacts; synthetic numerical tests are insufficient.

## 1. Capture identity and preservation

1. Open an existing Arabic-named recording and a legacy-folder recording. Play, rename a disposable copy, cancel a rename, and return to the library. Originals must remain accessible.
2. Continue before and after a disposable WAV in mono/stereo and each supported depth. Confirm order, duration and format; global recording preferences must not change.
3. Finish, cancel, interrupt and restart a short capture. Cancel must not delete unrelated recordings. A failed capture must identify recoverable audio rather than silently report success.
4. Check first launch and upgrades with existing settings. The new default-on RMS range must be visible. AAC/AMR/Opus refusals must explain how to disable unsupported capture effects, not silently switch format.

## 2. RMS capture range

- Confirm separate controls for the peak gate and RMS range; their names and effects must not be confused.
- Verify default -60 to 0 dBFS, enabled. Disable/re-enable and reopen the app: bounds and fades remain saved. Change settings during a recording from another screen: current session settings must stay fixed.
- Feed controlled quiet/in-range/over-upper-bound input. Verify 20 ms linked-channel RMS behavior, silence outside both bounds, unchanged sample/frame count and no hidden time deletion.
- Test stereo with loud audio on one channel, antiphase channels and different channel levels. No hidden downmix or one-channel decision cancellation.
- Compare zero fade, 5/20/60 ms and a custom fade. Check every range entry/exit, short runs, partial final window and end-of-stream with no range exit. Listen for lost word beginnings and clicks.
- Pause and resume inside a partial detector window and during fade lookahead. Accepted tails must flush once, windows must not combine across a manual gap, and paused audio must not leak.
- Enter a large exit fade at high rate/stereo. Unsafe memory settings must fail clearly before recording meaningful audio; no freeze or silent clamp.
- Mixed microphone/system capture: verify the range acts on the combined signal, before recording EQ, as labeled. System-only capture must not claim a microphone gate ran.

## 3. Voice range calibration

- No microphone starts on opening settings. Start requires the explicit measurement button and microphone permission.
- Denied permission, unavailable source, unsupported 24-bit on older Android, and mixed/system source must fail clearly with unchanged settings.
- Speak for at least one second. Confirm min/max windows plus 3 dB are clamped to supported bounds and only Apply changes settings. Silence/too-short input must not produce an accepted suggestion.
- Stop, dismiss, navigate away, background the app and rotate during measurement. Verify recorder release, no persisted audio file and no stuck ownership lock.
- Simultaneously attempt Record and calibration. Only one may own the microphone path; failure must be understandable and recoverable.
- Test selected primary/camcorder/unprocessed requests, rate, mono/stereo and PCM16/24/float where available. Hardware route claims require direct device evidence.

## 4. Automatic capture

- Off by default. Unsaved editor suggestions are not active configuration. Save does not enable. Record explicitly arms.
- Initial waiting should save no pre-roll. A raw RMS window reaching the threshold must trigger even if the payload peak gate/range later mutes it.
- Verify threshold endpoints and equality, quiet-delay reset by renewed sound, and same-file auto-resume. Manual pause must never be overridden by loud input.
- Test quiet delay shorter/equal/longer than retained quiet duration. Retention caps actual quiet frames per gap, adds no padding and never lengthens a physical gap. It may retain quiet frames after the detector enters auto-pause until the separate budget is exhausted.
- Exercise rapid pause/resume/finish/cancel while hardware reads and file writes are active. Stale read generations must not commit after the lifecycle boundary. Measure pause latency while a block is admitted.
- Confirm displayed/notification saved duration and active-basis timer follow written frames, not initial waiting. Wall-clock timers remain independent. Automatic notifications must not run a misleading wall-clock chronometer.
- Check ongoing notifications, screen lock, app background, OEM power restrictions, microphone privacy revocation and source-app capture restrictions.

## 5. Tail recovery and low storage

- Simulate a capture error with accepted partial automatic/range windows buffered. Attempt a single tail drain, finalize a valid WAV and identify failure accurately.
- Simulate a partial disk-write failure. Never retry the same sink block or duplicate bytes. Final header/data length must describe only known complete committed frames; inspect recovery behavior carefully.
- Cancellation must discard buffered tail and the cancelled capture, not other files.
- Process death cannot run cleanup. Inspect partially written WAV recovery separately; do not treat the in-process drain as a process-death guarantee.
- Force low storage during recording, preparation, model download and render. No original should be overwritten. Lookahead can hold uncommitted audio and is not durable storage.

## 6. Neural room dereverb

- Model is not bundled. Explicit download/reuse verifies exact size/hash. Missing/corrupt/duplicate model names, denied/revoked folder permission, provider errors and cancellation must fail safely.
- Selected folder applies to inference and download. Existing files must not be overwritten or deleted on ambiguous provider identity. Test concurrent requests and a provider changing independently.
- Check mono/stereo, short/long files, partial chunks, bounded working disk/RAM, cancellation and memory pressure. Android inference performance remains unknown until measured.
- Amount 0 must be exact bypass. Audition full and mixed amounts, stage bypass/reset, A/B and aligned residual. Amount is a mix percentage, not a claimed percentage of echo removed.
- Exercise direct supported 44.1 kHz WAV and explicit preparation of MP3/M4A/AAC/OGG/FLAC and other rates. Unsupported/encrypted/multichannel input must refuse without hidden downmix. Prepared/result WAVs remain separate; no automatic restoration of lossy information or original container.
- Validate decoder output declarations, PCM16/float, EOS, encoding/rate/channel changes, empty output and cancellation. Confirm original hash unchanged and working-copy publication behavior when close/cancel races publication.
- GPL model distribution obligations remain a release review item, not solved by source tests.

## 7. Noise profile proposals

- Preserve manual selection and quietest-interval search. Ranked search is a separate option.
- Audition each ranked candidate before Accept. No search or fallback may silently change the applied profile. New search/manual interval edits must clear stale proposals.
- Test stationary noise, silence, tonal hum, speech, breaths, music, nonstationary noise, antiphase and loud second channel. Record false positives and missed useful noise.
- Cancel long scans and close the dialog. Original stays unchanged; memory use should not grow with file duration. Metrics are heuristics, not confidence percentages.

## 8. LF-burst repair proposals

- Search leaves audio unchanged. Selecting a proposal only changes the interval, then explicit preview/review/separate-save remains required.
- Test isolated low-frequency bursts, continuous bass, voiced vowels, music, silence, stereo and subtle events. Proposals are not phoneme recognition. Listen for voice thinning from the selected high-pass repair.
- Check first/last partial blocks, short files, candidate count cap, long-file scan memory, cancellation and unchanged source identity.
- Original/edited playback and save must refer to the current interval/settings. A changed selection must invalidate the old render.

## Release verdict

Record each section as PASS / FAIL / BLOCKED with evidence. Do not turn absent evidence into PASS. Resolve data-loss, wrong-output, permission, stale-preview and lifecycle failures before acceptance. Audio quality and accessibility need their own explicit verdicts even when numerical checks pass.

## Added source coverage through en170, still unaccepted on-device

- Live silence shortening: test configured raw threshold and retained gap length separately from automatic capture. Confirm retained payload bytes, stereo linking, shorter saved duration, hard-cut clicks, manual/automatic boundary resets and both modes together. UI labels and notification saved duration must name live shortening correctly when automatic capture is off.
- Evidence history: explicit declaration inspections must create declaration entries only. PCM finalization observations must not imply listening or routing approval. Change the device environment and verify changed-signature labels. Corrupt entries and truncated listing counts must remain visible. History save failure must not lose audio. Export/import and explicit listening-review entry are not implemented yet.
- LUFS plus limiter: compare with constant-gain LUFS. Verify target gain precedes the single linked sample limiter, then measured constant true-peak guard. Check actual achieved LUFS and true peak, not just target text. Try unattainable targets, silence, short files, ceiling boundaries and cancellation. Confirm source unchanged and stale/failed render not accepted. Additional user-enabled limiter stages must be identified as double limiting. Native loudness execution is still untested on-device.

## Microphone EQ layout suggestion, source en173

- Confirm opening EQ does not start a microphone. Start only with the explicit Analyze button. No audio file is stored.
- Denied permission, raw-source declaration failure, unsupported rate and simultaneous recording/calibration must leave EQ unchanged.
- Test stop, dismiss, background and source change while measuring. Confirm microphone release and owner-lock release. No suggestion should silently apply.
- Speak, remain silent and feed clipped/tonal/broadband input. Layout is energy-derived and zero-gain, not corrective EQ or proof of voice range.
- Inspect suggested count/range, change count, discard, and explicitly replace the current draft. Existing named presets must stay unchanged. Output gain/bypass should stay unchanged; old band layout is replaced only by the explicit action.
- Verify active playback/preview and recording EQ settings do not expose a partially replaced layout or stale render. Review undo expectations before accepting the UI behavior.
- Test the standalone Normalize entry too: it opens the same enhancement normalization controls. LUFS-plus-limiter availability there follows that shared path; it is not a separate independently tested implementation.


## Destination, evidence and Vorbis additions (source only)

- SAF: select a real private writable tree, persist across restart, revoke grant, disconnected/cloud/offline provider, collision, provider rename, failed or truncated write/read and cancel during copy. Verify original local recording survives every failure. A copy is additional, not library migration. Foreground notification and CPU lock through copy require device observation. Continuation is excluded.
- Evidence: export to private file, cancel picker, corrupt/truncate/trail backup, duplicate import, interrupted partial import and retry, confirm imported dates/environment/kinds remain distinct and never become device approval. Full readable history is required for export, bounded to1000 entries and8Mi characters.
- Listening review: play actual saved file from library first, select the corresponding original observation, name the file and findings. Review is a subjective user report; no automatic pass, routing proof or imported-review eligibility. UI/TalkBack/pixels unverified.
- Vorbis: microphone mono/stereo44.1/48kHz and64/96/128/160/192kbps, effects, empty/short and long captures, cancel, encoding failure/disk full, force close and recovered WAV; independent decode identifies Vorbis, not Opus, exact granule duration, perceptual listening and channel identity checks. System audio remains WAV. Host native smoke tests and JVM parser tests are not device/listening acceptance.

## Streaming EQ region-mask additions

Source now routes fixed snapshots through Media3 and PCM16/24/float recording. Test Android playback short/long/empty inputs, EOS tail once, seeks and flush discarding pending samples, dry/result/difference sample alignment, repeated setting changes and bypass, mono/stereo and rate changes. Setting changes drain the old mask before beginning the new snapshot, so boundaries may have audible transients. Capture settings are snapshotted at start; manual/automatic pauses preserve one saved-file timeline and final stop drains the mask once. Cancellation discards pending tail. Integer output clips safely; float recording retains finite headroom. Very narrow/out-of-Nyquist muted regions refuse, not silently ignore. Verify CPU use and latency at96kHz before claiming realtime suitability. JVM tests and compilation do not establish these Android/pixel/listening outcomes.

Streaming allocation review: dry timeline storage now uses a primitive float ring, not one boxed Float object per sample. Unchanged Media3 settings compare copied snapshot values instead of encoding/parsing text every audio block. FFT channel work arrays are now reused and output accumulation uses primitive storage. Per-call output arrays and snapshot copies remain; source changes do not prove sustained realtime CPU/GC behavior. Settings are applied at input block boundaries: the old fixed snapshot is fully drained, then the new one starts. This preserves all frames and aligned dry audition, but does not crossfade and may click/ring at changes. No sample-continuity or audible-smoothness claim is made. Test rapid edits and long96kHz stereo sessions on actual hardware.

## Primary destination current checks and reconciliation

Primary open/share performs an off-UI metadata query requiring one matching name/size row. This is not a content-hash check. An explicit read-only full-content check compares current bytes/SHA256, with a cancel action and cancellation between reads. A blocking provider read/query can still delay cancellation; no hard provider timeout is claimed. No result is cached as permanent availability. Test revoked grants, renamed/truncated/same-size-mutated files, unknown size, ambiguous rows, offline provider, blocked reads, cancellation and leaving the screen. Sharing is still the user's explicit chooser action.

Local reconciliation only advances a VERIFIED journal when an identical registry record already exists, including URI/hash/recovery path. No missing record is invented and no provider object is created/deleted. Corrupt/conflicting metadata refuses reconciliation. Test process death after registry commit before REGISTERED phase and verify idempotency. Pending/CREATED stay unresolved. Primary mode remains new-capture designation plus retained visible local recovery, not full URI editing parity. Existing recordings must remain untouched.

## First room model download acknowledgement, en214

First Download or verify press must open a scrollable English notice with GPL-3.0 full bundled text, pinned source and exact download URL/hash/size, personal programming/comparison purpose and noncommercial/non-distribution intent. That intent is not a legal exemption or clearance. No network download before the unchecked acknowledgement is explicitly selected and Acknowledge and download is pressed. Cancel/back/dismiss must start no download. A missing bundled licence or failed preference commit must fail closed. Acknowledgement is keyed to notice revision/model SHA/download URL and a changed key must show the notice again. Licence/source notice remains reachable after acknowledgement. Verify TalkBack heading order, long-text scroll, checkbox label/state, disabled confirm, cancel/back and focus return on device. Pixels and TalkBack were not inspected in this source-only/no-APK pass. Existing model reuse must still verify exact bytes/hash, not redownload. Rendering/inference never auto-downloads.

## en215 supersedes the blocking en214 acknowledgement

At the user's revised request, Download or verify works directly, without acknowledgement preferences or a blocking licence screen. The optional read-only licence/source/details screen remains reachable in Models and licenses and the enhancement view. It cannot trigger downloads. Full GPLv3 text is retained. Personal use is an intended scope, not a general licence exemption. Distribution is not cleared and any future distribution requires renewed review. Previous en214 first-download-gate acceptance steps are historical and no longer describe current behavior.
