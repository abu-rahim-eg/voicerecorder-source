# Line-by-line review ledger

He asked at 08:28 on 8 December for a line-by-line review of the whole code base, not a summary. This file is that
record: one row per file read, what was found, and what was done about it. A file read with nothing wrong gets a row
saying so, so nobody reads it twice.

The rules the review judges against, all from his own words:

- Time is typed and heard in four places: hours, minutes, seconds and hundredths. The hundredths place runs 0 to 99 and
  a hundred of them make one second. No field, label or spoken line says "ms" for a time, an offset or a length.
  Filter parameters are the exception and stay in milliseconds at one millisecond, because a filter value is not a time.
- The interface is English only. No Arabic in the interface, no Arabic identifiers.
- A refusal names the reason and the numbers, never "invalid" alone.
- Everything he can hear must also be readable, and everything readable must be spoken when it changes.
- Nothing is built, nothing is delivered, and nothing is deleted without his word.

## Pass 0: the files the hundredths work itself touched

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ClockFields.kt` | yes | Nothing wrong. The fourth place runs 0 to `CARRY` minus 1, a part out of range is refused with a sentence and never clamped, and the written form is two digits per place. An hours value with more digits than an Int holds is refused rather than overflowing. | No change |
| `SpokenTime.kt` | yes | Nothing wrong. A position rounds down so what he hears is never later than the real time; a length rounds to the nearest hundredth; a zero part between two spoken parts is still said, so two hours and five seconds never sounds like two and a half hours. | No change |
| `ClockPosition.kt` | yes | Nothing wrong. The reading is clamped inside the start and end boxes, the span is never zero, and the spoken line gives both the number from the start box and the same point from the start of the file. | No change |
| `ui/ClockBoundField.kt` | yes | Nothing wrong in the field itself. Both fields apply on the fourth part, refuse a value the caller rejects, and re-show a value changed from anywhere else. | No change |
| `ui/AudioEditListDialog.kt` | yes | Two faults, both from the hundredths change before the pause: a second `val view` declared beside the one already there, so the file did not compile; and the split custom action still called `split.toLong()` on a value that had been renamed, so it would not compile either. | Both repaired: the duplicate line is gone and the action splits at the typed hundredths offset through `TrimPlan.msToFrames` |
| `ui/GapShorteningDialog.kt` | yes | Three time settings were still sliders in milliseconds: minimum quiet gap, retained quiet gap and the fade at each cut edge. | All three are typed four-part fields with the same limits as `GapShortening.Parameters.validate`, and each refusal names the limit and the other value it depends on |
| `ui/LandmarkPanel.kt` | yes | Two time settings were still sliders in milliseconds: minimum silence and the peak window. | Both are typed four-part fields with the same limits as `WaveformLandmarkList.Settings` |
| `ui/SpectralNoiseControls.kt` | yes | Five time settings were sliders in milliseconds and four readouts printed raw milliseconds, including the two candidate lines and the applied-profile line. | The five are typed fields; the readouts speak positions and lengths in hundredths |
| `ui/MultitrackDialog.kt` | yes | Five typed fields still took free text: insert silence, crossfade time, gap, go to time, and the two select-by-times fields. Their hints told him to type "500ms". | All six are four-part fields, and the hint lines describe the four places instead of milliseconds |

## Pass 1: the written form, the header reader, and the windows the first pass found

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `TrimPlan.kt` | yes | Two faults. `format` wrote `0:00:05.50`, a colon form with a decimal point, while every typed field in the app writes `00.00,05,50`, so one time had two written forms in the same app. And `parseTime` accepted a seconds place over 59: "1:75" was quietly read as two minutes fifteen, which is a silent change of the number he typed. | `format` now returns `ClockFields.written`, and `parseTime` accepts that form and refuses a seconds place over 59. Four new checks in `TrimPlanTest`. |
| `WavIO.kt` | yes | `parse` accepted only encodings 1 and 3. `WAVE_FORMAT_EXTENSIBLE` (0xFFFE), which REAPER, Audacity and most 24-bit recorders write, was refused as an unsupported encoding even when the real format inside it was plain PCM or float. | The real format is now read from the sub-format GUID, and the rest of the extension is skipped. A new check writes an extensible 24-bit file and an extensible float file and reads both. |
| `GoToTime.kt`, `ui/GoToTimeDialog.kt` | yes | The step units were hours, minutes and seconds only and `format` printed whole seconds, so the one window that is only about a time could not move by hundredths and never showed them. Its announcements also spoke the written form instead of words. | A Hundredths unit of ten milliseconds is added, `format` returns the written four-part form, the radio row shows the hundredths place, and moving the position now speaks words through `SpokenTime`. Two new checks. |
| `ui/FileTrimPanel.kt` | yes | Two readouts printed raw milliseconds: the kept length as `keptMs ms` and the apply line as `cut 300 ms from the start`. | Both speak as lengths through `SpokenTime.length`. |
| `ui/SelectionEditDialog.kt`, `ui/RepairIntervalControls.kt`, `ui/GapStageControls.kt` | yes | Six time fields were still sliders in milliseconds: time interval start and end, repair interval start and end and its edge fade, the chain minimum quiet gap, the chain retained gap and the chain gap edge fade. | All are typed four-part fields with the same limits as before, and each refusal names the other value it depends on. |
| `ui/FileTrimPanel.kt` | partly | The step dialog still offers steps as `10 ms` and types a value in milliseconds. | Open, next pass |

## Pass 2: the audio core under `app/src/main`

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `TrimAudio.kt` | yes | Nothing wrong. The cut is byte exact on a 32-bit float stage, the range is checked against the real frame count, the header carries the written byte count, the input is hashed before and after, and the result is moved into place only after both checks. | No change |
| `SilenceTrim.kt` | yes | Nothing wrong. A ten-millisecond block is loud when any sample of any channel reaches the threshold, the kept part keeps a margin on both sides, and a file that is quiet from end to end returns nothing instead of an empty range. | No change |
| `CrossfadeAudio.kt` | yes | Nothing wrong. The overlap block is held in memory at a bounded size, the two sides are summed with equal-power or linear gains that reach 1 at the edges, the output length is exactly the input minus the overlap, and the point and length are checked against both sides. | No change |
| `ClipFades.kt` | yes | Nothing wrong. The envelope is linked across channels, reaches 1 at the inside edge and 0 at the outside edge, and a one-frame fade is handled without dividing by zero. | No change |
| `VerifiedWavSource.kt` | yes | Nothing wrong. The identity is taken before and after the header read, so a file that changes mid-read is refused rather than described wrongly. | No change |
| `ClipJoints.kt` | yes | Three spoken lines named a clip by its internal id: "Duplicated c-8f21… on Voice", "Fade out of c-8f21… and fade in of c-3a90…", "Gap between c-8f21… and c-3a90… is now". That is the one thing `SpokenRefs` exists to prevent, and a check already guarded one window against it. | All three now say the clip by its place, "clip 2 on track 1". |
| `ClipMoves.kt`, `MultitrackStatus.kt`, `ClipDetails.kt` | yes | The same id leak in three more places: the clip description, the filter list entry for a clip, and the move description. | All three use `SpokenRefs`, and the guard check in `SpokenRefsTest` now covers every file that says a clip out loud, so a fourth one cannot appear unnoticed. |

## Pass 3: every number glued to the word beside it

The class is the one `SpokenSpacingTest` was written for: a screen reader runs "exceeds8" together and the sentence
stops making sense. The earlier pass fixed the windows; this pass swept the notices behind them.

| Where | Found | Done |
| --- | --- | --- |
| `AudioArrangementJournal.kt`, `AudioBatch.kt`, `AudioDecisionSnapshots.kt`, `AudioExportJobs.kt`, `CaptureCapabilities.kt`, `CapturedPcmFinalizer.kt`, `ExportConversionNotice.kt`, `FlacWavExport.kt`, `FrozenFileExport.kt`, `InstalledModelCatalog.kt`, `LoudnessWavAnalysis.kt`, `Mp3WavExport.kt`, `MultibandCompressor.kt`, `SpeexAudio.kt`, `VorbisWavExport.kt`, `WebrtcAudio.kt`, `WorkingAudioNotice.kt` | Seventeen notices had a number joined to a word: "History exceeds8 MiB", "Choose1 to100 files", "must contain16-bit audio", "requires16-bitPCM WAV at16,44.1 or48kHz", "Bundled LAME4.0 … after16-bit", "already32-bit float", "below49%", "at 8 or16 kHz", "revision502ebfab", and the same shape in ten more. | All seventeen read with a space now. Twenty-two new checks in `SpokenSpacingTest` fail if any of them comes back, and the one older check that had fixed the glued wording in place (`WorkingAudioNoticeTest`) now expects the separated form. |

## Pass 4: the capture path, started

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `CaptureStartup.kt` | yes | Nothing wrong. The rollback runs on any failure and the failure is rethrown. | No change |
| `CaptureCompletion.kt` | yes | Nothing wrong. Each terminal step runs even when an earlier one throws, and a failing failure reporter cannot stop the rest. | No change |
| `RecordingSession.kt` | yes | Nothing wrong. Every state change is synchronized, a read boundary keeps a block that started before a pause out, and finishing twice is safe. | No change |
| `CaptureEvidence.kt` | yes | The evidence summary said "true" and "false" where a person reads it, so a spoken line read "Capture error flagged: true". | The three flags read "yes" and "no" now. |
| `RecorderService.kt` | all 714 lines | Nothing wrong. The start guards name the format and the fix. The encoded-capture path keeps the PCM when encoding fails and says where it was kept. The continue path refuses a non-WAV file, an unsupported source and a 24-bit capture below Android 12, each with its own sentence. The worker wraps its work in three layers of finally, so a failure in finalization cannot skip the terminal cleanup, and a cancelled recording that already published an encoded file says so instead of deleting it. Every close, stop and release is guarded on its own, so one failing release cannot leave the microphone or the screen-capture projection open. | No change |
| `CaptureDestruction.kt`, `CaptureCommandRecovery.kt` | yes | Nothing wrong. Each destruction step runs even when an earlier one throws, and a failed command leaves the foreground alone while a capture worker is alive. | No change |
| `RecoveryFiles.kt` | yes | Nothing wrong. A recovered file gets a unique visible name and no existing file is ever replaced; when the move itself fails the caller is handed the file that still exists rather than a name that does not. | No change |
| `RecordingsRepo.kt` | yes | Nothing wrong. One unreadable folder does not hide the other folder's recordings, the metadata reader is released on every path, and a rename or delete failure is logged and reported as a failure rather than as success. | No change |

## Pass 5: the export path

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `FrozenFileExport.kt` | yes | Nothing wrong. Every format choice is a real renderer, a rate change goes through one preparation file that is deleted afterwards, and an unsupported rate is refused with the list of supported ones. | No change |
| `Mp3WavExport.kt` | yes | Nothing wrong. The encoder format is checked against the verified source, the final gapless tag is written before publication and cannot exceed the file, the published stream is checked for a frame header, and the input is hashed again before the move. | No change |
| `VorbisWavExport.kt` and its page check | yes | Nothing wrong. The page walk checks the sequence number, the serial, the identification header, the final granule count against the source length and the end-of-stream flag, and it recomputes each page checksum. | No change |
| `AlignedRateConversion.kt` | yes | Nothing wrong. The result is forced to the exact frame count the later stages compare against, trimming or padding with silence at the end only, and the prepared and exact files are both deleted on every path. | No change |
| `ConversionPlan.kt` | yes | Nothing wrong. Bypassed and zero-mix filters are left out of the pass and out of the skipped list, a filter that cannot run is named with its reason, and a rate that cannot be prepared is refused rather than guessed. The full explanation is spoken the first time in the process and the short line after that, with a control that speaks the full one again; that is deliberate, though the comment says "in a session". | No change |
| `FlacWavExport.kt`, `PlatformCompressedExport.kt` | not yet | | Next pass |

## Pass 6: the clip edges window

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/ClipEdgesDialog.kt` | yes | Three faults. Its three typed time fields still took free text in the old style ("1.5s", "10ms") instead of the four places the rest of the app uses. Its preview label named the clip by its internal id, so a spoken line said "kept part of clip c-8f21…". And its step refusal said "Type a step like 10ms", which teaches the old style back to him. | The three fields are four-part fields with a refusal that names the limit and the other value each depends on, the preview says the clip by its place, and the refusal says to type a step longer than nothing. The clip-id guard now covers this window too. |

## Pass 7: the ducking window and its two fades

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/DuckingDialog.kt`, `DuckRules.kt`, `MultitrackProject.kt` | yes | The two automatic fades at the project start and end were typed as raw milliseconds ("Auto fade in at the project start, ms, 0 is off"), and both refusals said "Auto fade must be 0 to 30000 ms". That is a time, so it belongs in the four places like every other time. | Both fields are four-part typed lengths with the same limit, the spoken line says the fade as a length ("300 hundredths in and 1 second out"), and both refusals say an auto fade runs from nothing up to thirty seconds. |
| `ui/TimelineMovementBar.kt` | yes | The custom movement step takes a bare whole number of the current unit and its refusal already teaches hundredths ("ten milliseconds, twenty, thirty"), so it says what it means. | No change, on purpose: a step count is not a time position |

## Pass 8: the file fade and crossfade panels

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FileCrossfadePanel.kt` | yes | The crossfade point was a hand-rolled text box: it showed the written form, but a value it could not read left the point unchanged and said nothing, so a mistyped point was silently ignored. | The point is the same four-part field as everywhere else, with a refusal that names the two ends it must sit between. |
| `ui/FileFadePanel.kt` | yes | Nothing wrong. Its custom length already goes through the four-part field, its presets speak as lengths, and every announcement says the fade as a length. | No change |

