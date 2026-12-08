# FullSubNet mask convention: the decision, and the numbers behind it

Decided by Fathi on 8 December 2026 at about 3:55 in the morning, after listening to four samples of the
same twenty seconds of his own recording, one after another. His words: he listened to all four and said
"اعتمد دي" ("adopt this one") while answering for the second sample, the mask exactly as the code applies
it today.

**Decision: the mask handling in `FullSubNetOffline.kt` stays exactly as it is.** The mask is multiplied
into the spectrum as a complex number after the adapter's own recovery of the value, with its clamp at
±9.9. There is no conversion from decibels to a linear factor, and the clamp is not removed. No code in
the FullSubNet path was changed for this, before or after the listening.

The doubt this closes was recorded during the part 4 review: if the recovered value were a gain in
decibels, the multiply should have been by ten to the power of that over twenty, and a mask of zero would
have silenced a bin instead of leaving it. That was a question for the user, not a repair, because the
mask convention cannot be settled from the code alone.

## The four samples

All four are the same twenty seconds: 0:30 to 0:50 of `Fathi_voice_sample_20261201-144659_111s_44k_stereo_16bit.wav`,
converted to 16 kHz mono float for the model's working rate. Same filter (FullSubNet alone, wet mix 100),
same pipeline otherwise: centered 512-point periodic-Hann STFT with 256-sample hops and reflected edges,
utterance-level magnitude mean for the fullband stage, 32 features per bin with their own utterance mean
for the subband stage, two-frame lookahead on the mask, weighted overlap-add synthesis. The only
difference between samples 2, 3 and 4 is what happens to the mask.

Each delivered file was MP3 at 320 kbps mono, 402,525 bytes, 0.40 MB, 20.00 seconds. The WAV masters are
kept at `/tmp/fsn/sample-original.wav`, `sample-current.wav`, `sample-dbA.wav` and `sample-raw.wav`.

| Sample | Mask handling | Overall | Quietest fifth | Loudest fifth | Peak |
| --- | --- | --- | --- | --- | --- |
| 1 original | none, no processing | -24.13 dBFS | -50.39 dBFS | -18.32 dBFS | 0.813 |
| 2 current code | complex multiply by `mr = -10 ln((10-a)/(10+a))`, clamp ±9.9 | -24.34 dBFS (-0.21) | -66.12 dBFS (-15.73) | -18.69 dBFS (-0.37) | 0.823 |
| 3 decibels to linear | the same multiply by `10**(mr/20)` | -20.61 dBFS (+3.52) | -47.80 dBFS (+2.58) | -14.80 dBFS (+3.52) | 1.236 |
| 4 raw mask | the model's own two numbers, no transform and no clamp | -30.37 dBFS (-6.24) | -72.14 dBFS (-21.76) | -24.71 dBFS (-6.40) | 0.411 |

Quietest and loudest fifth are measured on the same 100 ms blocks of the original in every column, so the
three columns are read against the same parts of the recording. The peak is the largest absolute sample.

## Why the numbers support the choice

The raw mask values on this recording run from -0.44 to 1.05 with a mean of 0.09. That is the shape of a
linear mask, not of decibels: a decibel mask that leaves most bins alone would sit near zero and reach far
below it for the bins it removes. Reading those numbers as decibels is what sample 3 does, and it comes out
3.52 dB louder overall with a peak of 1.236, meaning it pushes the result past full scale instead of
cleaning it.

Sample 2, the code as it stands, takes the quietest fifth down 15.73 dB and the loudest fifth down 0.37 dB,
which is the shape of room being taken away while the speech stays. Sample 4 takes the room down further
(21.76 dB) but pulls the speech itself down 6.40 dB with it.

Nothing here is a device test: the model ran on a host, and Android memory, speed and listening acceptance
remain open, as the model's own provenance file says.
