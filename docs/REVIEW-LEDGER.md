# Line-by-line review ledger

He asked at 08:28 on 8 December for a line-by-line review of the whole code base, not a summary. This file is that
record: one row per file read, what was found, and what was done about it. A file read with nothing wrong gets a row
saying so, so nobody reads it twice.

The rules the review judges against, all from his own words:

- Time is typed and heard in four places: hours, minutes, seconds and hundredths. The hundredths place runs 0 to 99 and
  a hundred of them make one second. No field, label or spoken line says "ms" for a time, an offset or a length.
  Filter parameters are the exception and stay in milliseconds at one millisecond, because a filter value is not a time.
- The interface is English only. No Arabic in the interface, no Arabic identifiers.
- A refusal names the reason and the numbers, never "invalid" alone.
- Everything he can hear must also be readable, and everything readable must be spoken when it changes.
- Nothing is built, nothing is delivered, and nothing is deleted without his word.

## Pass 0: the files the hundredths work itself touched

| File | Read | Found | Done |
| --- | --- | --- | --- |
| `ClockFields.kt` | yes | Nothing wrong. The fourth place runs 0 to `CARRY` minus 1, a part out of range is refused with a sentence and never clamped, and the written form is two digits per place. An hours value with more digits than an Int holds is refused rather than overflowing. | No change |
| `SpokenTime.kt` | yes | Nothing wrong. A position rounds down so what he hears is never later than the real time; a length rounds to the nearest hundredth; a zero part between two spoken parts is still said, so two hours and five seconds never sounds like two and a half hours. | No change |
| `ClockPosition.kt` | yes | Nothing wrong. The reading is clamped inside the start and end boxes, the span is never zero, and the spoken line gives both the number from the start box and the same point from the start of the file. | No change |
| `ui/ClockBoundField.kt` | yes | Nothing wrong in the field itself. Both fields apply on the fourth part, refuse a value the caller rejects, and re-show a value changed from anywhere else. | No change |
| `ui/AudioEditListDialog.kt` | yes | Two faults, both from the hundredths change before the pause: a second `val view` declared beside the one already there, so the file did not compile; and the split custom action still called `split.toLong()` on a value that had been renamed, so it would not compile either. | Both repaired: the duplicate line is gone and the action splits at the typed hundredths offset through `TrimPlan.msToFrames` |
| `ui/GapShorteningDialog.kt` | yes | Three time settings were still sliders in milliseconds: minimum quiet gap, retained quiet gap and the fade at each cut edge. | All three are typed four-part fields with the same limits as `GapShortening.Parameters.validate`, and each refusal names the limit and the other value it depends on |
| `ui/LandmarkPanel.kt` | yes | Two time settings were still sliders in milliseconds: minimum silence and the peak window. | Both are typed four-part fields with the same limits as `WaveformLandmarkList.Settings` |
| `ui/SpectralNoiseControls.kt` | yes | Five time settings were sliders in milliseconds and four readouts printed raw milliseconds, including the two candidate lines and the applied-profile line. | The five are typed fields; the readouts speak positions and lengths in hundredths |
| `ui/MultitrackDialog.kt` | yes | Five typed fields still took free text: insert silence, crossfade time, gap, go to time, and the two select-by-times fields. Their hints told him to type "500ms". | All six are four-part fields, and the hint lines describe the four places instead of milliseconds |

## Findings waiting for their own pass

| Where | Finding | State |
| --- | --- | --- |
| `GoToTime.kt`, `ui/GoToTimeDialog.kt` | The step units are hours, minutes and seconds only, and `format` prints whole seconds, so this window cannot move by hundredths and never shows them. That breaks his four-place rule in the one window that is only about a time. | Open |
| `ui/FileTrimPanel.kt` | Two lines print raw milliseconds: the kept length as `keptMs ms`, and the step buttons as `ms ms`. | Open |
| `WavIO.kt` | `parse` accepts only encodings 1 and 3. A WAV written as `WAVE_FORMAT_EXTENSIBLE` (0xFFFE), which is what REAPER, Audacity and most 24-bit recorders write, is refused as an unsupported encoding even when its real format is plain PCM or float. | Open |
| `ui/SelectionEditDialog.kt`, `ui/RepairIntervalControls.kt`, `ui/GapStageControls.kt` | Time interval start and end, repair interval start and end, the chain minimum quiet gap and the chain gap edge fade are still sliders in milliseconds. | Open |