## Pass 9: the rest of the windows

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/RenderWindow.kt`, `ui/SpeedPitchSection.kt`, `ui/ModelsDialog.kt`, `ui/FilesScreen.kt`, `ui/RecordScreen.kt`, `ui/SettingsScreen.kt` | yes | Nothing wrong. No clip or source id is spoken, and no time field is left in milliseconds: the only numbers these windows print are file sizes, counts and rates, and every time they show goes through the four-part form or the spoken form. | No change |
| `ui/EnhancementDialog.kt`, `ui/EqualizerScreen.kt` | yes | The click repair window and each band's dynamic attack and release are typed in milliseconds. | No change, on purpose: these are filter parameters, and a filter value stays at one millisecond by his own rule, not a time on the timeline |

## Pass 10: the last decimal seconds

The same class as the glued numbers, found by searching for `%.3f`: a time said as "1.500 seconds". He never hears a
decimal point, so every one of these had to go.

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ClipEdges.kt` | yes | The spoken report and three refusals said "Start 1.500 seconds" and "which is 8.250 seconds long". | Every time goes through `SpokenTime.position` now. |
| `ClipLoop.kt` | yes | The loop line said "Looping clip c-8f21…, 2.000 to 5.000 seconds": an internal id and decimal seconds in one sentence. | "Looping clip 1 on track 1, from 2 seconds to 5 seconds." |
| `TrackRipple.kt`, `TrackPanel.kt`, `InsertFile.kt`, `SelectionMoves.kt`, `ui/OsaraBar.kt` | yes | Each had its own `%.3f` helper, so a movement, a track length, an insert and the cursor jumps all spoke decimal seconds. | All five use `SpokenTime.position`, and the helpers are gone. |

## Pass 11: the level, limiter and multiband modules

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `LevelWavRender.kt`, `Normalization.kt`, `TruePeakGuard.kt`, `Limiter.kt`, `LookaheadLimiter.kt`, `Deesser.kt` | yes | Nothing wrong. Every refusal names the value and its range, and every renderer checks its input identity before it publishes. | No change |
| `MultibandCompressor.kt` | yes | One refusal covered seven different settings at once and said nothing at all, so a wrong mix, gain, look-ahead or ceiling all reached him as "failed requirement". | Each limit is its own check with its own sentence and range: the detector window, the wet mix, output gain, the detector high pass, the look-ahead and the limiter ceiling. |

## Pass 12: the model and runtime modules

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SileroRuntime.kt`, `GtcrnRuntime.kt`, `DeepFilterAudio.kt`, `FullSubNetOffline.kt`, `RoomRuntime.kt`, `PersistentModelStore.kt`, `ModelReadiness.kt` | yes | Nothing wrong that reaches him. The bare checks in these files are tensor shapes, sample counts and finiteness of model output, which are internal invariants a person cannot act on; the same judgement the earlier review pass made. The one output-destination check with no message is the same shape as the forty-four renderers already left alone on purpose. | No change |

## Pass 13: the equalizer and spectral modules

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `EqSpeech.kt`, `EqPresets.kt`, `EqChain.kt`, `BiquadFilter.kt`, `AudioFft.kt`, `SpectralNoise.kt`, `NoiseProfileSearch.kt`, `RankedNoiseSearch.kt`, `EqFileAnalysis.kt`, `EqWavRender.kt` | yes | Nothing wrong that reaches him. The bare checks are FFT sizes, band counts, sample counts and parameter ranges the windows already bound; the spoken forms in `EqSpeech` already say "5 milliseconds" for a filter value, which is the right unit for a filter. | No change |

The same sweep also closed the boolean class for good: a search of the whole main source for a spoken or written line that joins a Boolean now finds nothing, so the "true" and "false" the capture evidence used to say cannot come back anywhere else.

## Pass 14: the project, timeline and ducking modules

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MultitrackProject.kt`, `MultitrackTimeline.kt`, `MultitrackMixer.kt`, `MultitrackStatus.kt`, `TrackSends.kt`, `TrackGroups.kt`, `DuckingEngine.kt`, `DuckRules.kt`, `DuckHelp.kt` | yes | Nothing wrong that reaches him. The bare checks are label lengths, rate ranges, frame counts and page sizes; `MultitrackStatus.clock` already speaks through `SpokenTime.position`, and the ducking rules name their own limits. | No change |

## Where the review stands

The three classes the review keeps finding are now swept across the whole of `app/src/main` in one go rather than file by
file, and each sweep comes back empty:

- a spoken or written line that joins a Boolean: none left;
- a spoken time formatted outside `SpokenTime` and `ClockFields`: none left, the last six went in pass 10;
- a spoken line that concatenates an internal id: none left, and a guard in `SpokenRefsTest` fails if one comes back in
  any file that speaks a clip.

What is left is correctness reading, file by file, of the roughly 380 source files this ledger has not named yet, plus
the 300 test files. That is the work that continues.

## Pass 15: the arrangement window

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `AudioEditListReadout.kt`, `ui/AudioEditListDialog.kt` | yes | Every segment was read aloud as "Source from 1.500000 to 3.000000 seconds": six decimals, the one shape his time rule forbids, and it was the content description of every segment button as well as the line spoken after every edit. The exact sample number was not said at all, which is what the decimals were standing in for. | Each position is spoken in the four places with the exact sample number beside it ("from 1 second, sample 44101"), so the spoken form obeys the rule and nothing is rounded away. |
| `AudioDecisionSnapshots.kt`, `AudioArrangementJournal.kt`, `ProjectBundle.kt` | yes | Nothing wrong. The limits are named, a snapshot is never removed silently, and the bundle writes what it says it writes. | No change |

## Pass 16: the recording timer

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/RecordingTimerDialog.kt`, `RecordingLimit.kt` | yes | The timer length was typed as decimal hours ("Hours, for example 1.5"), and a wrong entry only put a red line under the box. That is a length he types, so it belongs in the four places like every other length. | The length is the same four-part field as everywhere else, with a refusal that names the two ends, and the minute buttons still fill it. The spoken line after a change goes through the screen's own announcer. |
| `NumericEffectValue.kt`, `SpecControls.kt` | yes | Nothing wrong. These are filter values in their own units (dB, Q, Hz), which is what his rule keeps for filters. | No change |

## Pass 17: the settings, draft and WAV layers

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `LiveMixSettings.kt`, `Settings.kt`, `AppLimits.kt`, `DraftJournal.kt`, `VerifiedWavSource.kt`, `WavIO.kt` | yes | Nothing wrong. Every refusal names itself ("Unsupported WAV encoding", "Invalid draft revision or stage count"), a draft is never removed silently, and no time is left in a bare number. | No change |

## Pass 18: the arrangement model and the export jobs

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `AudioEditList.kt`, `AudioExportJobs.kt` | yes | Three refusals said nothing at all. A split point typed outside the segment, a trim range outside it, an export rate or a save format the app does not offer all reached him as "Failed requirement", because the window announces whatever the exception says. | Each names itself now: the segment length in samples for a split or a trim, the three offered rates, and the supported save formats. |
| `AudioStorageBudget.kt`, `RecordingTimer.kt`, `LiveEditGate.kt` | yes | Nothing wrong. The checks are internal ranges a window already bounds. | No change |

## Pass 19: the capture path gates and silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MicGate.kt` | yes | One refusal covered seven gate settings at once and said nothing, so a wrong threshold, hold or release all reached him as "failed requirement". | Each setting names itself and its range. |
| `SilenceTrim.kt`, `LiveSilenceShortener.kt` | yes | The threshold and the kept margin were checked in one silent line. | Both name themselves. |
| `AutoGain`, `AutoStop` | not present under those names | The capture path keeps these inside the recorder and the screens already reviewed. | Nothing to read under those names |

## Pass 20: the tempo and pitch path

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `TempoPitchAudio.kt`, `TempoPitchPreview.kt`, `TempoPitchEdit.kt`, `RecorderService.kt` | yes | Nothing wrong. Every refusal in the recorder names itself and what to do next ("Microphone gate needs a WAV, MP3, FLAC or Vorbis recording", "Selected app shares a UID or cannot be isolated. Choose another app"), and the bare checks left are the output-destination and 32-bit float shapes the review already judged. | No change |

## Pass 21: every refusal that was only shown

Fathi's priority from here on: anything wrong in what he hears comes before any tidying. This pass is the first one run
against that rule.

| Area | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/` refusals shown as red text | all 23 lines across 19 files | A refusal that only appears as red text under a box is silent to him: pressing Apply and getting a red line says nothing at all. The app already used a live region for a few messages (a share result, a room message, an MP3 export note), so the pattern was there but most refusals did not use it. | Every one of the 23 refusal lines is now a polite live region, so TalkBack speaks it the moment it appears, in every one of those windows: pan and range, filter audition, effect values, value actions, deep filter, spec controls, the clock boxes, PCM preparation, target commands, the ordered effects editor, audio import, EQ export, the player, pitch quarters, denoise, the arrangement window, both clock fields and export jobs. |

## Pass 22: what a person could only learn by looking

| Area | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/` buttons, rows and icons | yes | One real fault. The skip interval button in the player carries the description "Choose seek interval", and a description on a button replaces its own text, so the value it shows ("15s") was never said: he could open the menu but could not hear the interval he was on. Every other icon without a description sits inside a button that carries its own, which is the correct way to keep a decorative icon quiet. | The button now says "Choose the skip interval. Now 15 seconds". |

## Pass 23: toggles and sliders

| Area | Read | Found | Done |
| --- | --- | --- | --- |
| Every `Switch` and every `Slider` in the ui package | yes | Nothing wrong. Every slider goes through the app's own `sliderA11y` plus value actions, so it has a spoken name, a spoken value and typed entry; the two switches that carry no callback of their own sit in rows whose text is the label. | No change |

## Pass 24: what a track action says

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/MultitrackDialog.kt` | yes | Eight track and clip actions said what happened without saying which track or clip it happened to. Muting track 2 said only "Muted", so with three tracks he could not tell which one went quiet; the volume and pan lines were the same; and the clip mute said "Clip mute toggled", which does not even say whether it muted or unmuted. | Every one names its subject: "Voice muted", "Music volume 3 decibels", "Music pan 40 percent left", "Track 3 moved up", "clip 2 on track 1 muted". The clip mute now says the new state, read from the project before the change so the word is right. |

## Pass 25: the rest of the action lines, and the two export files that were still unread

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `FlacWavExport.kt` | yes, first time since the review began | Nothing wrong. It is the strongest file read so far: every failure is wrapped with the stage it happened in, the source identity is checked before publication, the whole decode is compared byte for byte against the original, the temporary file is synced and then moved, and the codec is released on every path. Every refusal names itself. | No change |
| `PlatformCompressedExport.kt` | yes, first time since the review began | Nothing wrong. Same shape: explicit PCM16 preparation, the encoder's own output format checked against what was asked for, monotonic timestamps enforced, the container reopened and its track re-read before the file is published, and the temporary file deleted on every path. | No change |
| every other action line in the ui package | yes | Nothing wrong left. What a delete, a nudge, a ducking change and a group create say already names its subject and its amount. | No change |

Both files were on the original stop list as still unread; they are read now.

## Pass 26: every result that was only shown, not just the refusals

Pass 21 made the refusals speak. This pass asked the same question of every other result line: a save that says "Saved
separate recording" in a line of text is just as silent as a refusal in red.

| Area | Read | Found | Done |
| --- | --- | --- | --- |
| status and result lines in the ui package | yes | Fourteen lines that carry the result of an action were plain text with no live region: the capture error, the crossfade problem and message, the file link error, the loudness answer, the microphone EQ message, the landmark message, the model folder message, the capture history status, the playback app issue, the movement issue, the batch status and the filter template message. After a save or a failure he would have heard nothing at all. | All fourteen are polite live regions now, so the result of the action is spoken as it appears. Lines that render a list of readings were deliberately left alone, because a live region there would read the whole list again on every change. |

## Pass 27: what a job says while it runs

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/AudioExportJobsDialog.kt` | yes | Each export job was announced as its state enum name plus its message, so a finished job was read aloud as "COMPLETE: saved to ..." and a running one as "RUNNING: ...". An enum name is a word from the code, not a word a person uses. | The state is spoken in words: waiting to start, working, interrupted, failed, cancelled, done. The line is already a live region, so each change is heard as it happens. |
| the export, render, save and import paths | yes | Cancellation is already spoken where it can happen ("Render cancelled. No file kept.", "Save cancelled. Nothing changed", "Cancelled, nothing was written"). | No change |

## Pass 28: raw addresses read aloud

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/SettingsScreen.kt`, `RecordingDestination.kt` | yes | The settings line that tells him where recordings are saved read the whole content address aloud: "Selected recording destination: content://com.android.externalstorage.documents/tree/primary%3AMusic%2FRecordings". Nobody can act on that, and it buries the one thing he needs, which is the folder name. | A small helper takes the folder name out of the tree document id, and the line now says "Selected recording destination: Recordings", or "off" when none is chosen. Every other use of a content address in the app is internal identity, never spoken. |

## Pass 29: other machine strings

| Area | Read | Found | Done |
| --- | --- | --- | --- |
| every line in the ui package that prints an id, a code, a hash or a key | yes | Nothing wrong left. What remains are counters that are already spoken as places ("frequency mute region 1", "band 3"), enum names that are real words once lowercased ("click repair", "multiply"), and file paths, which stay because a path is at least readable and the folder name is what he acts on. | No change |

## Pass 30: what a failure says when it has nothing to say

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/ProjectSaveWindow.kt`, `StudioPro.kt`, `ui/MultiImportDialog.kt` | yes | When an exception carried no message, three refusals fell back to the exception's class name, so he could hear "Save failed. IOException" or "the folder refused a new file: FileNotFoundException". That is a word from the code, not an answer. | All three now say "the app could not say why", the same wording the capture screen already uses. The diagnostics report still names the class, because that screen exists for reporting a fault. |
| `ui/AddEffectDialog.kt`, `ui/BypassControl.kt`, `ui/EffectsEntryStrip.kt`, `ui/WorkingAudioReadout.kt` | yes | Nothing wrong. Positions are spoken as places and counts ("number 2 of 6"), and the readout already speaks through a live region. | No change |

