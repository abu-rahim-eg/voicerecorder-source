# en83 approved fixed gain and original sample-peak match

Operation: Recordings > WAV options > Enhancement draft. Denoise/EQ off unless
chosen. Fixed gain checkbox reveals numeric dB, starting0; positive/negative,
finite gain whose multiplier is float-representable. No imposed6dB default or
arbitrary user gain range; enormous gain producing nonfinite output rejected.
Sample-peak-match checkbox independently opt-in; runs after gain and can undo
that intended gain. Whole-file max absolute sample across both channels, single
linked multiplier original peak/current result peak. Silent original→zero,
both silent→unity, silent current/non-silent reference rejects explicitly.
No limiter/LUFS/perceived loudness/truepeak normalization. Fixed float rounding
can differ slightly from exact target. Float overrange preserved; hardware
playback clamps, separate save requires existing overrange confirmation.

Render current chain, listen Original/Chain result or Gain A/B/Peak match A/B,
then Save separate final copy. Any setting edit invalidates save until rerender.
No original mutation. Rate/channels/frame count kept. Both controls are only
within WAV enhancement, not capture or arbitrary compressed import. New requested
multiple positionable per-stage normalization is separate pending design, NOT
implemented by this final original-peak option.

4new level tests: linked gain/overrange, samplepeak after prior gain, silence/
invalid numeric gain, cancellation/occupied output.209host tests/compile/lint
passed after initial run interrupted in lint, rerun50s. No APK/device attempt,
actual pixels/playback/TalkBack/Android acceptance unverified.
