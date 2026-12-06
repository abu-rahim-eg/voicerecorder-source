# Captured PCM finalization, en60

Extracted shared MP3/FLAC post-capture ownership into CapturedPcmFinalizer.
It checks valid nonempty PCM16 WAV and a distinct unoccupied output before
calling the selected exporter. Codec content verification remains the exporter's
responsibility. A returned exporter must have published a nonempty regular file
before PCM deletion is allowed. Failure retains PCM under a visible recovered
name. An explicit discard removes only this capture, not an older output.
Service interruption without discard is a retention path. Capture exceptions
remain separately logged and retained. The helper never deletes an output,
including an exporter that publishes and then reports a cleanup failure.

Seven host regressions cover successful publication ordering, encoder failure,
missing/empty output, interrupted capture, occupied output, explicit discard and
cancellation without discard. These use controlled fake exporters and do not
establish actual MP3/FLAC codec or Android capture acceptance. No process-death
recovery, UI pixels, TalkBack, device execution or APK claim.