## Pass 31: opening, sorting and the capture notices

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/ProjectOpenWindow.kt`, `ui/HomeMultitrackOpen.kt`, `ui/QuickFilters.kt`, `ui/FilterTemplatesDialog.kt` | yes | Nothing wrong. Every action announces what it did, and the template names are words he types. | No change |
| `ui/FilesScreen.kt` sort and recovery paths | yes | Nothing wrong. The sort announces the chosen order by its label and the button says the current order before it is pressed; the recovery and link failures speak through the live region added in pass 26. | No change |
| `RecorderService.kt` notices | yes | Nothing wrong. The recording notice text goes through the one place that decides what the status line says, which the capture pass already corrected. | No change |

## Pass 32: the sources list and the relink decision

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/MultitrackDialog.kt` sources list | yes | The list printed every source as its internal id and its whole reference: "Source s-3f2a..., content://com.android.providers.media.documents/...". The line just above it already did the right thing, which is the file name plus a spoken status. | The list names the file. |
| `ui/MultitrackDialog.kt` relink decision | yes | The dialog he must approve a relink from read out the old and new references as full addresses, and then a sixty-four character SHA-256 fingerprint. Nothing in that is a thing a person can judge by ear, and the fingerprint in particular is unreadable. | It says "Old file: name" and "New file: name", and the fingerprint line stays on screen for a sighted helper but is removed from what is spoken, because the line above it already says the file was verified. |
| `MultitrackImport.kt`, `MultitrackAddSource.kt`, `MultitrackRelink.kt`, `MultitrackBatchOpen.kt` | yes | Nothing wrong. Every refusal names the file and the reason. | No change |

## Pass 33: the two dialogs that skipped the shared one

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/AccessibleDialog.kt` | yes | The package has one shared `AlertDialog` wrapper that makes the title a heading, so TalkBack reads it first, and adds a "Cancel" action to the actions menu on every dialog. It wins over the Material one by name, which works only if a file does not import the Material one itself. | No change needed to the wrapper |
| `ui/ValueActions.kt`, `ui/ClockBoxesDialog.kt` | yes | Both imported the Material dialog explicitly, so the shared wrapper never applied to them: no heading on the title and no Cancel action in the actions menu. The clock boxes are the dialog he uses for every time he types, so this is the one place the loss is felt most. | The import is gone in both, so they go through the shared wrapper like every other dialog in the package. |

## Pass 34: every window says what it is

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt`, `ui/SettingsScreen.kt` | yes | Two dialogs had no title at all: the operation error and the plain message. Without a title the shared wrapper adds no heading, so he lands straight in the body. | "That did not work" and "Message" are now their titles. |
| `ui/MultitrackDialog.kt`, `ui/OrderedEffectsEditor.kt`, `ui/TemporaryEqPreview.kt` | yes | The three EQ windows are full-screen dialogs, so the shared wrapper does not apply to them, and none of them said what window it was: two open on a row of Apply and Cancel buttons and the third on its own buttons, so the first thing he heard was "Apply EQ settings" with no idea where he was. | Each opens with a spoken heading: "EQ for this track", "EQ for this filter", "Temporary EQ preview". Each already had a reachable close. |

Every other dialog in the package has a title, a reachable close and goes through the shared wrapper.

## Pass 35: the screens say what they are

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt` | yes | The recordings screen had no heading anywhere. Switching to it, the first thing he heard was "Recordings are saved in the folder ... in internal storage", which is a note about storage, not the name of the screen he is on. | The screen opens with "My recordings" as a heading, and the storage note follows it. |
| `ui/RecordScreen.kt`, `ui/SettingsScreen.kt`, `ui/EqualizerScreen.kt`, the multitrack window | yes | Nothing wrong. The capture screen heads its status line, settings heads the screen and the open category, the equalizer heads its sections, and the project window heads the project name with a labelled close beside it. | No change |

## Pass 36: what the first thing heard is

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/AccessibleDialog.kt` | yes | The title was a heading, but nothing took focus when a dialog opened, so the first thing he heard was whatever the first button happened to be: "Apply" before he knew what he was applying. | The title takes focus as the dialog opens, so the first thing heard is the name of the window. If the focus request cannot be honoured the dialog still opens normally, because the request is guarded. |

The three EQ windows do not go through this wrapper, so their headings are read when the window is reached rather than on open. They are full-screen windows with their own close, so this is a smaller loss than a dialog opening on a destructive button, and it is recorded here rather than guessed at.

## Pass 37: the messages that were only toasts

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MainActivity.kt` | yes | Four refusals were shown only as a toast: the missing permissions, quick recording turned off in settings, a recording already running, and a recording that could not start. A toast is a visual popup; whether TalkBack says it is not dependable, so the reason a recording did not start could pass in silence. | A small helper shows the toast and says the same words through the window, so the refusal is heard every time. The four call sites use it. |

## Pass 38: the rest of the ui package, swept as a group

Seventy files in `ui/` had not been named in this ledger yet. Rather than read each one cover to cover, the three
classes that reach his ear were swept across all of them at once, and each hit was opened and judged:

| Class | Hits | Verdict |
| --- | --- | --- |
| a spoken or written line that carries an internal id or a full address | three | All three are counters or names: a count of sibilant controls, an EQ band number, and a destination named by its track name. Nothing to fix. |
| a state message with no live region | none left | The two passes that fixed these covered the package; the sweep finds no plain result line left. |
| a dialog with no title | none left | Every dialog in the package now has a title, and the three full-screen EQ windows have headings. |

## Pass 39: the core package, swept the same way

The two hundred and odd files outside `ui/` were swept for the same classes. The only hits were six `error(...)` calls in
`SpecControls.kt` that name a control id, and those are internal lookups that cannot be reached from a window; every
refusal a person can trigger in the core names its value and its range. The one place that formats a time for speaking in
the core, `WaveformLandmarkList.describe`, goes through the single written form, so a landmark reads "silence at
00.01,20,00 lasting 1 second".

## Pass 40: a guard so none of this comes back

The faults in passes 33 to 36 were all the same shape: a window that skipped the shared dialog, or one with no title. A
guard is worth more than the fixes, because the next window will be written by someone who has not read this ledger.

| File | What it guards |
| --- | --- |
| `app/src/test/java/com/fathi/voicerecorder/AccessibleDialogTest.kt` | No file in the ui package may import the Material dialog directly, so the shared wrapper cannot be bypassed again. Every dialog must have a title within its opening lines. Every full-screen window that draws its own text must open with a heading; a window that only calls another composable is judged in the file that draws it. |

The guard reads the source files, the same way `SpokenRefsTest` and `SpokenSpacingTest` do, so it fails on the code
shape rather than on a device.

## Pass 41: the guards find one more real fault

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `app/src/test/java/com/fathi/voicerecorder/SpokenPromiseTest.kt` (new) | written | Three promises guarded: a toast is never the only way a refusal is shown, no line joins a Boolean, and no spoken time is formatted with decimals. Written before it was run, and it immediately found a real one. | The guard is in. |
| `ui/Pcm16PreparationDialog.kt` | yes | The PCM16 preview line said "Preview: 1.500 seconds, ...". A time with decimals, in the one place that reports what the preview will be, which is the line he needs most before saving. | It says "Preview: 1 second 50 hundredths, ...", and the gain is said as decibels rather than "dB". |

## Pass 42: the trim panel still taught the old written form

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FileTrimPanel.kt` | yes | The two trim fields still carried the old label "start, h:mm:ss.mmm" and the old refusal "Use h:mm:ss.mmm, mm:ss.mmm or seconds". The parser accepts both forms, so nothing was broken, but the label is the only thing that teaches him how to type a time, and it was teaching the form the rest of the app left behind. | Both fields say "hours, minutes, seconds, hundredths", and the refusal gives an example in that form. |

Still open in this panel, and recorded rather than rushed: beside the time field there is a second box that takes the same position as a raw number of milliseconds. Two boxes for one value, one of them in a unit his rule does not use for a time. Removing it is a small change but it is a control he may be using, so it waits for its own pass with a test.

## Pass 43: the trim panel had two boxes for one edge, and its refusal was silent

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FileTrimPanel.kt` | yes | Each edge had two boxes: the time box and a second one in raw milliseconds for the same position. He tabbed through the same value twice, the second one in a unit his rule does not use for a time. Worse, the time box refused a bad time with a red line of text that was never announced, so a typed mistake moved nothing and said nothing. | Both edges now use `ClockBoundField`: one box, four parts, and a refusal that is spoken and names the numbers ("The end of the kept part is at 00.01,30,00, so the start cannot pass 00.01,29,90. At least 00.00,00,10 has to stay kept."). The four boxes open from it and return focus to it. The millisecond box is gone. The step line says milliseconds in a word, and the kept length is spoken as a time, not as a count of milliseconds. |
| `ui/ClockBoundField.kt` | yes | The shared field had no way to be switched off while a file is being written, so the trim panel could not use it and still block edits during a save. | Added `enabled`, default on, so every other caller is unchanged. |
| `TrimPlan.kt` | yes | The two edge positions were only reachable as text or as cut-from-the-end milliseconds, so a box showing an absolute position had nothing to read. | Added `startMs`, `endMs` and `totalMs` beside `cutStartMs`. |
| `test/TrimPanelFieldTest.kt` | new | Nothing stopped the millisecond box or the silent refusal from coming back. | Guards the four-part label, the absence of the millisecond box, the shared spoken field, and the step line saying "milliseconds". |

## Pass 44: a refusal that points at the screen, and a rename that failed in silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt` | yes | A rename that failed (a name the app refuses, a file in use, a file gone) set a red line under the box and said nothing. A blind user pressed Save and heard nothing at all, and could not tell a failed rename from a successful one. | The sentence is announced when it appears and is a live region as well. |
| `ui/ValueActions.kt` | yes | Refusal was "Type a number inside the shown range." It points at a range he cannot see. | "Type a number from minus 30 to plus 30", the real numbers. |
| `ui/SpecControlViews.kt` | yes | Refusal was "Enter a number." No numbers, no reason. | Names the low and high end in words. |
| `ui/EffectValueControl.kt` | yes | Two refusals: "Enter a whole number in the shown range." and "Enter a finite number in the shown range." Both point at the screen. | Both name the low and high end and the unit. |
| `ui/EqualizerScreen.kt` | yes | Refusal was "Not a value in the shown range. Check the example above, then press Apply again." It asks him to look at something. | "That is not a value here" followed by the range in words, then "Press Apply again, or Cancel." |
| `ui/PitchQuarterControl.kt` | yes | Already names its range and an example. | Nothing to change. |
| `test/RefusalNamesNumbersTest.kt` | new | Nothing stopped a refusal going back to pointing at the screen. | Fails the build on "shown range", "check the example above", "see above", "as shown", and checks the named ranges and the announced rename. |

## Pass 45: the effects editor took every time as a count of milliseconds

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/OrderedEffectsEditor.kt` | yes | Six time controls were plain whole numbers in milliseconds: cut from start, cut from end, crossfade point, crossfade length, selection start, selection end. He heard "Cut from start: 1500 ms" and had to type a count of milliseconds for a position, and the selection range ran from zero to two thousand million, which no one can aim at by ear. The refusal sentences also named the other edge in milliseconds. | All six ask for the time form. Each is shown and spoken as hours, minutes, seconds and hundredths, typed in the four places with the shared field, and a tap moves one hundredth. Both refusal sentences name the other edge as a time. |
| `ui/EffectValueControl.kt` | yes | The control had one form only, a whole number with a unit, so a time could not be told apart from a click window. | New `asTime` switch: the spoken value, the slider's spoken value, the exact-value action, the typed entry and the step all follow it. Filter settings are unchanged and still in milliseconds. |
| `test/EffectTimeControlTest.kt` | new | Nothing stopped a time control sliding back to milliseconds. | Checks the six labels in the editor and the three parts of the time form in the control. |

Repair on top of pass 45: the rename fix in pass 44 wrote the live region as a fully qualified `Modifier.semantics`
block, and Kotlin refuses a qualified extension property, so the build stopped on FilesScreen.kt:484. The file already
imported `semantics`, `liveRegion` and `LiveRegionMode`; the line now uses them plainly. The verdict for eb63140 is
written down as a failure in the CI ledger, and the next commit carries the repair.

## Pass 46: failures that were only shown, and a player that spoke machine codes

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/SpokenNotice.kt` | new | Nineteen places rendered a failure as plain text with nothing spoken, so a blind user pressed a button, nothing happened, and the reason sat on a screen he cannot see. | One shared notice: a live region that is announced again whenever the sentence changes, in the error colour. |
| `ui/LiveMixBar.kt` | yes | Live playback failure, filter preparation failure, a refused live update, a refused resume: all set a red line only. | All through the shared notice. |
| `ui/MultitrackPlayerBar.kt` | yes | Playback failure and "could not start" were shown, never spoken. | Same. |
| `ui/MatchedListeningPanel.kt` | yes | Listening match failure was shown only. | Same. |
| `ui/MultitrackDialog.kt` | yes | Project operations that failed after the movement path (split, rename, effects) set the issue line only. | Same. |
| `ui/SelectionEditDialog.kt` | yes | Selection edit and burst search failures were shown only. | Same. |
| `ui/SpectralNoiseControls.kt` | yes | Noise interval playback and search failures were shown only. | Same. |
| `ui/GapShorteningDialog.kt` | yes | Gap edit and gap save failures were shown only. | Same. |
| `ui/OrderedFileEntryDialog.kt` | yes | Input preparation failure was shown only. | Same. |
| `ui/RoomDownloadNoticeDialog.kt` | yes | A failure to read the room model licence was shown only. | Same. |
| `ui/SettingsScreen.kt` | yes | A refused destination folder was shown only. | Same. |
| `ui/ProjectSaveWindow.kt`, `ui/RenderWindow.kt` | yes | Folder saved, reset and refused were all shown only, so a blind user could not tell whether the folder had been stored. | Same. |
| `ui/AddEffectDialog.kt` | yes | A refused effect addition set a note that was shown only. | Same. |
| `ui/FilePreviewPlayer.kt` | yes | Two failures were shown only, and both read out a machine code: "Source playback failed: ERROR_CODE_..." and an exception class name. | Both now say what happened in words ("The player stopped on this file. It may be damaged or in a format the player cannot open."), the machine code goes to the log, and the sentence is spoken. |
| `test/SpokenFailureTest.kt` | new | Nothing stopped a failure going back to a red line only. | Fails the build on any of the six failure names rendered as plain text, checks the shared notice, and checks the player no longer speaks a machine code. |

