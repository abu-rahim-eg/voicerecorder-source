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

## Pass 4: stereo and mono, in the filters and in every window that mentions them

Covered, on 7 December, by reading the source: the channel handling of every filter kind in the ordered list, the
neural channel adapter, the capture-time denoise path, the listening path used before a filter is applied, the
playback channel selection, and every window text that says mono.

Findings:

1. All 28 filter kinds accept a stereo file. Four model cores read one channel (DeepFilterNet, FullSubNet, GTCRN and
   Silero); `StereoModelAdapter` gives each channel its own model, joins them back, and refuses the result if a
   channel comes back at a different length or format. Nothing is averaged and nothing is crossfed.
2. Balance and pan range need a stereo file, which is the opposite complaint, and the mid and side options of the
   limiter and the de-esser need one too. No filter refuses stereo.
3. The only mono-only code is `DeepFilterPcm` and `LiveDenoiseAdapter`, and neither is called by anything in the
   application: one is an unused adapter, the other a qualification harness for live engines that are not connected.
   The live capture path that does exist, `DenoiseCaptureSession`, keeps a separate engine state for each channel.
   Nothing a person can reach refuses stereo, so nothing there was changed.
4. Ten places in the windows said a filter needs a mono file, or that the rate cannot change. All were wrong after
   the conversion pass and all were corrected: the filter list window, the speech denoise window, the Silero settings,
   the DeepFilter settings, both model descriptions in the models window, the two lines of the installed model
   catalogue, the per-filter note in the list editor, and the mono conversion window with its menu entry.
5. The same search was run for every window that says a filter needs a particular rate. One more was wrong: the
   neural room dereverb said it requires a 44.1 kHz file with no resampling. It now says it runs at 44.1 kHz and a
   working copy is converted there and back. The rate lines that stayed are export and encoder limits (MP3, FLAC,
   Opus), parameter ranges that must fit the file, and the two disabled engines' own contracts.
6. The mono conversion window is now called what it is: optional. It says every filter already works on a stereo
   file, that it averages the two channels into one, and that a stereo file loses its stereo. The window is kept.

Check added: `StereoCoverageTest` fails if any filter kind starts reporting a channel or stereo complaint on a stereo
file, or if the conversion plan starts skipping a filter because of its channel count.

Not covered by this pass: nothing ran on a device, no audio was heard, and the two disabled live engines were not
exercised.

## Pass 5: the conversion explanation, read out loud (7 December, after the spoken language was settled as English)

Scope: every sentence the app says about converting the audio for a filter that only runs at another rate, and every
place those sentences are spoken.

What the copy now says, as it reads with one filter at 48 kHz from a 44.1 kHz stereo file:
- Before the run, the first time in a session: "This file is 44.1 kHz stereo. 1 filter runs at 48 kHz, so I convert a
  copy of the audio to 48 kHz, run it there, then convert the result back to 44.1 kHz. Your file is not changed, and
  the conversion adds one resample in each direction."
- Before the run, after that: "I will convert to 48 kHz and back to 44.1 kHz; your file is not changed."
- When it finishes: "Conversion finished: the result is back at 44.1 kHz stereo, and your file is not changed."
- When it fails: "Conversion failed, so no filter ran and nothing was written. Your file is unchanged. Reason: ..."
- A filter that cannot run at all is added to all of those as one sentence: "Not run: 1 filter: <name> (<reason>)."

Findings and what changed:
1. The sentences existed and nothing in the app called them. Every caller was a test. The file filter list and the
   project window now speak them.
2. Rates were written as numbers, "48000 Hz". They are now said the way a person says them: "48 kHz", "44.1 kHz",
   "16 kHz", "8 kHz".
3. With one filter the sentence said "1 filter run at". It now says "1 filter runs at".
4. With two filters at different rates the sentence said the audio is converted "to 16 kHz and 48 kHz", as if one
   conversion reached both. It now says "to the rate each one needs", and the short line says the same.
5. The project window needed its own sentence because each clip list, track list and master list can need its own
   conversion, so it counts them together and says "Your project is not changed" instead of "Your file".

Where it is spoken: the file filter list before a preview or a save, on success, on failure, and from a button that
speaks the full explanation again; the project window before the mixed preview, before saving the mixed master, and
before every listening path that renders filters (preview EQ, filter audition, hearing a clip alone in two places,
the clip edges preview, bouncing a clip, hearing with one filter bypassed). The A and B plain comparison speaks
nothing because it renders with no filters at all.

Check added: `ConversionPlanTest` covers full then short, the repeat on demand, the finished line, the singular, the
two-rate wording, and that hearing only a skipped filter does not count as hearing the conversion explanation.

Not covered by this pass: nothing ran on a device, no audio was heard, and the sentences have not been listened to
by a screen reader. The words are the ones above, nothing more.

