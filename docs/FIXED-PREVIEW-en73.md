# Fixed-bottom preview controls, en73

Denoise and partial enhancement now separate scrollable settings from the shared
preview transport strip in a bounded vertical dialog layout. Control strip is
outside settings scroll content, below a divider. Filename/time/percent/seek,
playback/repeat/restart and loop remain the same controls. No DSP or file-flow
change. This closes the source placement gap noted in en68, not device proof.

200 existing JVM tests, compile/lint pass. Actual small-screen/landscape/large-font
pixels and keyboard/TalkBack focus still have not been inspected on Android.
Space constraints may need adaptation after device inspection; do not call the
layout visually accepted. No APK or renewed emulator attempt.
