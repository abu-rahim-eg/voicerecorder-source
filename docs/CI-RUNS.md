# CI run ledger

The CI status channel keeps only the newest run, and the access token cannot list runs through the GitHub API.
So every run that is read is written down here, one row per read, and nothing is reported as green unless its row
says green with the run id and URL.

How a run is read: fetch `ci-status` from `abu-rahim-eg/voicerecorder-source`, read `last-run.json` (result, commit,
run id, run url, written_at) and `last-run-log.txt` (the tail of the Gradle output), then add the row here.

| Read at (EET) | Commit | Result | Run id | What the log showed |
| --- | --- | --- | --- | --- |
| 2026-12-07 ~11:12 | d9f51df | failure | 47785089274 | Kotlin compile stopped at three unresolved references to the GENTLE constant in the gap/noise-gate defaults. |
| 2026-12-07 ~11:18 | dbb3160 | failure | 47787458066 | Same three compile lines; the diagnostic step added in that commit did run and wrote the log to the status branch. |
| 2026-12-07 11:28 | 7c9c261 | failure | 47788463656 | 1646 unit tests ran, 3 failed in QuickFiltersUsableTest; cause was a probe stage built by hand instead of through the app factory. Fixed in 5758ed8. |
| 2026-12-07 12:08 | c3c3630 | failure | 47790534143 | Unit-test compile stopped: OrderRuleTest called the order rank as if it were a static member, seven unresolved references. Fixed by moving the rank into the companion. |
| 2026-12-07 12:08 | 644ba7f | failure | 47797056077 | Job stopped in fifteen seconds with no Gradle log: the English-and-retention check asserted that the legacy recordings fallback still lived inside RecorderService, and it had moved to StudioPro. The check now guards the new home and still requires the old folder to be read. |
| 2026-12-07 | a97e6df, f73f530, c900d97, d61a9d0 | superseded | - | Cancelled or overtaken by the newer push once one run per branch was set; the newest commit carries the verdict for their code. |
| 2026-12-07 12:36 | ad784b2 | failure | 47800419192 | Application code compiled and lint ran; the unit-test compile stopped on one line: the new missing-source test built a project without its required tracks list. Fixed in f0a3e80 with named arguments. |
| 2026-12-07 14:02 | 5fe4b5b | **success** | 47814333513 | Green: Kotlin compiled, 1673 unit tests passed, lint passed, BUILD SUCCESSFUL in nine minutes forty-eight seconds. Two test expectations were corrected in this commit (the first copy of a filter keeps the plain name; an added filter lands at its rank without moving the rest). This is the first green commit of the pass. |
| 2026-12-07 13:12 | d1e3c5d | failure | 47805831751 | Application code compiled and 1672 unit tests ran; 7 failed in PersistentModelStoreTest because the model folder became an English one and that test still named the Arabic folder for the write path. Fixed in 05ce1b4: the English folder is the write target, the Arabic folder in the same root is still read and reused, nothing is created when a verified copy already exists, and the test now covers the old folder being read. |
| 2026-12-07 14:44 | bfdc2a3 | failure | 47820922637 | The build stopped on one compile line in the new conversion plan: it named the compatibility check `OrderedAudioEffectsCompatibility`, and the object is `OrderedEffectsCompatibility`. Nothing else was reached. Fixed in 3f46cf0. |
| 2026-12-07 15:02 | 3f46cf0 | failure | 47823142001 | Kotlin compiled, lint ran, 1697 unit tests ran and 3 failed: both AlignedRateConversion tests and one ConversionPlan test. The conversion handed its preparation a file that already existed, and the conversion refuses to write over an existing file; one explanation expectation looked for 48 kHz where the sentence says 48000 Hz. Both corrected in the next commit. |
| 2026-12-07 | 413ca68, c700e91, c1e8d0f | superseded | - | Overtaken by later pushes on the same branch; the newest commit carries the verdict for their code. |
| 2026-12-07 15:14 | 9f245e8 | **success** | 47826289269 | Green: Kotlin compiled, the whole unit-test suite passed (1697 tests, the same count the previous run reported), lint passed, BUILD SUCCESSFUL in eleven minutes twenty-five seconds. This commit carries the rate conversion pass running inside the filter list, the share-sheet import, the saved placement choice, the mono wording pass, review pass 4, and the corrections from the two red runs before it. |
| 2026-12-07 15:32 | f0de578 | failure | 47829856371 | Kotlin compiled, lint ran, 1700 unit tests ran and one failed: MultiImportSummaryTest counted how many times the sentence says "files were not copied" and expected zero while the same test expected the sentence to be there. The assertion was wrong, not the message; corrected in the next commit. |
| 2026-12-07 | b09dc3b | superseded | - | Ledger row only, overtaken by the next push; the newest commit carries the verdict for its code. |
| 2026-12-07 15:47 | dd1dd5b | failure | 47833553237 | Compile stopped on one line in the project render pre-check: the lambda in the skip loop used `c` where the parameter is implicit. Fixed in the next commit. |
| 2026-12-07 16:11 | 120818d | **success** | 47837413519 | Green: Kotlin compiled, the whole unit-test suite passed (1700 tests), lint passed, BUILD SUCCESSFUL in seven minutes fifty-two seconds. Carries the one-message multi-file import summary, the project window converting each stage to its own rate, and the corrected room dereverb rate sentence. |
| 2026-12-07 16:29 | d2a9dbc | failure | 47840039277 | Kotlin compiled, lint ran, 1703 unit tests ran and 3 failed: the two new round-trip length tests and the Silero 8 kHz plan test. The length tests found a real defect: the conversion forced the result to the *source's* frame count, so converting a filter result back would have produced the wrong duration. The plan test expected two stages where a conversion in and back is three. Both fixed in the next commit. |
| 2026-12-07 | c5e3ba1 | superseded | - | Ledger row only, overtaken by the next push. |
| 2026-12-07 16:46 | 46ffa23 | failure | 47843496980 | Kotlin compiled, lint ran, 1705 unit tests ran and 1 failed: `OrderedEffectsRenderTest.aFilterThatCannotRunIsNamedAndTheRestOfTheListStillRuns`. It found a real defect: the render announced a filter as not run and then ran it anyway, so a pan range on a mono file threw instead of being left out. Fixed in the next commit; the test is its check. |
| 2026-12-07 17:02 | 38aa5fd | failure | 47846493008 | Main source compiled and lint ran, then the test source failed to compile: `AlignedRateConversionTest.kt:141` used `CancellationException` without importing it. My own mistake in a test I added that run; the import is added in the next commit. |
| 2026-12-07 17:19 | 61b7d87 | success | 47849990511 | BUILD SUCCESSFUL in 8m 11s: Kotlin compiled, the English source checker passed, lint ran (lintDebug) and the unit test task ran with no failures. Contains the two real repairs (the rate conversion taking the length it must produce, and a refused filter no longer running), the conversion explanation spoken in English, and five new checks. |
| 2026-12-07 17:38 | 69f37e7 | success | 47854223387 | BUILD SUCCESSFUL in 9m 32s: the project window's conversion sentence compiles and the whole suite plus lint stayed green. |
| 2026-12-07 17:52 | 77c49b7 | success | 47857267482 | BUILD SUCCESSFUL in 9m 40s: the corrected conversion wording compiles and the suite plus lint stayed green. |
| 2026-12-07 18:07 | d0f423a | success | 47860346957 | BUILD SUCCESSFUL in 12m 24s: every listening path in the project window that speaks the conversion sentence compiles and the suite plus lint stayed green. |
| 2026-12-07 18:26 | 731dd92 | success | 47863827153 | BUILD SUCCESSFUL in 11m 13s: the two new project checks (a refused filter stops the render and is named with nothing written, and the project counts its clip, track and master filter lists) pass with the suite and lint green. |
| 2026-12-07 18:44 | 14ac153 | success | 47867701930 | BUILD SUCCESSFUL in 9m 25s: pass 5 written down in docs/REVIEW-PASSES.md, suite and lint green. |
| 2026-12-08 00:26 | a039893 | **success** | 47934092854 | BUILD SUCCESSFUL with the whole unit suite green (1734 tests) after the part 1 and part 2 repairs and the spoken 24-bit refusal. |
| 2026-12-08 01:01 | 0db954c | failure | 47940082858 | Failed in twelve seconds, before Gradle: the English source checker read `SOURCE-SHA256.json` from the repository root, and this commit had just removed that file from the tree, so the checker stopped with a missing file. My own doing. Fixed in the next commit: the checker now inspects the files git tracks when no manifest sits beside the tree, refuses to pass with nothing inspected, and fails if a keystore or `local.properties` appears either way. |

## Rule from here on

Read the run for the commit at HEAD, write its row here, and only then build a checkpoint or report a green commit.
A checkpoint is only ever cut from a commit whose row here says green.
