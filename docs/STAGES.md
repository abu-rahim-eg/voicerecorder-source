# Stage records

Every uploaded stage is cut from one commit, and a stage is only approved when that commit is green in CI.
The run ledger with the full reading of each run is `docs/CI-RUNS.md`; this file records, per stage, the
commit it was cut from, the verdict for that commit, and whether the stage is the approved one.

A stage cut from a commit that later turned red is **not** rebuilt and **not** re-cut. It stays in the
stages folder exactly as it was uploaded, nothing uploaded is overwritten or deleted, and the row here
says which stage is the approved one instead.

| Stage | Cut from | Verdict for that commit | Approved |
| --- | --- | --- | --- |
| en534 | `4e76109` | failure, run 47945717969: 1745 tests, 6 failed | no, superseded by en535 and en536 |
| en535 | `a184b00` | success, run 47950083553: 1746 tests, lint and source check passed | yes |
| en536 | `074bdde` | success, run 47954425523 (read at the time; the status ref keeps only the newest run, so the log is no longer on hand) | yes |

## en534

en534 was cut from commit `4e76109` ("Write the build instructions, and ship the packager with them") at
2026-12-07 23:34 UTC. CI read that commit red at 01:35 the next morning: the whole suite ran for the first
time and six tests failed. One of the six was a real fault in the leveling code, which measured the mix
level against the wrong scale, so the mix could be set from a number that did not describe the audio. The
other five were a stale test of mine, three number-and-word joins the spacing pass had missed in the
loudness summary, and a test that needed the native meter.

The leveling fault was fixed in `a4c610c` ("Measure the mix level against full scale, and repair what the
run found") and the check's own ceiling constant in `a184b00`. `a184b00` is the first green run of that
night's work and is what en535 was cut from; en536 was cut from `074bdde` on top of it.

Fathi's decision, 8 December: en534 stays exactly as it was uploaded. No rebuild, no re-cut, nothing
uploaded touched or deleted. The approved stages are en535 and en536.