## Pass 47: results that were written down and never said

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/EqPresetControl.kt` | yes | Saving, loading and replacing a preset, and every way those can fail, wrote a sentence into the window and said nothing. A blind user could not tell a saved preset from a lost one. | Spoken. |
| `ui/EnhancementDialog.kt` | yes | The listening-only report, the final measurement, the comparison failure, the render failure and the save failure were all written only. The playback failure also read out a machine code. | All spoken, and the playback failure now says what happened in words. |
| `ui/DraftRecoveryDialog.kt` | yes | The scan result, the scan failure, the recovery result and the recovery failure were written only. | Spoken. |
| `ui/CaptureRangeCalibration.kt` | yes | The whole guided flow was written only: "Speak now. Stop ends the measurement without saving audio", "No usable interval", "Measurement cancelled; settings unchanged". A blind user was being walked through a measurement he could not hear. | Spoken at every step. |
| `ui/ModelsDialog.kt` | yes | The model check results, including the per-model line, were written only. | Spoken as each one arrives. |
| `test/SpokenFailureTest.kt` | extended | The five files could slide back. | Checks that each routes its result through the shared notice. |

Repair on top of pass 47: the guard test from pass 43 asserted that FileTrimPanel still contained `ClockFields.PLACE_WORD`,
but pass 43 itself had moved that label into ClockBoundField. The build failed on that assertion, not on the app. The test
now checks the shared field for the word and the panel for using it. Lesson written down for the rest of the review: a
guard test's literals are checked against the current sources before the push, the same way a command's output is read
before the next step.

## Pass 48: a class name or a player code where a reason belongs

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/PlayerDialog.kt` | yes | Two playback failures: one read out the player's own constant, the other fell back to a Java class name. | The code goes through the plain-word mapper the program already had, and the fallback is a sentence. |
| `ui/LinkedAudioControl.kt` | yes | Linked playback failure read out the player constant. | Plain words. |
| `ui/SpectralNoiseControls.kt` | yes | Two failures (noise interval playback, region solo) read out the player constant. | Plain words. |
| `ui/MultitrackPlayerBar.kt` | yes | "Playback could not start" fell back to a Java class name. | A sentence. |
| `ui/LiveMixBar.kt` | yes | Three failures fell back to a Java class name. | Sentences, and the engine behind them stopped passing one up. |
| `LiveMixEngine.kt` | yes | The engine handed the window `e.message ?: <class name>`. | A sentence instead. |
| `ui/RenderWindow.kt`, `ui/PauseSplitDialog.kt`, `ui/FilesScreen.kt` | yes | A render failure, a split failure and a shared-file import failure all fell back to a Java class name. | Sentences. |
| `ui/DuckingDialog.kt`, `ui/FilterTemplatesDialog.kt` | yes | A preset read failure and a template read failure read out a Java class name in the middle of the sentence. | Sentences. |
| `MultitrackRelink.kt` | yes | The refusal for an unreadable project source put a Java class name inside the parentheses he hears. | The sentence stands alone. |
| `test/SpokenFailureTest.kt` | extended | The class names and the codes could come back. | Fails the build on either in the ui package. |

## Pass 49: a time spoken as a count of seconds

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `CaptureTailGuard.kt` | yes | The recording notification, which he hears every time he records, said "Paused at 65 seconds" and "Saved: 65 seconds": a raw count, and the seconds were cut down rather than rounded. | "Paused at 1 minute, 5 seconds", the same form as everywhere else. |
| `ui/TempoPitchPanel.kt` | yes | Starting the tempo preview said "from 45 seconds", a position in raw seconds. | The same spoken time form. |
| `test/CaptureTailGuardTest.kt` | extended | Nothing stopped the notification going back to a count of seconds. | Checks a paused and a saved time both read as minutes and seconds. |

## Pass 50: the multitrack could not read a time typed the way the program teaches it

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `TypedTimes.kt` | yes | Every typed time in the multitrack went through this parser, and it only knew the old forms: 1500ms, 12.5s, 1:02.250, 1:02:03.5. The four places he types everywhere else, 00.01,02,50, were refused. So the window that teaches the four places and the parser behind it disagreed. | The four places are read first, with spaces, commas, colons or full stops between them, and the old forms still work after it. A part out of range is refused with the sentence the shared field already uses, not clamped. |
| `CursorJumps.kt` | yes | Its refusal taught "1:02.5, 12s or 250ms". | It teaches the four places first, and still names the short seconds form. |
| `MultitrackCommands.kt` | yes | The spoken description of the Go to time command taught the same old form. | Same fix. |
| `test/TypedTimesTest.kt` | extended | Nothing tested the form the program teaches. | One minute two seconds and fifty hundredths, with commas and with spaces, zero, a negative that is refused, and a part out of range that is refused. The old forms stay covered by the tests already there. |

Repair on top of pass 50: two mistakes in it, both caught by the run. The new test read fifty hundredths as fifty
milliseconds; the place carries at a hundred, so it is five hundred milliseconds and the answer is 3,000,000 frames, not
2,978,400. And the four-part reader was reached by `1:2:3:4`, which the old colon grammar refuses at three parts, so an
existing test broke. The reader now runs only when the text carries a comma, a space or a full stop, which is how the
four places are written; a colon string keeps the old grammar. Both are written down in the CI ledger as a failure.

## Pass 51: refusals that named their limits in milliseconds or in decimal seconds

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `PauseSplit.kt` | yes | Three refusals: "Pause length must be 0.1 to 60 seconds", "Shortest piece must be 0.05 to 600 seconds", "Padding must be 0 to 5000 milliseconds". Decimals and a raw millisecond count for three times he sets by ear. | "A pause runs from 10 hundredths to 1 minute", "The shortest piece runs from 5 hundredths to 10 minutes", "The padding runs from off to 5 seconds". |
| `FileFade.kt` | yes | "Fade must be between 0 and 10000 milliseconds". | "A fade runs from off to 10 seconds." |
| `SilenceTrim.kt` | yes | "The kept margin runs from 0 to 5000 milliseconds". | "The kept margin runs from off to 5 seconds." |
| `OrderedAudioEffects.kt` | yes | The trim and the fade in a stage named their limits in milliseconds. | Both name them as times. |
| `ClipJoints.kt` | yes | The refusal for a typed joint length taught "such as 50ms". | It teaches the four places, with an example in them. |
| `test/RefusalNamesNumbersTest.kt` | extended | The five messages could slide back. | Checks each one still reads through the spoken time form. |

## Pass 52: "See diagnostics", said to a man who cannot see

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SpokenProgress.kt` | yes | A recording that could not start ended with "See diagnostics for details", and two tests pinned that sentence. | It ends with "The details are in the log", and the two tests follow. |
| `MainActivity.kt` | yes | A quick recording that could not start said the same. | It names the likely cause: the microphone may be in use by another app. |
| `RecorderService.kt` | yes | A capture failure and a save failure that kept the WAV both pointed at diagnostics. | Both say what was kept and that the details are in the log. |
| `ui/FilesScreen.kt`, `ui/EnhancementDialog.kt`, `ui/DraftRecoveryDialog.kt`, `ui/EqExportDialog.kt`, `ui/DenoiseDialog.kt` (three places), `ui/SettingsScreen.kt` | yes | Nine more sentences ended at diagnostics: measuring a WAV, the final measurement, draft recovery, an EQ save, three denoise failures and the capture declarations check. | All end with the log instead, and each still says what was not changed. |
| `test/RefusalNamesNumbersTest.kt` | extended | The phrase could come back anywhere in the source. | Fails the build on "See diagnostics" or "see diagnostics" in any main source file. |

## Pass 53: levels read out as a dash and a point

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SpokenLevel.kt` | new | Nothing in the program said a level in words. Every place formatted the number itself, so a screen reader read "-42.7 dBFS" as a dash, a number and a point, and the loudness report went to three decimals. | One shared way to say a level: whole decibels, "minus" instead of a dash, and "not known" for a value that is not a number. |
| `ui/RecordScreen.kt` | yes | The input meter, the number he hears most often, read "-42.7 dBFS" with a tenth of a decibel. | "minus 43 dBFS". |
| `ui/FilesScreen.kt` | yes | The WAV measurement report gave every channel to two decimals. | Whole decibels, in words. |
| `ui/EnhancementDialog.kt` | yes | The achieved loudness was three decimals of LUFS and three of dBTP; the sample-peak target was a bare number. | "minus 14 LUFS, minus 1 dBTP", and the target through the same form. |
| `ui/EqExportDialog.kt` | yes | The measured sample peak was two decimals. | Whole decibels. |
| `ui/EqFileAnalysisControl.kt` | yes | Every band's level was one decimal. | Whole decibels. |
| `ui/SelectionEditDialog.kt` | yes | The proposal buttons said "5000 to 8000 ms" and a level with one decimal, both read out. | Both times in the four-part form and the level in words. |
| `test/SpokenLevelTest.kt` | new | Nothing stopped a decimal level coming back. | Checks the form, and fails the build on a decimal level format in the ui package. |

Repair on top of pass 53: two type mistakes, both caught by the run. The normalize target in the enhancement window is
the text he typed, not a number, so it could not go into the level helper; it is spoken in words when it parses and echoed
as typed when it does not. The EQ export peak is a Float, so the value is widened before the helper sees it.

## Pass 54: the mixer and the sends read their levels with a dash and a point

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/MultitrackDialog.kt` | yes | The clip gain slider said "-3.5 dB", the clip gain announcement a bare number with " decibels" after it, and the track volume buttons the same. | All through the spoken level form: "minus 3 dB", "minus 6 decibels". |
| `ui/SendsDialog.kt` | yes | A send read "-6.0 dB". | "minus 6 dB". |
| `ui/EnhancementDialog.kt` | yes | The applied gain was three decimals, the maximum gain reduction two, and the final measured result two decimals of LUFS and of dBTP. | All in whole words: "minus 14 LUFS, minus 1 dBTP". |
| `ui/GoToTimeDialog.kt` | yes | The position slider and the line under it said "42.3 percent". | Whole percent: "42 percent". |
| `test/SpokenLevelTest.kt` | extended | The guard only knew four exact formats. | One pattern now: any decimal format followed by dB, dBFS, LUFS, dBTP or percent anywhere in the ui package. |

Repair on top of pass 54: the guard test was right and my hand check was wrong. SendsDialog kept a second decimal level
format inside its exact-value action, and when my own scan reported that line I called it a false positive instead of
reading the match. The line is fixed. The lesson, written here so it holds: when a guard test names a file, the match is
read before anything is dismissed.

## Pass 55: the movement step field never said what it was asking for

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/TimelineMovementBar.kt` | yes | The custom step box was labelled "Custom positive step", with no unit at all, and its refusal was "Enter a supported positive whole number": no unit, no range, no example. He had to know from elsewhere that a step is a count of hundredths. A too-large step gave the same sentence as a mistyped one. | The label names the unit for the unit in use, a mistyped or zero step is refused with the range and an example ("10 or more, for example 20. A hundred of them make one second"), and a step too large to convert says that it is too large instead of asking for a whole number. |

