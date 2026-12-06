# en79: Play replays completed effect previews

Audit found both denoise/enhancement PreviewControls toggled playing without
rewinding after completion. ContinuousPreview at EOF immediately stopped again;
initial ExoPlayer playback also lacked the main player's existing ended check.

Added ContinuousPreview.togglePlaying: a stopped preview whose current frame is
at the end requests frame0 before setting playback true. The two dialogs call it.
Their initial ExoPlayer path seeks0 when STATE_ENDED before play. Existing pause,
resume mid-file, explicit seek, looping and settings unchanged. No DSP edits.

Source assertions check all three connections. Compilation/JVM tests/lint are
not an AudioTrack/ExoPlayer Android runtime trial or pixel/TalkBack acceptance.
No APK/device retry or hearing-gated integration.
