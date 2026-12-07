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