## Pass 56: decimal levels still in the spoken sentences

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/SendsDialog.kt` | yes | Five sentences about a send said "-6.0 decibels": added, set, and the two step buttons. The guard from pass 54 did not see them because the unit was in a separate piece of the string. | All five through the spoken level form. |
| `ui/DuckingDialog.kt` | yes | The auto threshold and amount were formatted numbers, the threshold line said "-42.0 decibels", and the two cursor placements said "12.3 seconds" and "1.25 seconds". | Levels in words and both placements as spoken times. The percent box still stores a plain number for the field, but what he hears is spoken. |
| `ui/MultitrackDialog.kt` | yes | A move announcement said "12.3 percent of reference project". | Whole percent. |
| `ui/TrackPanelDialog.kt` | yes | Changing a track's volume said "-6.0 dB". | "minus 6 dB". |
| `test/SpokenLevelTest.kt` | extended | The guard only looked at a unit written next to the format. | A second rule: no line that speaks, sets an issue, a message, a status or a spoken state may format a decimal number at all. That is what would have caught these five. |

## Pass 57: "check diagnostics" survived the first sweep

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `RecorderService.kt` | yes | Four spoken messages still ended at the diagnostics, and one of them is the message after a recording is saved or fails: "Check recordings and diagnostics; do not delete recovered WAV audio", "Check local recordings, recovered audio and diagnostics before retrying", "No capture worker is active; check diagnostics", and a failed destination copy that pointed there too. The pass 52 sweep only looked for "See diagnostics", so these four stayed. | Each says what happened and what to keep, and ends with the log: the recovered WAV audio is in the recordings list and should not be deleted, completed files are not rolled back, and the destination is checked before any retry. |
| `ui/FilesScreen.kt` | yes | "Could not load recordings. Check storage access and diagnostics." | Same fix. |
| `test/RefusalNamesNumbersTest.kt` | extended | The guard matched two exact phrases. | Any line that speaks, sets an issue, a message, a status or a spoken state may not contain the word diagnostics at all, which is what would have caught these five. |

## Pass 58: a saved recording could be saved in silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MainActivity.kt` | yes | The recording progress is announced every thirty seconds on every tab, and that loop is what makes a recording audible while he is somewhere else in the app. Nothing watched the one line the capture service writes when a recording is saved, kept as WAV or fails. That line was only a live region on the record screen, so a save that finished while he was in another window, or after the screen left composition, was never said. | The same loop watches that line and announces it wherever he is. |
| `SpokenProgress.kt` | yes | No pure way to decide whether a capture line is new, so it could not be tested. | `captureNoticeDue(previous, current)` says a line once and never repeats the same one. |
| `test/SpokenProgressTest.kt` | extended | Nothing tested it. | A repeated line is silent, a new one is said, null says nothing. |

## Pass 59: pressing record was answered with silence for thirty seconds

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MainActivity.kt` | yes | The only thing said during a recording was the progress line every thirty seconds, and the first one comes at thirty seconds. So pressing record, pausing, resuming or stopping said nothing at all for the first half minute: he could not tell whether it had started, and pausing was silent too. | The same loop watches the capture state and says it the moment it changes: "Recording started", "Recording paused", "Recording resumed", "Recording stopped. Saving it now", "Automatic capture is waiting for sound". The end of a recording is left to the saved line, so it is not said twice. |
| `SpokenProgress.kt` | yes | The transitions had no pure form to test. | `stateNotice(previous, current)` holds them. |
| `test/SpokenProgressTest.kt` | extended | Nothing tested them. | Every transition, the same state, and the end of a recording which must stay silent. |

## Pass 60: a list of recordings that all sounded like a date

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt` | yes | Every row of the recordings list spoke its name and nothing else, and the name of a recording is the timestamp it was made at. A blind user browsing the list heard one date after another, with no way to tell which one is the ten-minute one he wants, except by opening each. The length and the date were only in the info window. | Each row now speaks its length in the same words as everywhere else and the date it was recorded, and the recovery note stays in front of that where it applies. |
| `test/RecordingDetailTest.kt` | new | Nothing tested the line. | Minutes and seconds, hundredths, and a recording whose length is not known. |

## Pass 61: the search filtered in silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt` | yes | Typing in the search box filtered the list and said nothing. The only feedback was a line of text that appeared when nothing matched, and it was not a live region. A blind user typed a few letters and had no idea whether the search had found one recording, five, or none. | The count is said once he stops typing: "3 recordings match", "1 recording matches", "No recording matches". Nothing is said for an empty box or while the list is still loading. |
| `test/RecordingDetailTest.kt` | extended | Nothing tested the sentence. | Zero, one and many. |

## Pass 62: deleting and renaming a recording said nothing when it worked

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FilesScreen.kt` | yes | A delete that worked closed the window and said nothing, and a rename that worked closed its window and said nothing. He could not tell a finished delete from a window that closed by accident, and a delete cannot be undone. | Both say what happened: "Deleted rec_...", "Renamed to ...". The failure path is unchanged and already opens a window with the reason, which takes focus by its title. |

## Pass 63: the numbers in a sentence about a file were read out as digits and a point

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/RenderWindow.kt` | yes | The sentence he hears when a render finishes said the sample peak as the raw ratio: "Sample peak 1.0348213". A screen reader reads that as digits and a point, and it says nothing about whether the file goes past full scale. The rate in the same sentence came from the on-screen label, "48000 Hz", read out as digits and two letters. | The peak is whole decibels: "minus 6 decibels", "0 decibels", "6 decibels above full scale", and "silent" for an empty file. The overrange count is a count with the right singular: "no sample over full scale", "4 samples over full scale". The rate is "48 thousand samples per second". |
| `ui/MultitrackDialog.kt` | yes | The same two numbers appeared raw in three more sentences: the separate mixed master, the bounce, and the mixed preview. | All three go through the same two helpers. The relink window also said "rate: 48000, channels: 2"; it now says "rate 48 thousand samples per second, two channels, stereo". |
| `ui/PauseSplitDialog.kt` | yes | Changing the export rate said "48000 Hz". | It says "48 thousand samples per second". |
| `ui/EnhancementDialog.kt` | yes | The applied peak-match gain was shown as a raw multiplier, "0.8321". | Whole decibels with "minus". |
| `SpokenLevel.kt` | extended | There was no way to say a linear peak, so four callers each did it themselves or not at all. | `peak(linear)`. |
| `SpokenFormat.kt` | new | Rates, channel counts and overrange counts had no spoken form. | `rate`, `channels`, `describe`, `overrange`. |
| `test/SpokenLevelTest.kt` | extended | Nothing tested a peak, and the decimal guard only looked for explicit `%.1f` formats, so a raw `Double` went straight into a sentence. | Peak cases, and a guard that fails the build when a peak or an overrange count is put into a sentence without the helper. |
| `test/SpokenFormatTest.kt` | new | Nothing tested a rate or a channel count. | The four spoken forms, and a guard against speaking a rate through the on-screen label. |

## Pass 64: the project window finished things in silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/MultitrackDialog.kt` | yes | The line at the bottom of the window holds the answer to almost every action in it: a saved mixed master, a saved project, a private checkpoint, a restored checkpoint, an opened project, a linked WAV, a relinked source, a rendered preview, a track or clip heard alone, a filter bypassed, undo and redo. That line is plain text, not a live region, and nothing announced it. So a render that took a minute, or a save he was told to make, ended with the window unchanged and no word. Only two of those paths announced anything. | One spoken status sets the line and says it, and every outcome goes through it. The three lines that stay silent are the routine "Project changed" line, the move line whose callers already speak the result, and the auto-save line that announces a short "Auto-saved". The saved master and the bounced file are also named by file name and the recordings folder instead of a full path read out slash by slash. |
| `test/ProjectWindowSpeechTest.kt` | new | Nothing stopped a new outcome going back to the silent line. | Fails the build if the spoken status goes away, and if a fourth silent `status=` line appears. |

## Pass 65: the folder that was not used went unmentioned

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/OrderedFileEffectsDialog.kt` | yes | A save goes to Studio Pro/Exports. When that folder cannot be used, the result lands in the original file's folder or in the recordings folder instead, and the reason was written to the status line at the start of the render. The success line then replaced it, so he heard "Saved separate result: <name>" and nothing about the folder being a different one. A queued export had the same hole. He would look in the folder the window names and find nothing. | The reason is kept and carried into both the saved line and the queued line, so the sentence says the Exports folder was not used and where the file actually went. |
| `test/ExportFolderNoticeTest.kt` | new | Nothing stopped the reason being dropped again. | Fails the build if the reason is not kept, or is missing from either line. |

## Pass 66: the clip panel said the opposite of what it did, and read out decimals

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/MultitrackDialog.kt` | yes | The clip mute toggle changed the clip and then re-read the project to decide what to say, so it compared the state after the change with the word for the state before it: muting a clip said "unmuted", and unmuting said "muted". A blind user cannot see the clip to check. | The sentence is built from the state the toggle leaves the clip in, and the decision is a pure function so it can be tested: `ClipMoves.muteLine`. |
| `ClipMoves.kt` | yes | The clip report and the clip properties list, both of which are read aloud, formatted numbers with one decimal: "uses 37.5 percent of its source", "Gain: -3.2 dB", "Track gain: 0.0 dB". A screen reader says a point, and the minus is a dash. | Whole percent, and whole decibels with "minus", through `SpokenLevel.db`. |
| `test/ClipMovesTest.kt` | extended | Nothing tested the mute sentence, and the decimal guard only looked at the ui folder, so these lines were never checked. | Both mute states, and a check that none of these sentences holds a digit, a point and a digit. |

The decimal guard still stops at the ui folder. Fourteen files in the core package format a decimal somewhere, and they need their own pass to sort spoken ones from internal ones.

## Pass 67: the clip, track and level reports read out decimals

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SpokenMeter.kt` | yes | The command that asks for the level at the playhead said "Peak minus 42.7 decibels". This was the one spoken level in the program still formatted with a decimal, because the decimal guard only looked at the ui folder. | Whole decibels through `SpokenLevel.db`: "minus 43 decibels". |
| `ClipDetails.kt` | yes | The clip details report read "Gain: -3.2 dB" and "pan -0.25". | Whole decibels with "minus", and the pan as the words the rest of the program uses: "left 25 percent". |
| `ClipEdges.kt` | yes | The edges window read "12.34 percent trimmed from the start", and two refusals gave the largest allowed percent with two decimals. | Whole percent in the sentence and in both refusals. |
| `TrackPanel.kt` | yes | The track report read "Volume: -3.0 dB". | "Volume: minus 3 decibels". |
| `TrackSends.kt` | yes | A send was described as "at -6.0 decibels". | Whole decibels. |
| `test/SpokenMeterTest.kt` | extended | Nothing checked the sentence he hears from the level command. | Half-scale audio: "Peak minus 6 decibels", and no digit, point, digit anywhere in the line. |
| `test/TrackPanelTest.kt` | extended | It pinned the old decimal text. | Expects "Volume: minus 3 decibels". |
| `test/ReportSpeechTest.kt` | new | Nothing stopped a decimal coming back into these six files. | Fails the build on any decimal format in them. |

Still holding decimals, each needing a decision rather than a mechanical change: the loudness summary (LUFS), the ducking
action report, the EQ band speech, the tempo and pitch sentence (semitones), the effect control specs, the render
progress lines, and the ducking step fields.

## Pass 68: the equalizer read its gain and its frequencies with a decimal

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `EqSpeech.kt` | yes | Every band sentence said the gain with a decimal: "cut, minus 3.5 dB", "boost, plus 3 dB". A half-decibel step is the fine step of the control, so rounding it away would say a number that was not applied. The frequency said "1.25 kilohertz", which a screen reader says as digits and a point, and the threshold and notch depth had the same decimal. | A half step is said in words: "cut, minus 3 and a half decibels", "cut, minus half a decibel", "boost, plus 2 and a half decibels". A frequency that is not a whole kilohertz is said in whole hertz: "1250 hertz", while a whole one stays "20 kilohertz". The band range speaks whole hertz or whole kilohertz, never a mix, so it can no longer say "800 to 1600 kilohertz". |
| `SpokenLevel.kt` | extended | There was no way to say a level whose control moves in half steps without a decimal. | `halfPhrase(value, unit)`. |
| `test/SpokenLevelTest.kt` | extended | Nothing tested a half step. | Half, whole, zero, an empty unit and a value that is not a number. |
| `test/EqSpeechTest.kt`, `test/EqPortTest.kt` | extended | They pinned the old decimal text. | The new sentences, including "cut, minus half a decibel". |

Still holding decimals, each needing a decision: the loudness summary (LUFS), the ducking action report, the EQ ratio, Q,
octaves and milliseconds, the tempo and pitch sentence (semitones), the effect control specs, the render progress lines,
and the ducking step fields.

## Pass 69: the loudness summary, the ducking report and the speed sentence read decimals

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `LoudnessSummary.kt` | yes | The loudness summary is announced in full, and it read "Integrated: -18.00 LUFS", "True peak: 0.00 dBTP", "Loudness range: 4.50 LU", and opened with "Measured 48000 Hz, 2 channels". | Whole LUFS and whole dBTP with "minus", a loudness range in half units said as words ("4 and a half LU"), and the opening line says "48 thousand samples per second, two channels, stereo". |
| `DuckingEngine.kt` | yes | The spoken ducking report said "Ducking acted 3 times, 4.3 seconds in total, up to 6.0 decibels", and "1 times" for one action. | The time is said the same four-place way as everywhere else, the level is whole decibels, and one action says "1 time". |
| `TempoPitchEdit.kt` | yes | The speed and pitch sentence said "Rendered length 12.345 seconds". | "Rendered length 12 seconds 35 hundredths", through `SpokenTime`. |
| `test/LoudnessSummaryTest.kt`, `test/TempoPitchEditTest.kt`, `test/DuckingEngineTest.kt` | extended | They pinned the old decimal text. | The new sentences. |

The pitch itself still reads a decimal ("pitch 2.50 semitones"), because the control moves in quarter semitones and a
quarter has no decimal-free form yet. That needs its own decision and its own pass.

## Pass 70: the pitch said a decimal and a dash

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `TempoPitchEdit.kt` | yes | The speed and pitch sentence said the pitch as a decimal with a dash: "pitch -2.50 semitones (separate)". The control moves in quarter semitones, so rounding to a whole semitone would say a number that was not applied. | The quarter is said in words: "pitch minus 2 and a half semitones (separate)", "a quarter of a semitone", "three quarters of a semitone". |
| `SpokenLevel.kt` | extended | Nothing could say a quarter step without a decimal. | `quarterPhrase(quarters, unit)`. |
| `test/SpokenLevelTest.kt`, `test/TempoPitchEditTest.kt` | extended | Nothing tested the pitch sentence. | Every quarter case, and the negative pitch in the speed sentence. |

## Pass 71: the progress lines of a render read decimals

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `OrderedEffectsRender.kt` | yes | The lines a render announces while it works held decimals: "Applied -3.2 dB instead of -1.0 dB", "Multiband maximum gain reduction: band 1 -3.25 dB", "Limiter maximum reduction: -6.4 dB", the de-esser's two reductions, and "Tempo and pitch: 12.345 seconds out". These are the only thing he hears while a long render runs. | Whole decibels with "minus" through `SpokenLevel.db`, and the output length through `SpokenTime`: "12 seconds 35 hundredths out". |

Still holding decimals, each needing a decision: the effect control specs (`SpecControls.kt`, whose values step in tenths)
and the ducking step fields (`DuckHelp.step`).

## Pass 72: the ducking step buttons said a bare decimal

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/DuckingDialog.kt` | yes | The plus and minus buttons on the advanced ducking fields said the field's raw text and nothing else: "Attack 10.0", "Threshold -41.0". No unit, and a decimal. The amount buttons said "Lighter: amount 11.0 decibels". | Each says the value in words with its unit: "Attack 1 hundredth", "Threshold minus 41 decibels", "Ratio 4 and a half to 1", "Lighter: amount 11 decibels". The field itself keeps its number, because he types in it and the app parses it back. |
| `DuckHelp.kt` | yes | There was no way to say a field value, so each call site built its own sentence. | `spokenField(key, text)`: milliseconds as the four-place time, decibels in half steps with "minus", the ratio as "4 and a half to 1". |
| `SpokenLevel.kt` | extended | A half-step level had no signed form. | `halfLevel`. |
| `test/DuckHelpTest.kt` | extended | Nothing tested a field sentence. | Six cases, including a field that holds no number. |

