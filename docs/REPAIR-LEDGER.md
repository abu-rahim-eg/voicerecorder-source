# Repair ledger

One line per fault, the check that now fails if it comes back, and one line per suspicion that was examined and found not to be a fault, so nobody reopens it.

Platform note for every entry: nothing in this project has ever run on a phone or on Windows. Checks marked "Linux" ran on a Linux machine; everything else only compiled, and the full suite runs in CI only.

## Faults fixed, each with a check that fails if it returns

1. The default quick filter row carried Silero, which cannot run at the app's own recording rate, so a quick button could refuse on a file the app itself made.
   Check: `QuickFiltersUsableTest` (no Silero in the default row; the default row is unchanged at 44100 Hz; every visible kind passes the compatibility check at 8k, 16k, 22.05k, 44.1k, 48k and 96k, mono and stereo). Linux: not run. CI: unit tests.
   Also fixed in the same pass: the row now follows the file's rate and channel count and says which filters it hid and why.

2. The noise gate default was inaudible. Measured on 20 seconds of his own 44.1 kHz sample: pauses changed by 0.0 dB at the old values.
   Check: `NoiseGateDefaultTest` (a pause at minus 34 dBFS is left alone by the gentle preset and taken down by at least 40 dB by the default; a pause near the measured noise floor is taken down by at least 40 dB; speech-level sound is unchanged within one percent; the words match). Linux: measurement of the chosen values ran on his sample in a Python model of the same algorithm. CI: unit tests on the real processor.

3. Gap removal defaulted to minus 40 dB where he asked for minus 60 on 14 November.
   Check: `GapShorteningDefaultTest` (the default is minus 60; a two second room-tone gap is left alone by the default and cut by the minus 40 preset; the original file is unchanged). Linux: not run. CI: unit tests.
   Wording note: minus 60 is the conservative one and minus 40 cuts more, so the preset is named "Minus 40 dB preset, also removes room tone", not "gentler".

4. A refused relink said only "Relink format/duration mismatch", which names nothing he can act on.
   Check: `MultitrackSourceMessageTest` (a different rate, channel count or length each produce their own sentence; a matching file produces none). A file that cannot be read at all now gets a sentence saying its format is different or the file is unreadable, and always ends with choosing another file. The length is still refused, as he decided.

5. A missing project source was named by its internal id, one line per source, so he could not tell which file to look for.
   Check: `MultitrackSourceMessageTest` (the name is the file name, never a path or an id; one message carries the count and every not-ready name; a ready source is not listed; the message says nothing was deleted).

6. Two copies of the same filter read identically in the list, and the add list opened in declaration order rather than the order the filters run in.
   Check: `FilterOrderCopyTest` (the second copy is "Equalizer 2" while the first stays "Equalizer"; position and copy number are separate; a moved copy keeps its own number and its own settings; the add list is sorted by running order).

7. A manual file export was written next to the original file instead of the export folder he asked for.
   Check: none on Linux. The destination is now Studio Pro/Exports, the folder is created at the first real export and never when the window opens, and a folder that refuses a write falls back to the old place with the reason spoken. Nothing device-tested.

8. Models were only ever read from the app-private folder (with an Arabic subfolder), and the Studio Pro root had no Models section.
   Check: none on Linux. New downloads go to Studio Pro/Models, a copy an earlier version installed stays readable and is reused where it is, and a folder that refuses a write falls back to app storage with the reason logged. Nothing device-tested.

## Suspicions examined and dismissed

1. "A filter should resample on its own." Dismissed as a per-filter fault: no filter does resampling, and that is a planned separate pass, not a defect in any one filter.
2. "Gap removal should offer 1 to 60 second shortening options." Dismissed: minimum quiet gap plus retained quiet gap covers the range and is the more useful control; the decision is his and the window now states in words what it will do.
3. "The multiband crossover at 4000 Hz is a fault at low rates." Dismissed: it refuses with a written reason instead of producing wrong audio, and the quick row now hides it when it cannot run.
4. "The de-esser 12 kHz ceiling is a fault." Dismissed: the default S band at 6500 Hz works from 16 kHz up; only extreme settings are refused, with a reason.
5. "Multiband gain linking is unknown." Settled, not a fault: each band has a stereo link switch defaulting to linked, and linked takes the louder channel's decision and applies one gain to both.

## Build faults, where the compiler is the check

1. Three windows and one test referred to the gap preset as GapShortening.GENTLE, but it lives on the nested Parameters type, so the compile failed (CI run 47787458066, three unresolved references). Fixed to GapShortening.Parameters.GENTLE. The check is the compiler itself: :app:compileDebugKotlin fails if it comes back. Never run on a phone; caught by CI, not by anything on my Linux side.

