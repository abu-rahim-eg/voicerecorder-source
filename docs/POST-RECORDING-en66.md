# Opt-in post-recording enhancement handoff, en66

Record and Settings expose the same persisted Enhance after recording switch,
off by default. Service snapshots it at capture start. Successful non-discarded,
non-interrupted saved WAV is queued only after capture/continuation finalization.
Merge failure now sets recordingFailed and cannot queue the unchanged original
as a successful continuation. The saved audio exists before editor handoff.

App reads persisted pending paths while resumed and no capture is active. It
does not start an activity from background. One pending WAV opens the existing
partial denoise/EQ draft; close keeps capture and changes nothing unless a
separate final copy was saved. Missing/non-WAV/linked/outside-directory entries
are skipped. Queue is a preference path set, no arbitrary intent file opening.
Consumption acknowledges before opening, so activity death at that point may
lose the automatic prompt, never the already-saved recording; library entry is
the manual retry. This is not exactly-once or process-death editor recovery.

MP3/FLAC/AAC/AMR/Opus recordings stay saved but do not open the WAV-only editor.
This partial-format limit is visible on both switches and explained in Settings.
No silent decode/resample and no new DSP. Notification/runtime permissions and
background activity policies unchanged. Timer/preset choices not assumed.

Host compile, existing198 JVM tests and lint pass. Added source invariants verify
both switches, queue and resumed-only opener. No real SharedPreferences/service/
Activity lifecycle, visual, TalkBack, recording or Android handoff acceptance.
No APK or emulator attempt. Full requested enhancement chain remains incomplete.
