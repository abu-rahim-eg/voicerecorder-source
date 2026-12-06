# Accepted enhancement audio recovery, en74

Settings opens a recovery screen inspecting immediate enhancement cache folders
and their draft journals. Existing DraftJournal verifies working original/stage
identities and format; corrupt/missing entries report errors. User may explicitly
copy latest accepted audio to a unique recovered WAV in Recordings, after an
overrange/float warning. No cache/original deletion, no overwrite, no automatic
recovery. No pending stage, settings or full editor-session restoration. Cache
can be removed by Android, and acknowledgment/editor recreation are not covered.
The original capture stays saved independently. This is a recovery surface for
retained accepted audio, not process-death editing continuation guarantee.

200 existing host tests cover underlying journal/export safety, no new UI tests.
Compile/unit tests completed in first run but lint run hit execution timeout;
incremental full compile/test/lint rerun completed. Settings entry/wiring checked.
Actual Android cache survival, screen pixels/focus/TalkBack and recovery file
publication remain unverified. No APK/emulator/new DSP. Fixed-gain audition is
still standalone and held for user hearing approval, no integration here.