3. `OrderRuleTest` and the new add-list order called `OrderedAudioEffects.rank` as a static member, but the rank was an instance member, so the unit-test compile failed with seven unresolved references (CI run 47790534143, commit c3c3630). Fixed by moving the rank into the companion object, where it belongs since it never reads instance state. The compiler is the check; the order test then proves the numbers.

4. The verification script asserted that the legacy recordings fallback lived inside `RecorderService`; the storage pass moved that logic into `StudioPro`, so the check failed in fifteen seconds and the job never reached Gradle (CI run 47797056077, commit 644ba7f). The check now guards the new home: the legacy folder must still be read when it is a directory, the fallback name must still be there, the app must still write into the Studio Pro recordings section, and the two legacy folder names are whitelisted for this file only. The script is run locally before every push from now on, since it takes under a second.

## Decisions recorded, not work

1. Deleting the three disabled engines (Spectral profile, SpeexDSP, WebRTC NSx): considered, costed (about twenty Kotlin files, the native speexdsp and webrtc-nsx trees, their JNI files, the verification checker and the docs), and declined by him on 7 December at 11:24. They stay disabled and are not deleted, and nothing in those files is touched. Do not reopen.
2. The all-files permission stays and keeps working; the per-folder grant plan is parked (his decision, 7 December 11:08).
3. Silero must support stereo (his instruction, 7 December 11:24). It belongs to the rate conversion pass: detection runs per channel, the pair decision is speech if either channel says speech, and the same gain is applied to both so the image never changes. If two detector passes per file prove too slow on his phone, the fallback is the louder channel at each moment, and that must be said when it happens.

2. My first version of the quick-row check asked the compatibility gate about a hand-built stage instead of one made by the app's own factory. A hand-built stage carries the compressor's settings whatever its kind, so saturation failed the stage's own validation and the check threw. CI caught it (run for 7c9c261, three failures in QuickFiltersUsableTest) and the fix was to build the probe with the app's own add(), in both the row and the test. Check: the same three tests. This is the case where a new check found a real defect in new code rather than in old code.

## Faults found and fixed on 7 December, in the stereo and rate work

1. The audition window labelled every filter that produced no stage as "(bypassed)". After the rate conversion pass a filter can also produce no stage because it cannot run at all, and calling that bypassed hides the reason. Fixed: the label now reads "(not run: <reason>)" when the plan skipped it, and "(bypassed)" only when the filter is really bypassed. Check: the plan's own `skipped` list drives the label, and `OrderedEffectsRenderTest.aFilterThatCannotRunIsNamedAndTheRestOfTheListStillRuns` fails if a skipped filter stops being announced in progress.

2. A file shared from another app was copied inside a coroutine with no failure path: if storage was not granted yet, `recordingsDir()` threw inside `LaunchedEffect` and the app would have closed. Fixed: the whole copy is wrapped, and one spoken line says nothing was imported and why, or what landed before it stopped. Check: none automated (Compose), written down here so it is not forgotten.

3. The project window refused a whole render when any filter needed another rate (`requireSupported` before rendering), while the file window had just learned to convert. Fixed: the project window now plans each clip, track and master chain the same way, converts per stage, and refuses only a filter that cannot run at all, naming it. Check: `StereoCoverageTest` and `ConversionPlanTest` cover the planning; the project path itself has no unit test of its own, which is recorded as a gap.

4. The rate round trip could land a frame short or long, and every later stage and the aligned preview compare frame for frame. Fixed by trimming or padding the end to the file's own length, and the padding is silence. Checks: `AlignedRateConversionTest` fails if the frame count changes, if the two channels come back swapped or averaged, if a short round trip ends in anything but silence, or if a long one damages the audio.

5. Suspicions that were checked and dismissed: that the four neural filters refuse stereo (they do not; each channel gets its own model through `StereoModelAdapter`); that the live capture path is mono (it keeps one engine state per channel); that `DeepFilterPcm` and `LiveDenoiseAdapter` are reachable mono refusals (neither has a caller in the application). Recorded so nobody reopens them without new evidence.