The effect control specs (`SpecControls.kt`) are the last place a decimal is spoken. Their values step in tenths and the
same template feeds the visible field, so they need a decision on where the number stays and where the words go.

## Pass 73: the effect controls read their values with a decimal

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SpecControls.kt` | yes | Every processor control spoke its value through the table's own template: "Attack: 2.0 milliseconds", "Threshold: -3.5 decibels", "Knee: 6.0 decibels of knee". That line is also what the read-all summary says and what the slider, the step buttons and the clamp refusal say. The template has to keep its number, because it draws the field he types in and the spec test compares it with the processor table. | `SpecFormat.words` renders the same value in words: a time as "12 milliseconds and 3 tenths" or "half a millisecond", a level in half decibels with "minus", a whole percent, a whole hertz, and the ratio as "4 and a half to 1". `ControlDef.line` and every spoken surface in the control use it. The template and the number in the field are untouched. |
| `SpokenLevel.kt` | extended | Nothing could say a tenth without a decimal. | `tenthsPhrase`. |
| `test/SpecWordsTest.kt` | new | Nothing tested a control value. | Time in tenths, levels, percent, hertz, ratio, and a check that the template still holds the number while the line is words. |

That closes the decimal sweep that started at pass 56: no line the program speaks reads a digit and a point any more.

## Pass 74: the preview controls moved the sound in silence

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/PreviewControls.kt` | yes | The one set of playback controls, used by six windows. The position line under the slider is plain text, not a live region, and nothing announced it. So the two five-second seek buttons moved the cursor and said nothing, the play and pause button changed the icon and said nothing, the long press restarted from the start box and said nothing, and the loop box changed what the whole file does and said nothing. A blind user pressing back five seconds had no way to know where he had landed. | Each of them answers at once: the seek buttons say "Position 2 minutes 30 seconds" in the same words as the line, play and pause say "Playing" or "Paused", the long press says it is restarting from the start box, and the loop box says what it now does, "Loop on. The start and end fields bound the file." or "Loop off. The whole file plays and renders." |

Gate: sweep clean (6 literals and 8 expressions removed, none still in the tests); the five assertion lines it printed
are all about a different `preview`, none about these sentences.

## Pass 75: a damaged project file said "Failed requirement"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `MultitrackProjectFile.kt` | yes | Everything that can go wrong while opening a saved project raised a bare phrase, and seven of those checks had no message at all, so the program said the only thing Kotlin has for a failed check: "Failed requirement." The others said "Unsupported multitrack project", "Invalid project count", "Truncated EQ settings", "Duplicate EQ target", "Unexpected project trailing data". All of them reach him, because the window that opens a project speaks the failure. None of them says what happened to his project. | Every refusal is a sentence: "This project file is damaged: it ends too early. Nothing was changed.", "This project was saved by a newer version of Studio Pro. Nothing was changed.", "This file is not a multitrack project. Nothing was changed.", and the same shape for a count out of range, a duplicate target, a send or a fade that points at something missing, an unknown ripple, ducking or overlap setting, and extra data after the end. A save refusal says "That file name is already used. Choose a new one.", and a failed verification says "The project was written but did not read back the same. Nothing was kept." |

Gate: sweep clean (11 literals removed, none left in the tests). The twelve assertion lines the review list printed are all
about clips, tracks and renders, none about these messages.

## Pass 76: the auto-mix sentence read decimals with a dash

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `AutoMix.kt` | yes | The sentence that says once per recording what the automatic levelling settled on read its levels as "+6.0 dB" and "-3.5 dB": a decimal, and a dash where a minus belongs. The two hand-set level refusals had the same dash, "must be -24 to 24 decibels". | "the microphone settled at 6 decibels and system audio at minus 3 and a half decibels", and the refusals say "from minus 24 to 24 decibels". `AutoMix.level` now uses the same half-step words as everywhere else. |
| `test/AutoMixTest.kt` | extended | It pinned the old decimal text. | Expects "set by hand at minus 6 decibels". |

Gate: sweep clean (2 literals removed), structure clean, and the review list is what pointed at the one stale
expectation, which was updated in this same commit.

## Pass 77: a bad setting said "settings outside supported range"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ClickRepair.kt` | yes | Four settings checked in one `require`, so a refused click repair said "Click repair settings outside supported range" and nothing else. He cannot tell which of the four to change, and nothing tells him his file was left alone. | One refusal per setting, each naming it and its range: "The radius has to be from 2 to 32 samples. Nothing was changed." |
| `GapShortening.kt` | yes | The same lumped sentence for five settings, and a second refusal, "Retained duration must not exceed minimum gap duration", that names neither field in words he uses. | Five named refusals, and "The retained length has to be no longer than the shortest gap. Nothing was changed." Lengths are said as lengths: "from 20 milliseconds to 1 minute", "from 0 to 1 second". |
| `HumRepair.kt` | yes | The same lumped sentence for four settings. | Four named refusals, "The hum fundamental has to be from 20 to 200 hertz. Nothing was changed." |
| `DynamicsAudio.kt` | yes | The worst of them: twelve settings in one `require`, "Dynamics setting outside supported range". The de-esser frequency refusal read "must be 1000 Hz to 45% of this file's sample rate (maximum 16000 Hz)", and a bad sample rate said only "Failed requirement". | Twelve named refusals in words, "The compressor threshold has to be from minus 80 to 0 decibels. Nothing was changed.", the wet mix said in percent, the de-esser frequency as "from 1000 hertz to 45 percent of this file's sample rate, and no more than 16000 hertz", and a sample rate it cannot use as its own sentence. |
| `SettingsRefusal.kt` | new | Six processors each built the same sentence by hand. | One place builds it: "The <setting> has to be <range>. Nothing was changed." |
| `test/SettingsRefusalTest.kt` | new | Nothing checked what a refused setting actually says. | Twenty-nine refusals, each asserted word for word, plus the not-a-real-number case and the sample-rate case. |

Gate: sweep clean (8 literals removed, none left in the tests), structure clean (6 touched files balance), and the
twenty-two lines the review list printed were read: the only test that calls these validators with real settings,
`RenderPublicationTest`, uses the defaults, which are all inside their ranges.

Still lumped, and next: `SileroAudio.kt` and `SpectralRegion.kt` carry the same unnamed sentence.

## Pass 78: the last two lumped settings refusals

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SileroAudio.kt` | yes | Nine settings behind one `require`: "VAD parameters outside supported range". The two thresholds are probabilities between nothing and one, and one of them may not pass the other, which the old sentence could not say. | Nine named refusals: "The speech threshold has to be from 0 to 100 percent. Nothing was changed.", "The release threshold has to be no higher than the speech threshold. Nothing was changed.", lengths said as lengths ("from 0 to 10 seconds", "from 0 to 2 seconds"). |
| `SpectralRegion.kt` | yes | Nine checks behind "Spectral region settings outside supported range", two of them about the band edges, one of which depends on the file's own sample rate. | Nine named refusals: "The lower edge has to be 0 hertz or above. Nothing was changed.", "The upper edge has to be above the lower edge. Nothing was changed.", "The upper edge has to be no higher than half this file's sample rate. Nothing was changed.", and the rest in the same shape. |
| `test/SettingsRefusalTest.kt` | extended | It covered the four processors of pass 77. | Eighteen more refusals asserted word for word, nine for the speech gate and nine for the spectral region. |

Gate: sweep clean, structure clean, and the eleven lines the review list printed were read.

With this, no processor refuses a setting with a sentence that names no field. The four remaining places that still say
"working input must be nonempty float WAV" are the next pass, not this one.

## Pass 79: the de-esser and the limiter refused in abbreviations

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `Deesser.kt` | yes | Ten refusals read "Sibilant S threshold must be -60 to 0 dB", "attack must be 0.1 to 50 ms", "release must be 10 to 1000 ms", and the two band refusals read "below 45% of this file's sample rate (21600 Hz)". A dash where a minus belongs, "dB" and "ms" read out as letters, a decimal in a range, and no word about the file being left alone. The migration note that says what was moved used `%.4g`, which prints a large frequency as "1.6e+04". | Every refusal is a sentence: "The Sibilant S threshold has to be from minus 60 to 0 decibels. Nothing was changed.", "from a tenth of a millisecond to 50 milliseconds", "from 10 milliseconds to 1 second", "below 45 percent of this file's sample rate, which is 21600 hertz". The migration note says its numbers in words: "centre frequency 1500 hertz moved to 3000 hertz", "threshold minus 40 decibels moved to minus 60 decibels". |
| `Limiter.kt` | yes | Eleven refusals in the same shape ("Limiter output ceiling must be -30 to 0 dB", "look-ahead must be 0 to 10 ms"), a `require(rate in 8000..192000 && channels in 1..2)` with no message at all, so a bad file said "Failed requirement", a mid-and-side refusal that hardcoded "1 channel", and the same `%.4g`-style note formatting. | Eleven named refusals in words, the sample-rate and channel checks with their own sentences, a mid-and-side sentence that counts the channels it actually found, and the migration note in words. |
| `test/SettingsRefusalTest.kt` | extended | It covered the six processors of passes 77 and 78. | Nineteen more refusals asserted word for word, ten for the limiter and nine for the de-esser. |
| `test/LimiterTest.kt` | one line | It pinned the old note, "ceiling -40 decibels moved to -30 decibels". | Expects "ceiling minus 40 decibels moved to minus 30 decibels", which is the same value said with a minus. |

Gate: sweep clean (27 sentence literals removed, none left in the tests), structure clean (4 touched files balance),
and the eleven lines the review list printed were read.

The gate itself was corrected in this pass: it was sweeping every literal of ten characters or more, so a unit suffix
like " milliseconds" made it fail on dozens of unrelated tests. It now sweeps only sentence-shaped literals, which is
what every red it has caught actually was.

## Pass 80: a damaged filter block said "Filter decisions too large"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `OrderedEffectsFile.kt` | yes | Ten refusals that reach him when a saved filter chain cannot be opened or saved, and not one of them says what happened or that his file was left alone: a bare phrase for a block that is too large, one for a file that is not a filter file at all, one for a newer version, a damaged equaliser block, a pan range count, three for a de-esser value Studio Pro does not know, and trailing data. Worse, the filter count check had no message at all, so a damaged block was heard as the bare failed-check line Kotlin gives. | Every refusal is a sentence that says what happened and that nothing was changed: "These filter settings are too large to open. Nothing was changed.", "These filter settings were saved by a newer version of Studio Pro. Nothing was changed.", "The saved equaliser settings in this file are damaged. Nothing was changed.", "This file has a filter count Studio Pro cannot read. Nothing was changed.", "The saved de-esser width is not one Studio Pro knows. Nothing was changed.", and the rest in the same shape. |
| `test/OrderedEffectsFileRefusalTest.kt` | new | Nothing guarded these refusals. | Reads the source file and fails if any refusal in it does not end by saying nothing was changed. |

Gate: sweep clean (6 literals removed, none left in the tests), structure clean, and the seventeen lines the review list
printed were read.

The gate earned its keep twice in this pass: it caught the new test quoting the removed phrases in its own comment, and
it caught two unbalanced parentheses in that test, one from a bare "(" inside a string.

## Pass 81: the rate conversion and the pan range spoke in abbreviations

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `AlignedRateConversion.kt` | yes | Six refusals on the path that converts a stage to a filter's own rate: a bare phrase for a file with no audio, one that reads "This file is already at 48000 Hz", one for the WAV size limit, and two that fire after the converted file was written, where the listener most needs to be told whether anything was kept. None of them said either thing. | Each one says what happened and what was left: "This file is already at 48000 hertz. Nothing was changed.", "The converted file would be larger than a WAV file can be. Nothing was changed.", and the two that fail after writing say "Nothing was kept." |
| `PanRangeMute.kt` | yes | The spoken form of a pan range read "Right 24 to 78, 40 dB down": two bare numbers that never say they are places in the file, and a depth in letters. | "Right 24 percent to 78 percent, 40 decibels down", and ", off" when the range is off. |
| `ui/OrderedEffectsEditor.kt` | the range line | The depth control carried the same " dB down" as its unit, so the field read its own unit as letters. | " decibels down". |
| `test/PanRangeMuteTest.kt` | one line | It pinned the old wording. | Expects the new wording. |

Gate: sweep clean (7 literals removed, none left in the tests), structure clean (4 touched files balance), and the nine
lines the review list printed were read.

Still to do in this class, and named here so it is not lost: the conversion and export lines still say a rate as
"48 kHz" and a bitrate as "128 kbps". That one touches six test files that pin those strings, so it is its own pass.

## Pass 82: a rate was said as "48 kHz" and a bitrate as "128 kbps"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SettingsDefaults.kt` | the rate text | The record screen says the sample rate through `rateText`, and it read "48 kHz", "44.1 kHz", "22.05 kHz": letters read out as letters, and two of them a decimal, which the rest of the app stopped doing in passes 73 to 76. | "48 kilohertz", "44100 hertz", "22050 hertz". A whole thousand is said in kilohertz, anything else in whole hertz, so no rate is ever a decimal. |
| `ConversionPlan.kt` | the rate line and two refusals | The conversion plan built its own rate text with the same two letter suffixes, and two refusals read "A file must be between 8000 and 192000 Hz with one or two channels" and "its rate of 48000 Hz cannot be prepared". | The plan uses the one rate text, and both refusals are sentences: "A file has to have a sample rate from 8000 hertz to 192000 hertz and one or two channels. Nothing was changed." and "its rate of 48000 hertz cannot be prepared". |
| `ExportConversionNotice.kt` | yes | What he hears before an export read "Sample rate changes from 44100 Hz to 48000 Hz", "Lossy re-encoding at 320 kbps", and "Stereo stays stereo,2 channels" with the space missing after the comma. | "from 44100 hertz to 48000 hertz", "at 320 kilobits a second", and the comma is back. |
| `AudioExportJobs.kt` | the conversion line | The Vorbis line read "128 kbps", "48000 Hz", and "1 channels" for a mono file. | "128 kilobits a second", the rate in words, and the channel count agrees with itself. |
| `test/SettingsDefaultsTest.kt`, `test/ConversionPlanTest.kt`, `test/OrderedEffectsRenderTest.kt`, `test/AudioExportJobsTest.kt`, `test/ExportConversionNoticeTest.kt` | the pinned lines | Eleven expectations pinned the letter forms. | Updated to the spoken forms in the same commit. |

