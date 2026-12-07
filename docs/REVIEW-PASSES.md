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
