# Review passes

Each pass is separate, named, and says what it covered and what it found. A pass that finds nothing is written down too, so nobody repeats it.

## Pass 1: every spoken or written message against what the code actually does

Covered, on 7 December, every message added or changed in this pass:

- the recordings-folder line and the fallback note on the Files screen;
- the three order-rule messages (landing position, out-of-order warning, move result);
- the copy-number messages (added as number N of M, moved to number N of M);
- the preset messages (saved, opened, missing filters, refused save, deleted);
- the missing-source messages (one counted message, the per-source status line, the relink button, the relink preview, the refusal with the exact difference);
- the multi-file import messages (per-file progress, final count, per-file refusal, stopped).

Findings:

1. The fallback note named the older folder by its bare name, so for models it read "the older folder models is used instead", which tells a listener nothing. Fixed: the note now gives the full path of the folder it fell back to.
2. Everything else matched what the code does. Checked in particular: the preset message says the restored list is not kept until Apply, which is true because the editor holds changes locally until Apply; and the multi-file message says sources stay read-only, which is true because the copy reads the provider stream and never writes to it.

Not covered by this pass: messages in windows this pass did not touch.

## Pass 2: every place a project source is named to him

Covered: the multitrack window and the relink path. The internal source id used to appear in the status lines, the relink buttons and the relink preview title.

Findings: after the change, no window prints a raw source id. The only remaining reference output is the old path, which is useful and stays. A search of the interface sources for a source id inside a text element finds four places, all of them now showing the file name or the path.

Not covered: anything outside the interface sources, such as a log line he could read in diagnostics. Those still carry ids, which is correct for a log.

## Pass 3: the same class of fault elsewhere, a refusal that names nothing

Covered: every refusal and error message in the application sources that a person can actually reach, found by searching for `require(...)` with a short message, `error("...")` and `IllegalStateException("...")` across `app/src/main`.

Findings:

1. Batch processing refused a repeated file with "Duplicate batch input". It now names the file and says to remove the extra copy.
2. Clip edge editing refused impossible values with "Clip edges are not valid". It now says which part is wrong with the real numbers: a positive length and rate, a start that is not before the beginning, an end that is after the start, and an end inside the clip with the clip's own length in seconds.
3. Left as they are, on purpose: messages that are internal invariants a person cannot reach, such as an unaligned audio block, an unknown bundled model, an unknown filter id, a duplicate rule id and an unsupported export codec. They go to the log, not to him, and rewriting them would only make the log longer.
4. Every other message already names the reason or the range, for example the track is locked, choose 1 to 100 files, the amount must be 3 to 30 dB, and the end must be after the start with both times given.

Check added: `MessageClarityTest` fails if a repeated batch file stops being named, if an impossible clip length stops giving its numbers, or if a kept part past the end stops saying how long the clip is.
