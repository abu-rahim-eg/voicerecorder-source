# Drive stages

Folder: "Studio Pro - 2026-12-18", id 1DDV8aQXZgARo9AIcPXu-Ti5K5qeDUeUX, account fathy.mohamed00@gmail.com.

## The rule for how often

One stage per hour at most, cut from the newest green commit, or one stage at a meaningful closing point: a block of
review finished, or a large fault repaired. Anything more urgent than that goes in the log, not in a new zip. The
manifest and the log are uploaded with the stage itself, never on their own.

The owner asked for this on 20 December at 01:38 after four stages went up in under three hours.

## How a stage is made

1. Take the commit that the CI ledger marks green, never a working tree.
2. `git archive <commit> | tar -x` into an empty directory, so the file list is the commit's own tree.
3. Zip that tree with the directory entries, and hash every file into a manifest beside the zip, not inside it.
4. Read the zip back and hash every entry against the manifest. No mismatch, or the stage is not uploaded.
5. Upload the zip, the manifest, a FULL-DETAILS text and the log entry together.
6. Record the commit, the run id and the verdict in FULL-DETAILS.

## Stages

| Stage | Commit | Verdict | Zip bytes | Zip SHA-256 (first 8) | Note |
| --- | --- | --- | --- | --- | --- |
| en545 | 3697d56 | run 50543761512 green | 21,387,419 | d0cb7b3f | trim panel labels in the four places |
| en546 | 5b22486 | run 50547875076 green | 21,396,284 | e3e5348f | one box per trim edge, spoken failures and results |
| en547 | 5281ab5 | run 50549324128 green | 21,396,870 | c4e518c2 | playback failures in words, not codes |
| en548 | 1a77c61 | run 50553455693 green | 21,398,741 | b5be74da | times typed and spoken as times in the multitrack |
| en549 | bf62c31 | run 50561209656 green | 21,403,594 | 7313baea | refusals as times, no diagnostics, levels in words |
| en550 | 2f86353 | run 50567332916 green | 21,406,612 | 6527dde1 | capture state answered at once, saved line everywhere, no decimals on speaking lines |

| en551 | 5d2b2dd | run 50573435345 green | 21,412,905 | b6a48824 | delete and rename say they worked, peaks and rates in words, every project-window outcome spoken |

| en552 | 70b3d6b | run 50580565228 green | 21,417,243 | 5439e059 | clip mute told the truth, level and track reports in whole numbers, EQ in half steps |

| en553 | 1a9e931 | run 50586414318 green | 21,419,459 | 65bb58a7 | loudness, ducking and render lines in words, pitch in quarters, ducking fields spoken |

| en554 | 0c98083 | run 50592296751 green | 21,424,209 | 44935d1e | spec values in words, preview buttons answer, the gate written down |

| en555 | c9de8a9 | run 50595793563 green | 21,525,009 | f754fa42 | damaged project files say what happened, auto-mix levels in words, the widened gate |

| en556 | b9e8b14 | run 50600931207 green | 21,531,153 | d9e9099a | every refused setting names its field and says nothing was changed, de-esser and limiter in words |

| en557 | 8db96bf | run 50606698223 green | 21,533,409 | e304224f | filter block refusals, rate conversion and pan range in words, a rate said as kilohertz or hertz |

| en558 | f0223d1 | run 50613462134 green | 21,536,730 | f86f0abc | a tool's required sample rate said in words, the spacing pins checked against their sources |

| en559 | 3aacc95 | run 50620601735 green | 21,538,135 | 04414e82 | every spoken sample rate in words, gap and gate summaries in decibels |

| en560 | 7c737fe | run 50624673922 green | 21,539,149 | 48da81e5 | every spoken level in decibels, no decimals in the noise search, the trim panel with minus |

en544 and earlier are recorded in the log entries beside them in the same folder.

| en561 | ec6aee7 | run 50633591563 green | 21,514,671 | affc2af9 | the EQ ratio in the app's own form, rule 9, the counted review ledger |

| en562 | 2d25454 | run 50640647376 green | 21,517,252 | f211e14f | every spoken unit in words, loudness units not LUFS, rule 10 |

| en563 | 714e44f | run 50648621882 green | 21,519,922 | 4edb302c | every audio-core refusal in words, rule 11 in the gate |
