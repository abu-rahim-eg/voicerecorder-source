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
| 2026-12-07 | a97e6df, f73f530, c900d97 | pending | - | Queued behind each other; the verdict for the newest of them covers the code of all three. |

## Rule from here on

Read the run for the commit at HEAD, write its row here, and only then build a checkpoint or report a green commit.
A checkpoint is only ever cut from a commit whose row here says green.