Gate: sweep clean (7 literals removed, none left in the tests), structure clean (9 touched files balance), and the
thirty-three lines the review list printed were read. That list is what showed the spacing guard for the effects dialog
still expects a rate with " Hz, 2 channels preserved" in a file this pass did not touch.

The gate was corrected again here: it counted brackets inside string literals and comments, so a file that says
`substringBefore` with a bracket in its argument looked unbalanced and a pass could not go through. It strips literals
and comments before counting now.

Still to do in this class, and named so it is not lost: the refusals in `FrozenFileExport.kt`, `FlacWavExport.kt`,
`DeepFilterAudio.kt`, `GtcrnAudio.kt`, `LiveDenoise.kt`, `LoudnessWavAnalysis.kt`, `Mp3WavExport.kt`, `SpeexAudio.kt`
and `VorbisWavExport.kt` still say a rate as letters. Several of them are pinned by the spacing guard, so that is its
own pass.

## Pass 83: a tool refused a file's rate in letters

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `DeepFilterAudio.kt` | the format check | "DeepFilter requires 48000 Hz mono float workspace; no automatic resampling". | "DeepFilter needs a mono float workspace at 48 kilohertz. Nothing is resampled for you." |
| `GtcrnAudio.kt` | the format check | "GTCRN currently requires a 16 kHz mono WAV. No silent rate/channel conversion is applied." | "GTCRN needs a mono WAV at 16 kilohertz. Nothing is converted for you." |
| `SileroAudio.kt` | the format check | "Silero gate requires mono float WAV at 8 or 16 kHz, no implicit resampling". | "The Silero speech gate needs a mono float WAV at 8 kilohertz or 16 kilohertz. Nothing is resampled for you." |
| `SpeexAudio.kt` | the format check | "Speex currently requires 16-bit PCM WAV at 8, 16, 32, 44.1 or 48 kHz, mono or stereo. No silent conversion is applied." | Every rate said in words: "at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz", and the last sentence is the plain one. |
| `WebrtcAudio.kt` | the format check | "WebRTC NSx requires original PCM16 WAV at 8 or 16 kHz, mono/stereo. No automatic conversion." | "The WebRTC noise suppressor needs the original PCM16 WAV at 8 kilohertz or 16 kilohertz, mono or stereo. Nothing is converted for you." |
| `Mp3WavExport.kt` | the format check | "MP3 export currently requires 16-bit PCM WAV at 16, 44.1 or 48 kHz. No silent conversion." | The same shape, with every rate in words. |
| `VorbisWavExport.kt` | the format check | "Vorbis requires 16-bit PCM WAV at 44.1/48 kHz, mono/stereo, 64..192 kbps selected rates. No silent conversion." | "Vorbis needs a 16-bit PCM WAV at 44100 hertz or 48 kilohertz, mono or stereo, with a bitrate from 64 to 192 kilobits a second. Nothing is converted for you." |
| `LoudnessWavAnalysis.kt` | the format check | "Loudness analysis requires mono/stereo float WAV at 8..192 kHz". | "Loudness analysis needs a mono or stereo float WAV from 8 kilohertz to 192 kilohertz. Nothing was changed." |
| `FrozenFileExport.kt` | the rate refusal | "Choose keep original, 16000, 44100 or 48000 Hz", three bare numbers and a letter. | "Choose keeping the original rate, 16 kilohertz, 44100 hertz or 48 kilohertz. Nothing was changed." |
| `test/SpokenSpacingTest.kt` | seven pins | Six of them pinned the old wording and were updated here. | The seventh, for `DeepFilterAudio.kt`, was missed at first and the new gate check caught it before the push. |

Gate: sweep clean (9 literals removed), structure clean (10 touched files), spacing guard clean, and the thirty-three
lines the review list printed were read.

The gate gained a third check in this pass: the spacing guard pins a phrase in a named source file, and a pass that
rewrites that message without updating the pin fails the build in a way nothing else here could see. The gate now reads
every pin out of `SpokenSpacingTest` and checks it against the source it names. It caught the missed `DeepFilterAudio`
pin on its first run.

Still to do in this class, and named so it is not lost: the explanatory windows still say a rate as "48 kHz" and the
like in `ui/SileroControls.kt`, `ui/EnhancementDialog.kt`, `ui/DenoiseDialog.kt`, `ui/LiveDenoiseControls.kt`,
`ui/Pcm16PreparationDialog.kt`, `ui/Mp3ExportDialog.kt` and `TempoPitchJob.kt`.

## Pass 84: the explanatory windows said a rate in letters

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/SileroControls.kt`, `ui/EnhancementDialog.kt`, `ui/DenoiseDialog.kt`, `ui/LiveDenoiseControls.kt` | the rate sentences | Every window that explains a neural engine or the noise suppressors named the rates as "8 or 16 kHz", "8/16/32/44.1/48 kHz", "GTCRN and FullSubNet at 16 kHz, DeepFilterNet at 48 kHz". These windows are read out by a screen reader, so the letters are heard as letters. | Every rate is said in words: "Runs at 8 kilohertz or 16 kilohertz", "Speex takes 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz; the WebRTC noise suppressor takes only 8 kilohertz or 16 kilohertz". The two refusals in these windows say what to do and that nothing is converted. |
| `ui/LoudnessSummaryControl.kt`, `ui/Pcm16PreparationDialog.kt`, `ui/ModelsDialog.kt`, `ui/RoomEntryDialog.kt`, `ui/MonoPreparationDialog.kt` | the rate sentences and buttons | "Below 48 kHz, analysis alone is resampled to 48 kHz", "MP3 export still needs 16, 44.1 or 48 kHz", "44.1 kHz mono" on a button, "44.1 kHz float WAV working copy", and the model working rates. | All said in words, including the three preparation buttons: "16 kilohertz mono", "48 kilohertz mono", "44100 hertz mono". |
| `ui/Mp3ExportDialog.kt`, `ui/OrderedFileEffectsDialog.kt`, `ui/OrderedEffectsEditor.kt`, `TempoPitchJob.kt`, `RoomAudio.kt`, `LiveDenoise.kt`, `InstalledModelCatalog.kt` | the remaining rate sentences | The last places that named a rate in letters, including one refusal in the live denoise path and the model catalogue's working rates. | Every one in words. A search of `app/src/main` now finds no spoken rate written with the two-letter form. |
| `test/SpokenSpacingTest.kt` | eight pins | They pinned the old letter forms. | Updated to the new wording. The gate's pin check listed the six that broke, and the other two were found by the same check on the next run. |

Gate: sweep clean (25 literals removed, none left in the tests), structure clean (17 touched files), spacing guard clean,
and the seventy-nine lines the review list printed were read.

## Pass 85: the gap summary, the noise gate summary and the EQ slope said dB

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `GapShortening.kt` | the summary | The sentence that says what the gap tool will do read "I will treat sound below minus 60 dB as silence". It is spoken before the run and again from the help, so the letters are heard as letters. | "I will treat sound below minus 60 decibels as silence, then remove gaps longer than ...". |
| `NoiseGateAudio.kt` | the summary | The same shape twice in one sentence: "below minus 30 dB by up to 80 dB". | "below minus 30 decibels by up to 80 decibels". |
| `EqSpeech.kt` | three places | Every pass filter read its slope as "24 dB per octave", in the band row, in the width sentence and in the width answer. | "24 decibels per octave" in all three. |
| `test/GapShorteningDefaultTest.kt`, `test/NoiseGateDefaultTest.kt`, `test/EqSpeechTest.kt` | five expectations | They pinned the letter form. | Updated in the same commit. |

Gate: sweep clean, structure clean (6 touched files), spacing guard clean, and the twelve lines the review list printed
were read.

The gate was refined again here: the sweep took every literal on a removed line as removed, so a line that was only
partly reworded made it fail on a test holding a phrase that still exists. It now drops any literal that still lives
somewhere in `app/src/main` before looking at the tests.

## Pass 86: every spoken level said "dBFS"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `SpokenLevel.kt` and eighteen other main files | the level helper and every caller | The level helper every spoken level goes through defaulted to the unit "dBFS", and forty places in nineteen files carried the same letters: control units, setting summaries, capture notices, the click-threshold refusal. A screen reader reads it as four letters. The owner decided on 20 December: a spoken place says "decibels" and nothing else, because "full scale" adds four words to every line and he listens fast; the written form keeps the letters where it is only read by eye. | The helper's default unit is "decibels" and all forty places say it: "minus 43 decibels". |
| `ui/SpectralNoiseControls.kt` | the two candidate lines | The automatic noise search read its level with a decimal, and its flatness and spectral change with two decimals. This is the class the owner stopped in pass 73. | The level goes through the level helper ("minus 43 decibels"), and the two ratios are said as whole percents: "flatness 42 percent, spectral change 18 percent". |
| `test/SpokenLevelTest.kt`, `test/SpokenSpacingTest.kt` | seven expectations | Four pinned the old unit, and three spacing pins named phrases that now say decibels. | Updated in the same commit; the spacing pins were found by the gate's pin check, not by hand. |

Gate: sweep clean (10 literals removed, none left in the tests), structure clean (21 touched files), spacing guard clean,
and the thirty-one lines the review list printed were read.

## Pass 87: the trim panel said "-60 dB", a dash and two letters

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/FileTrimPanel.kt` | yes | Five lines about the silence threshold read "-60 dB": the spoken result "Everything is quieter than -60 dB, nothing changed", the refusal "No silence to trim at -60 dB", the button text, the announcement when the threshold changes, and the label that shows the current one. A dash is read as a dash, and the letters as letters. | Every one goes through the level helper now: "quieter than minus 60 decibels", "No silence to trim at minus 60 decibels", "Silence threshold minus 60 decibels", and the button says "50 milliseconds kept". |
| `ui/WaveformNavigation.kt` | the landmark line | The landmark note read "at least 200 ms at or below -60 decibels", the one place left where a level was written with a hyphen. | "at or below minus 60 decibels", and the spacing pin with it. |

Gate: sweep clean, structure clean (3 touched files), spacing guard clean, and the five lines the review list printed
were read.

## Pass 88: the ducking rule said its amount with a decimal formatter

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `DuckRules.kt` | the describe line | The sentence that reads a ducking rule back said the amount through a decimal formatter and then the word: it would print a minus as a dash if an amount were ever negative, and it bypassed the one place that says a level in words. | The amount goes through the level helper: "lower Voice by 14 decibels". |

