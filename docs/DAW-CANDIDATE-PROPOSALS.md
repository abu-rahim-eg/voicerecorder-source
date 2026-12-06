# Professional recorder/editing candidates

2026-11-25. Candidate list requested for consideration, not a claim these functions exist or are all approved for immediate implementation. Reference set: Cubase, Sonar, Studio One, Ableton, Pro Tools, REAPER, Audition and Audacity. Inspired by the user's DAW references as workflow goals, not verified feature parity with a specific product. Android recorder remains the active project. A possible desktop application is exploratory only. No keyboard-shortcut work in this queue.

## Editing and navigation
- Clip gain envelope: change a clip's level without changing its source. Audio-first: named points with exact time/gain, next/previous point, numeric edits and audition before/after. Extends existing fixed gain, not a duplicate fixed-gain filter.
- Clip fades and crossfades: smooth starts/ends and joins between overlapping clips. Audio-first: choose clips from an ordered list, edit fade duration/curve numerically, speak overlap and audition loop. Current sequential arrangement has no overlaps/crossfades.
- Markers and regions: named positions and ranges for takes, mistakes and chapters. Audio-first: marker list, next/previous marker, speak name/time/duration, set boundaries from current playhead. No requirement to see a waveform.
- Waveform/spectral landmarks: jump by transient, silence, peak or selected frequency activity. Audio-first: meaningful labelled results, source time and confidence, optional earcon plus scrub. Preserve human review, never auto-delete based on a detector.
- Ripple edit extensions: choose whether later clips move on one track or all tracks and preview affected items. Extends current OFF/TRACK/ALL movement rules; report exact shift/count and preserve locks.
- Selection normalization: normalize only a named range without changing surrounding audio. Audio-first: speak bounds, measured input/target/result, audition edges, confirm new range processing. Extends existing target normalization.
- Batch processing: apply an approved chain/export preset to selected files. Audio-first: file checklist and order, dry-run changes/output names, per-file progress/results, stop/retry failed items, never overwrite originals silently.

## Tone and dynamics
- Parametric EQ task presets: labelled starting settings for voice warmth, rumble, harshness and S/SH, with every band still editable. Audio-first: preset description and quick before/after, no claim a preset fits every voice. Extends existing EQ/presets, not new EQ engine parity.
- Noise gate/expander: reduce low-level sound with adjustable threshold, range, hysteresis, attack/hold/release and sidechain filter. Audio-first: gain reduction spoken on demand, listen-only detector, wet/dry. Separate amplitude tool from existing Silero speech gate.
- De-esser extensions: two separately tuned S/SH bands, detector audition and reduction readout. Extends existing frequency/wideband/split-band and S/SH presets; not letter recognition.
- Multiband compressor: independently control dynamics in selected bands with linked stereo, bypass/solo and crossover controls. Audio-first: band list with frequency range and gain reduction, solo detector/output, numeric settings and crossover checks. New DSP requires phase/latency/edge validation.
- Limiter extensions: a genuinely oversampled true-peak gain envelope and transparent loudness-matched comparison. Extends existing sample limiter plus measured post-guard, not relabelling it. Audio-first: speak input/output peaks, ceiling, maximum reduction and overload count on demand.

## Measurement and quality
- LUFS meter: integrated/short-term/momentary loudness, loudness range and true peak with clear reset/range. Audio-first: on-demand summary or configurable sparse announcements, no continuous speech flood. Extends existing loudness normalization analysis.
- Clipping and silence cues: optional earcons at detected boundaries/overload, independent monitor level/mute, no cues in saved audio. Audio-first by definition; defaults off until chosen.
- A/B loudness matching: compare filter result at similar listening loudness without silently changing saved audio. Audio-first: announce input/result/matched state and separate monitor gain from export gain.
- Export preflight report: source/output format/rate/channels/bit depth, estimated storage, intended target, clipping and unsupported settings. Audio-first: concise review with detail on request, distinguish measurements from estimates.

## Projects and workflow
- Reusable chain/export presets: named, versioned settings plus compatible input checks and readable changes. Audio-first: categories, search, compare old/new values and restore defaults.
- Persistent history: disk-backed undo/redo with named checkpoints, explicit quotas/recovery. Audio-first: action list with time/target and jump/preview before restore. Current100-step session history is not this.
- Render queue extensions: multiple jobs, pause-at-safe-boundary, per-file retry and archive. Extends one-active foreground job and restart recovery; do not promise resuming arbitrary encoder state.
- Portable project bundles: source references or optional included audio, decisions, missing-file review and deterministic export. Audio-first: project tree, missing-media list and explicit relink candidates, no silent identity substitution.

## Implementation order
Continue the existing approved export/encoder, persistent-history and correct regional-preview work first. These candidates are proposals for later user selection. Prefer a small end-to-end accessible workflow over matching a DAW toolbar by appearance.

## Audacity-inspired additional candidates
- Learned noise reduction: select a noise-only profile, tune reduction/sensitivity/smoothing, audition removed sound. Audio-first range picker and looping detector audition. Existing spectral-profile engine is disabled by the user's earlier instruction; this is a fresh proposal, not permission to re-enable it.
- Change tempo vs change speed vs change pitch: separate time-preserving pitch, pitch-preserving stretch and linked varispeed. Audio-first exact ratios/semitones/target duration, preview boundaries and latency. New implementation/licence/quality work, no hidden resampling.
- Truncate silence: existing gap shortening already covers threshold/minimum/retained duration/fades; add reviewable detected-silence region list with per-region keep/shorten override rather than another duplicate button.

## Queue update2026-11-25,en404
Parent relayed explicit approval for only these five: clip fades/crossfades; named markers/regions; A/B level match; on-demand LUFS summary including momentary/short-term/integrated/LRA/true peak; batch processing. They follow the current export/consent, persistent-history and regional-cache work. Other candidates remain proposals and require new user approval before implementation. No keyboard shortcuts. Approval is not a completion claim.