6. The rate conversion forced its result to the *source's* own frame count. On the way into a filter that is the right number, but on the way back it meant the filter's result was cut to the length it had at the filter's rate, so the stage output would have been the wrong duration and every later stage would have refused it as unaligned. Found by the two new round-trip tests on their first run (CI run 47840039277). Fixed: the caller passes the exact length the result must have, the way in keeps the duration, and the way back lands on the stage's own length. Check: `AlignedRateConversionTest` and the `framesAt` helper test.
7. The single-file filter chain announced a filter as not run and then ran it. The plan marked the step refused, the message said so, and the render loop looked the step up by item id alone, so the filter executed anyway. On a mono file a pan range threw and the whole chain failed instead of the rest of the list running; a model filter that needs another rate would have run at the file's rate. Found by `OrderedEffectsRenderTest.aFilterThatCannotRunIsNamedAndTheRestOfTheListStillRuns` on its first run (CI run 47843496980). Fixed by looking the step up only when it was not refused. The test is the check: it fails with the filter running and passes with it left out. Behaviour change, flagged: a refused filter no longer runs at all.
8. The conversion explanation was written but never spoken. The sentences existed in `ConversionPlan` and only tests ever called them, so a run that converted the audio said nothing about it. Fixed after the spoken language was settled as English: the file filter list now speaks the full explanation the first time in a session, the short line after that, the finished sentence when the conversion completes, the failure sentence with its reason, and a button speaks the full explanation again on demand. Rates are said the way a person says them (48 kHz, 44.1 kHz) instead of 48000 Hz. Checks: `ConversionPlanTest` covers full-then-short, the on-demand repeat, the finished line, and that hearing only a skipped filter does not count as hearing the conversion explanation. The multitrack project window now speaks its own project sentence before the mixed preview and before saving the mixed master, using the same session rule; every listening path in that window now speaks it too: preview EQ input and result, filter audition, hear a clip alone in two places, the clip edges preview, bouncing a clip, and hearing with one filter bypassed. The A and B plain comparison needs no sentence because it renders with no filters at all. Also fixed in the copy: one filter is said as "1 filter runs at", not "1 filter run at". Copy wording fixed after listening to it read out: when two different rates are involved the sentence no longer says the audio is converted to both at once, it says the rate each one needs.

## Faults found and fixed on 8 December, part 3 (filter list and conversion)

1. Spoken text glued numbers to the words beside them, across the filter list window and nine other screens: "up to256 blocks", "Up to3 jobs,1 GiB", "Stereo,2channels", "needs48000Hz", "requires48kHz", "compression0..8", "every100ms", "yield0LU", "Below48kHz", "have32ms", "in20ms windows", "landmarks,read-only", "Local peaks:20ms", "static0dBFS", "is5ms look-ahead", "range-100 to100dB", "more than256samples", "storage limit1GiB", "final400ms", "reused,3 rendered". A screen reader runs a number and a word with no space together, so every one of these was heard wrong. Fixed by separating them, and where a range read badly the wording now says "0 to 8" and "at or below -60 dBFS". Check: `SpokenSpacingTest` asserts the fixed wording is present and the glued wording is absent, for every one of these places, so a regression fails the build.

2. Suspicions checked and dismissed in this part: that the de-esser's wet path is 2.5 dB quieter than its input (the analysis window is the square root of a Hann window, so the overlap sum is exactly 2.0 and the division by 2.0 restores unity, which is why `DeesserTest.belowThresholdIsTransparentAndKeepsAlignment` passes at 1e-4); that the de-esser or limiter change the frame count (both emit exactly the input frame count after `finish`); that `IntervalRepair` shortens the file (it rewrites the same byte count); that a filter that changes the length can slip past the length-changing branch in `OrderedEffectsRender` (only trim, crossfade, tempo/pitch and delete change it, and all four are in that branch, with the same requirement enforced when the parameters are built). Recorded so nobody reopens them without new evidence.

3. `ConversionPlan.stages()` is planned but never called: the render path plans per stage itself. It is not a fault and it is not deleted here, but it is dead code that can drift away from the renderer without any test noticing. Recorded as a gap.

## Stage records

1. en534 was cut from commit `4e76109`, and CI read that commit red (run 47945717969: 1745 tests, six failed, one of them a real fault in the leveling code that measured the mix against the wrong scale). The fault was fixed in `a4c610c` and the check's own ceiling constant in `a184b00`; en535 was cut from `a184b00` (green, run 47950083553) and en536 from `074bdde` (green, run 47954425523). Fathi's decision on 8 December: en534 stays exactly as uploaded, no rebuild and no re-cut, nothing uploaded touched or deleted, and en535 and en536 are the approved stages. Check: none automated. The record is `docs/STAGES.md`, one row per stage with the commit it was cut from and the verdict for that commit, so the approved stage can be told from a superseded one without reopening the folder.

## The FullSubNet mask question, closed by listening

1. The doubt raised in the part 4 review was whether the FullSubNet mask is a gain in decibels, which would mean the complex multiply in `FullSubNetOffline.kt` should have been by ten to the power of that over twenty. Nothing was changed in the code while it was open. It is closed by Fathi's own listening test on 8 December: he heard four versions of the same twenty seconds, original, current code, decibels converted to linear, and the raw mask, and chose the current code. The record with every measurement is `docs/FULLSUBNET-MASK-DECISION-20261208.md`: raw mask values -0.44 to 1.05 with a mean of 0.09 are a linear mask, and the decibel reading comes out 3.52 dB louder with a peak of 1.236 instead of cleaning anything. Check: none automated, and none possible without the model and a listener. Recorded so nobody reopens it without new evidence.
