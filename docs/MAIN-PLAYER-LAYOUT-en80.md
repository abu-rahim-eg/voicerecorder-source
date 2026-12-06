# en80: main player transport placement and enhancement playback errors

Main player's EQ/export/continue tools now live inside a weighted scrolling
column. Time/error/loop/restart/slider/play/pause/seek controls follow outside
that scroll area, separated by divider, inside height-bounded content. Existing
seek interval picker, repeat-on-hold, restart, looping and EQ controls preserved.
No reuse of simplified preview controls that would remove interval selection.

Enhancement initial/file playback now registers an explicit ExoPlayer error
listener. On decoder/playback error it shows errorCodeName and a read-only
original-unchanged diagnostic notice, and logs full exception. Listener removed
on disposal. ContinuousPreview's separate failure callback remains unchanged.

Source wiring/compilation/JVM/lint only. Android pixels, layout on small screens,
large fonts, landscape, focus order, TalkBack and actual playback unverified.
No new device attempt or APK build authorized. Treat these as source changes,
not visually accepted or runtime ready functionality. Hearing gates unchanged.