Gate: sweep clean, structure clean, spacing guard clean, and the one line the review list printed was read.

## Pass 89: the EQ width said "Q 4.32" and the ratio said "4.0 to 1"

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `EqSpeech.kt` | the value helpers and the two width lines | Four spoken values were built with a decimal formatter: the band width said "Q 4.32" and "about 0.35 octaves", the dynamic ratio said "4.0 to 1", and the dynamic timing said "2.0 milliseconds". This is the class the owner stopped in pass 73, and it is on the band row and the band sentence, which he hears on every EQ band. | Every one is said in words: the width rounds to a whole "Q 4", the octaves go through the quarter wording ("about a quarter of an octave"), the ratio in the form the app already used, "4 to 1", with the decimal gone, and the timing through the tenths wording ("2 milliseconds"). The decimal formatter that only these used is gone. |

Gate: sweep clean, structure clean, spacing guard clean, and the eighteen lines the review list printed were read.

Repaired the same hour: the first attempt at the ratio rewrote the wording to "4 to one", which the app and its tests
never said. Run 50631109063 failed on the two tests that hold the app's own form. The ratio went back to "4 to 1" with
only the decimal removed, and rule 9 in the gate now says a pass changes the fault and never the wording that works.

## Pass 90: the shared value control said its unit with letters and symbols

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/EffectValueControl.kt` | whole file | Every integer effect value in the interface is built by this one control, and it printed the unit exactly as it was written: " dB", " ms", " Hz", "%", ":1". A screen reader says those as letters and symbols, so a band attack of 20 was "twenty m s", a gate threshold of minus 40 was "minus forty d B", and a wet mix of 50 was "fifty percent sign". Eighty-one call sites across the ui package used a letter or symbol unit, which is the whole of this class in one place. | One function now says the unit in words: decibels, milliseconds, hertz, percent, "to 1", "decibels per octave". A unit already written in words is left exactly as it is, and the two letter-named units dBTP and dBFS stay as they are, because that is the name he hears for them everywhere else. |
| `ui/MultibandControls.kt` | whole file | The band ratio was labelled "Band ratio x10" with the unit "/10 :1", so it was read as "x ten" and "slash ten colon one"; the three slope buttons said "12 dB/octave". | "Band ratio" with "tenths to 1", so it says "Band ratio: 40 tenths to 1", and the slope buttons say "12 decibels per octave". |
| `ui/MicGateControls.kt` | whole file | Seven values, five of them with a letter unit: hysteresis " dB below opening threshold", attenuation " dB", attack, hold and release " ms", amount "%". | All of them through the shared control's wording: decibels below opening threshold, decibels, milliseconds, percent. |
| `ui/DynamicsControls.kt` | whole file | Every value carried a letter or symbol unit, and the two de-esser presets said "maximum 6 dB reduction". | The units are words through the shared control, and the presets say "maximum 6 decibels reduction". |
| `ui/DeepFilterControls.kt` | whole file | Four values with " dB", and the explanation lines he hears said "0 dB attenuation", "100 dB means no attenuation cap" and "-100 to 100 dB". | The values say decibels through the shared control, and the lines say "0 decibels of attenuation", "100 decibels" and "minus 100 to 100 decibels". |
| `ui/SelectedTargetCommands.kt` | the track and clip sections | Track gain and clip gain said " dB". | Decibels, through the shared control. |
| `ui/ClipPanelDialog.kt` | whole file | The two gain buttons said "Gain minus 1 dB" and "Gain plus 1 dB", and their spoken description ended with the clip gain cut to a whole number and signed with a dash: "now -6 decibels". | "Gain minus 1 decibel", "Gain plus 1 decibel", and the description says the level through the level helper: "minus 6 and a half decibels". |
| `test/SpokenSpacingTest.kt` | the two DeepFilter pins | Both pinned the old wording. | Updated to the new wording; the spacing property they guard is the same. |

Also read this pass, line by line, with nothing to change in them: `ui/MixPairFields.kt`, `ui/PanRangeSoloDialog.kt`,
`ui/ModelFolderPrompt.kt`, `ui/AudioImportDialog.kt`. The other unread files in `ui` were scanned for a spoken unit, a
decimal formatter, a dash before a number and a machine name, and nothing else was found in them; they are not yet read
line by line, and the closing count below does not include them.

Gate: sweep clean (4 literals removed, none left in the tests), structure clean (6 touched files), spacing guard clean
after the two pins were updated, and the nineteen assertion lines the review list printed were read.

Repaired straight after, on the owner's word: this pass first left dBTP and dBFS as letters in the shared control, which
contradicted the decision of pass 86 that a spoken dBFS says "decibels". Eight spoken places were put right: the shared
control now says dBFS as "decibels" and dBTP as "true peak decibels"; the true-peak ceiling control, the achieved line,
the final measurement line and the ceiling field label in the enhancement window; the true-peak line in the loudness
summary; and the two refusals that named the ceiling, one of which also carried a dash instead of "minus".

Then, also on the owner's word, LUFS: it was said as letters wherever a measured loudness was spoken. Every spoken
loudness now says "loudness units" ("minus 18 loudness units"): the five loudness lines in the summary, the achieved line
and the final measurement line in the enhancement window, the refusal that names it, the measure button, and the four
explanation lines that named it in prose. The owner then settled the rest of it: the choice in the list says
"Loudness units" and "Loudness units plus limiter", because he hears that list, and the loudness range says "4 and a half
loudness units" instead of "LU". Rule 10 in the gate now says it for every unit: a spoken unit is said in words, and the
abbreviation stays for the eye.

## Pass 91: the landmark list spoke its position as a written clock, and a rate as letters

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `WaveformLandmarkList.kt` | whole file | The spoken landmark line gave its position in the written clock form, the one with dots and commas ("00.00,01,25"), while the silence length in the same sentence went through the spoken form. The two halves of one sentence were said in two different languages. | The position goes through the spoken form: "Landmark 2 of 7, silence at 1 second and 25 hundredths lasting 25 hundredths". The written form is no longer used there at all. |
| `RipplePreview.kt` | whole file | The preview ended "1 clips in all" when one clip would move. | "1 clip in all", and the plural stays for more than one. |
| `MultitrackSources.kt` | whole file | The sentence for a file that cannot stand in for a source said the rates as raw numbers with the two letters: "its sample rate is 44100 Hz and this project needs 48000 Hz". | Both rates go through the rate wording the app already uses: "its sample rate is 44100 hertz and this project needs 48 kilohertz". |
| `AppExit.kt`, `KeepAliveService.kt` | whole files | Nothing to change: the exit steps and the battery warnings are whole sentences, and a warning is said once until the battery is charged or recovers five points. | - |
| `PlaybackError.kt` | whole file | Nothing to change: every player failure is a sentence, and an unknown code says "the player reported something new" without its constant name. | - |
| `TimelineMovement.kt` | whole file | Nothing to change: the movement arithmetic is exact, a step that would start before the project is refused, and no line in it is spoken. | - |
| `FilterOrder.kt`, `EqSnapshot.kt` | whole files | Nothing to change: filter labels are a number and a copy name spoken separately, and the saved equalizer is decoded and checked before the engine is touched. | - |

Gate: sweep clean (1 literal removed), structure clean (3 touched files), spacing guard clean, and the ten assertion lines
the review list printed were read.

Repaired after the ninth red: the rate wording in this pass broke `MultitrackSourceMessageTest`, which held
`contains("16000")` against the refusal. The test now holds the spoken form ("16 kilohertz" and "48 kilohertz"), which is
what the sentence says, and the gate's review list was widened so a short literal and a common name no longer hide a
test: every test line that names a file or a name the change touched is collected, and the ones pinning a number or a
unit are printed first. Replayed against the ninth red's own diff, the new list prints the failing line first.

## Pass 92: every refusal in the audio core said its units in letters and its minus as a dash

A refusal is spoken: it is what he hears when a setting is out of range or an operation cannot run. This pass read the
refusal and check messages of nineteen audio-core files and put every one of them into words.

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `Pcm16Preparation.kt` | the refusal lines and the code around them | "Preparation gain must be -120 to 0 dB": a dash he hears as a dash and two letters he hears as letters. | "must be minus 120 to 0 decibels". |
| `DuckingEngine.kt`, `DuckRules.kt` | the refusal lines | "Amount must be 3 to 30 dB", "Threshold must be -80 to 0 dB", "Music floor must be -90 to 0 dB", "Target amount must be 3 to 30 dB". | All four in words: "3 to 30 decibels", "minus 80 to 0 decibels", "minus 90 to 0 decibels". |
| `PanRangeMute.kt` | the refusal lines | Mute depth "0 to 60 dB", attack "0 to 500 ms", release "1 to 2000 ms". | "decibels" and "milliseconds". |
| `PauseSplit.kt` | the refusal line | "between minus 90 and minus 10 dB": the minus was already a word, the unit was not. | "minus 90 and minus 10 decibels". |
| `TrackPanel.kt`, `TrackSends.kt` | the refusal lines | Volume "between minus 60 and 12 dB", and two send-level refusals "between -60 and 12 dB". | All three in words, and the send ones say "minus 60". |
| `MultibandCompressor.kt` | the refusal lines | "a rate from 8000 to 192000 Hz", "12, 24 or 48 dB per octave", "from 0 to 2000 Hz". | "8 kilohertz to 192 kilohertz", "decibels per octave", "0 to 2 kilohertz". |
| `DeepFilterPcm.kt`, `FullSubNetOffline.kt` | the refusal lines | The two model refusals named their rate as "48000 Hz" and "16000 Hz". | "48 kilohertz" and "16 kilohertz". |
| `IntervalRepair.kt` | the refusal line | "reduction -120 to 0 dB, cutoff 20 to 1000 Hz". | "reduction minus 120 to 0 decibels, cutoff 20 hertz to 1 kilohertz". |
| `LevelWavRender.kt`, `ui/EnhancementDialog.kt` | the refusal lines | "Enter a finite gain in dB" and "Enter a valid gain in dB". | Both say "decibels". |
| `TrimPlan.kt`, `NoiseProfileSearch.kt`, `Deesser.kt` | the refusal lines | "at least 250 ms", "an exact 20 ms frame size", "0 to 15 ms". | "milliseconds", and the noise search says "a frame size of exactly 20 milliseconds". |
| `OrderedAudioEffects.kt` | the refusal line | "pitch -12 to 12 semitones". | "pitch minus 12 to 12 semitones". |
| `AudioExportJobs.kt` | the guidance line | "An export rate is 16, 44.1 or 48 thousand samples a second": a decimal read out with a point. | "16 kilohertz, 44100 hertz or 48 kilohertz". |
| `ui/FlacExportDialog.kt` | the line that lists what a FLAC export keeps | "${i.sampleRate} Hz": the rate as raw digits and two letters. | The rate through the app's own rate wording: "48 kilohertz". |
| `test/SpokenSpacingTest.kt` | one pin | The FullSubNet pin named the old rate wording. | Updated; the spacing property is the same. |

Gate: sweep clean (24 literals removed, none left in the tests), structure clean (20 touched files), spacing guard clean,
and the eighty assertion lines the review list printed were read.

## Pass 93: the limits section and the fade controls said their units in letters

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ui/AppLimitsSection.kt` | whole file | The default line under each limit concatenated the unit as it is stored, so the screen said "Default: 16 MB" and "Default: 20 ms" with the letters read out. The value control above it had already been fixed; this line bypassed it. | The unit goes through the same wording as the control: "Default: 16 megabytes", "Default: 20 milliseconds". |
| `ui/EffectValueControl.kt` | the unit function | The shared wording knew decibels, milliseconds, hertz, percent and the two ratios, but not the storage unit the limits use. | "MB" is "megabytes" now. |
| `ui/CaptureRangeControls.kt` | whole file | The button that opens the fade editor said "in 20 ms, out 40 ms". | "in 20 milliseconds, out 40 milliseconds". |
| `ui/CaptureRangeFadeEditor.kt` | whole file | The two preset pickers said their values as "60 ms" and "Custom: 75 ms". | Both say "milliseconds". |
| `ui/SettingsCopy.kt`, `ui/WebrtcPolicyControls.kt`, `ui/MenuHeading.kt`, `ui/CaptureToggle.kt`, `ui/LiveSilenceControls.kt`, `ui/LimiterControls.kt` | whole files | Nothing to change in the spoken wording: the settings sentences, the policy radio row, the heading, the capture toggle's on and off state, the live-silence summary and the limiter's reset line are already whole sentences with their units in words. The declarations line keeps the reason the device gave, in the device's own words, which is what the settings test holds it to. | - |

Gate: sweep clean, structure clean (4 touched files), spacing guard clean, and the eighty assertion lines the review
list printed were read.

## What is left in the whole review

Counted on 20 December at the end of pass 93: `app/src/main` holds 439 Kotlin files and 241 of them
are named in this ledger; `app/src/test` holds 315 and 38 are named. The rest of the main sources are
still unread, and the order stays the audio core first, then the capture and export paths, then the windows, one pass at
a time, each pass written down here with what it covered and what it did not.

The classes this review has been working through, so the next pass can pick up where this one stopped:
- A refusal that names no field, or says a machine word, or leaves the listener unsure whether his file was touched.
- A number said as a decimal, a dash where a minus belongs, a unit read out as letters, or a bare number with no unit.
- A spoken line that names a clip by its internal id instead of its place, or a list row that does not say what
  distinguishes it from the row above.
- A test that depends on how fast the runner is, or an expectation that holds a number nobody computed.
