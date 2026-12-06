# VoiceRecorder codec and local-engine research
23 November 2026. Research only, no new codec/model integrated.

## Recommendation

Prioritize codec infrastructure and a small speech-detection trial before heavy denoise/separation integration. FLAC can use the Android encoder path but still needs an actual supported encoding configuration, output-container implementation and device trial. MP3 needs an external encoder; do not relabel AAC as MP3. Silero VAD is a plausible first ONNX trial because its real wrapper controls are inspectable, but no Android performance or listening claim is established. dereverb-room is materially heavier and has GPL-3.0 model terms, so it requires its own architecture/license/latency review.

## Codec findings

- Android's official table lists FLAC encoding from Android 4.1 and decoding from Android 3.1, mono/stereo, up to 48 kHz in its documented support. It does not list an MP3 encoder, although MP3 decoding is supported. Device-specific additional codecs may exist; query, do not assume.
- MediaCodec documentation recommends selecting an encoder for the requested MediaFormat through MediaCodecList, because arbitrary default profiles can reject a sample format or silently choose unsuitable properties. A returned codec is not proof of a valid recorded file.
- Candidate MP3 route: LAME through a narrowly scoped JNI encoder, not an unverified wrapper binary. Owner download page currently states release 4.0 and source-only distribution. The package archive, exact release checksum, ABI build, exported controls and license files still need pinning/verification before integration.
- LAME owner license page identifies LGPL conditions and separately warns that its older mpglib decoding component is GPL. Do not assume all bundled source has one license or compile an unneeded decoder casually. Encoding controls should be derived from the pinned source API, not guessed from another wrapper. No binary/model downloaded in this research step.

## Silero VAD

- Owner repository describes 8 and 16 kHz support, ONNX and PyTorch paths, local inference and required custom I/O/wrapper adaptation for non-Python use.
- Actual license file says MIT. The repository presentation also includes a CC BY-NC badge string despite describing MIT; this inconsistency must be resolved against the exact pinned revision and selected model artifact before packaging, not flattened into a blanket license assurance.
- Inspected wrapper exposes threshold, minimum speech/silence durations, maximum speech duration, speech padding, negative threshold and splitting behavior. The model framing/state/context is version-specific; not every historical window-size argument remains a freely adjustable model input.
- Official Android ONNX Runtime documentation offers Java/Kotlin AAR integration. Its example uses latest.release, which is not appropriate for a reproducible app: choose and verify an explicit compatible version and ABI set before adding it.
- Pending: exact selected model revision/hash/bytes/license, explicit runtime version, streaming resampling/state handling, Android memory/latency and audition clips. VAD detects speech intervals, not a particular speaker or denoises a voice.

## dereverb-room

- Owner model card describes 29.4M parameters, mono Band-Split RoFormer and an ONNX graph between STFT/iSTFT. The fp16 model card lists 60,241,089 bytes and SHA256 99797e086a71d1cb57d50f3b5be93dcb7c89c49d1537c60487a488a24aaee9ee.
- Card says GPL-3.0 for converted checkpoint, although architecture code includes MIT provenance. Model and wrapper license are separate. Personal use does not make provenance or notice requirements disappear.
- Card describes one 384,000-sample/44.1 kHz segment, roughly 8.7 seconds, per mono run. This is not a promise of small Android RAM use or immediate live preview. STFT/inverse transform, overlap/windowing and resampling must be matched and tested; simply splitting input arbitrarily is not a valid port.
- Pending: exact library/model/runtime revisions, Android supported operators and fp16 handling, memory peak/latency, overlap reconstruction and user listening samples. No claim it is ready for this app.

## Constraints and next work

All new DSP requires original or properly licensed audition input, before/after samples and user approval before integration. Current app has no ONNX runtime or model manager. Do not add engine names with non-working buttons, silently download unverified weights, or restore another project's source/models. Only source-level app lifecycle work has been added so far.

This is a preliminary implementation brief, not a completed comparison of every requested denoiser. SpeexDSP, WebRTC NS, GTCRN, NSNet2, DFN3 and FullSubNet still need exact-version control/license/model verification. No speed benchmarks were run, and no Android runtime qualification is available.

## Source ledger

Official platform reference, fetched 23 November 2026:
- Android supported media formats: https://developer.android.com/media/platform/supported-formats
- MediaCodec configuration and encoder selection: https://developer.android.com/reference/android/media/MediaCodec

Official owner pages/source, fetched 23 November 2026:
- LAME project: https://lame.sourceforge.io/
- LAME source-only/current release page: https://lame.sourceforge.io/download.php
- LAME licensing notes: https://lame.sourceforge.io/license.txt
- Silero owner README: https://github.com/snakers4/silero-vad
- Silero exact license text: https://raw.githubusercontent.com/snakers4/silero-vad/master/LICENSE
- Silero current wrapper source: https://github.com/snakers4/silero-vad/blob/master/src/silero_vad/utils_vad.py
- ONNX Runtime Android installation: https://onnxruntime.ai/docs/install/
- dereverb model card: https://huggingface.co/audiojs/dereverb-room

Evidence is owner documentation/source and model card, not independent device benchmarks. Current branch pages are mutable; explicit artifacts/revisions must be pinned before implementation. A raw ONNX Runtime license URL fetch failed and was not treated as verified license evidence.


## Additional denoiser source inspection

- SpeexDSP owner header exposes denoise enable, maximum noise attenuation in negative dB, AGC enable/target/increment/decrement/max gain, VAD controls and echo-related controls. Header requires one preprocessing state per channel and 10-20 ms frames. Echo-state controls require an actual echo-canceller state; they are not automatically a general room-dereverb tool. Presence of historical dereverb constants does not prove a working current implementation; inspect the pinned implementation before exposing them. Header carries BSD-style attribution/nonendorsement terms. Exact release/build/JNI tests still outstanding.
- DeepFilterNet owner Rust runtime source exposes attenuation limit, post-filter beta and processing thresholds/mask reduction. An Android wrapper's owner README describes API21+/NDK, 48kHz PCM16 mono, bundled versus lazy model (~8MB) and attenuation setter, under Apache-2.0 wrapper terms. That wrapper does not automatically expose every underlying Rust control, nor does its README prove Android performance. Pin library/model releases and inspect actual binding before choosing it.
- GTCRN owner README lists 48.2K parameters and 33MMAC/s (explicitly revised from paper values) and a streaming ONNX path. The reported real-time factor is from a desktop i5-12400, not this user's Android phone. Repository indicates MIT, but exact selected model/release license and checksum still need pinning. No model or runtime integrated.

Additional fetched owner/source URLs:
- https://github.com/xiph/speexdsp/blob/master/include/speex/speex_preprocess.h
- https://github.com/Rikorose/DeepFilterNet/blob/main/libDF/src/tract.rs
- https://github.com/KaleyraVideo/AndroidDeepFilterNet
- https://github.com/Xiaobin-Rong/gtcrn
- https://github.com/Xiaobin-Rong/gtcrn/blob/main/stream/README.md


## Follow-up implementation and license checks
- Inspected actual SpeexDSP preprocess implementation: dereverb level and decay controls have disabled setter/getter bodies with upstream TODOs. Do not expose them as functioning dereverb. Its VAD setter also warns about the temporary implementation. Fetched project COPYING with attribution/redistribution terms. Official downloads page names SpeexDSP 1.2.1 stable; exact Android build not selected.
- DeepFilterNet repository explicitly states both repository code and model weights are dual-licensed at the user's option under MIT or Apache-2.0. This does not establish provenance/license of an arbitrary separately hosted model.
- GTCRN actual LICENSE is MIT, copyright Rong Xiaobin 2024. Selected model artifact/revision still not pinned.
- AndroidDeepFilterNet GitHub releases page currently has no releases. A Maven version search is only a lead, not a verified pinned dependency. No binary downloaded or integrated.
- Android's UNPROCESSED source behaves like DEFAULT when unavailable. Added an explicit device-property requirement rather than silently offering fallback as raw. It is still a platform request, not proof that all hardware processing is absent. Existing app EQ is a separate processing choice.

Sources inspected:
- https://github.com/xiph/speexdsp/blob/master/libspeexdsp/preprocess.c
- https://github.com/xiph/speexdsp/blob/master/COPYING
- https://www.speex.org/downloads/
- https://gitlab.xiph.org/xiph/speexdsp/-/tags/SpeexDSP-1.2.1
- https://github.com/Rikorose/DeepFilterNet
- https://github.com/Xiaobin-Rong/gtcrn/blob/main/LICENSE
- https://github.com/KaleyraVideo/AndroidDeepFilterNet/releases
- https://developer.android.com/reference/android/media/MediaRecorder.AudioSource
- https://developer.android.com/reference/android/media/AudioManager


## NSNet2 and FullSubNet qualification
- DNS3 owner documentation mentions the NSNet2 folder, but current master folder fetch failed. The owner's December 2022 commit records deletion of baseline scripts and both ONNX models. A historical pinned tree lists them. Use historical exact revisions rather than pretending the old master path still delivers a model; inspect exact weight license/tensors and hash before packaging. Repository separates MIT code from CC-BY documentation/content, with separate dataset terms, so do not label everything MIT.
- FullSubNet actual LICENSE is MIT. Official inference docs show a Python/PyTorch checkpoint flow at 16kHz. The improved architecture source has different high-rate configurations and offline versus cumulative normalization choices. Architecture parameters are not interchangeable live UI knobs for a fixed trained checkpoint. No verified compatible Android export/model selected.
Sources:
- https://github.com/microsoft/DNS-Challenge/blob/master/README-DNS3.md
- https://github.com/microsoft/DNS-Challenge/blob/master/LICENSE
- https://github.com/microsoft/DNS-Challenge/blob/master/LICENSE-CODE
- https://github.com/microsoft/DNS-Challenge/commit/26827b6d9d214f52f161c5bea08bed085980566a
- https://github.com/microsoft/DNS-Challenge/tree/b5e1e136858183e83d20d679f29ce2499a7354ef
- https://github.com/Audio-WestlakeU/FullSubNet
- https://github.com/Audio-WestlakeU/FullSubNet/blob/main/LICENSE
- https://fullsubnet.readthedocs.io/en/latest/usage/getting_started.html
- https://github.com/Audio-WestlakeU/FullSubNet/blob/main/recipes/dns_interspeech_2020/improved_fullsubnet/model.py


### Pinned NSNet2 runner caveats
The pinned owner runner reads only channel zero of multichannel input, so importing it unchanged would silently discard stereo. The 16k enhancement path clips inferred gains to its configured minimum and 1.0, while the separate 48k implementation does not apply that same minimum-gain clamp. A single UI parameter cannot honestly imply identical behavior in both paths without adapter work and audition. Neither path has been ported or integrated.
- https://github.com/microsoft/DNS-Challenge/blob/b5e1e136858183e83d20d679f29ce2499a7354ef/NSNet2-baseline/enhance_onnx.py
- https://github.com/microsoft/DNS-Challenge/blob/b5e1e136858183e83d20d679f29ce2499a7354ef/NSNet2-baseline/run_nsnet2.py
- https://github.com/microsoft/DNS-Challenge/tree/b5e1e136858183e83d20d679f29ce2499a7354ef/NSNet2-baseline


## NSNet2 exact artifact and synthetic-host qualification
Downloaded owner-hosted files at revision b5e1e136858183e83d20d679f29ce2499a7354ef into research-only storage, not app source/assets. 48k file: 24,674,693 bytes, SHA256 e7386855e8cb99b8b502eedb891a243e8746c019b6d29327633e2344ca520453, IR7/opset13, float input [batch,time,513]. 16k file: 10,752,263 bytes, SHA256 88429b6253600be840ab816f46f466811d20078142fb12bff8cafe2b27bd4ca9, IR6/opset11, float input/output [batch,frames,161]. ONNX structural checker passes. No embedded license metadata was present; exact weight terms remain unresolved despite code/content repository notices.
Host CPU ONNX Runtime 1.23.2 produced finite outputs on seeded synthetic 8-frame feature tensors. Whole-sequence versus two reset 4-frame calls differed by maximum approximately 0.810 (48k) and 0.421 (16k). Public graph inputs/outputs do not expose recurrent cache. Naive independent chunk inference is not equivalent to continuous inference. Needs state-preserving export or qualified overlap/context behavior before bounded streaming claims. This is not speech audio, Android performance, listening approval or app integration.
- https://github.com/microsoft/DNS-Challenge/blob/b5e1e136858183e83d20d679f29ce2499a7354ef/NSNet2-baseline/nsnet2-20ms-48k-baseline.onnx
- https://github.com/microsoft/DNS-Challenge/blob/b5e1e136858183e83d20d679f29ce2499a7354ef/NSNet2-baseline/nsnet2-20ms-baseline.onnx


## Pinned GTCRN graph/state qualification
Revision 502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73 owner ONNX files were downloaded to research-only storage and checked structurally. gtcrn.onnx is 352084 bytes/SHA256 f648b02f2d7ff96ebcb0eec2219688a08ed12fe7e3d50f248605a90eba8cad17; simplified graph 535190 bytes/SHA256 b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87. Both opset11 expose float complex spectrum [1,257,1,2] and explicit convolution/attention/inter caches. The cache arrays total72192bytes, not total runtime memory. Host CPU ORT1.23.2 gives finite output for12 synthetic frames with retained state; reset-every-frame differs by max0.0983. Owner script uses512FFT/256hop/16kHz with overlap-add and window details that still need a matched Android implementation and boundary tests. No model integrated, no speech/audio quality, Android performance or listening approval inferred.
- https://github.com/Xiaobin-Rong/gtcrn/blob/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/stream/onnx_models/gtcrn.onnx
- https://github.com/Xiaobin-Rong/gtcrn/blob/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/stream/onnx_models/gtcrn_simple.onnx
- https://github.com/Xiaobin-Rong/gtcrn/blob/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/stream/gtcrn_stream.py
- https://github.com/Xiaobin-Rong/gtcrn/blob/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/LICENSE


## Pinned Silero VAD artifact qualification
Exact revision066409f3d9db45a30d21dfcbf9147826ffdd7052 source clarifies the earlier license warning: CC-BY-NC appears in stale image alt text; badge image, link target, body and actual LICENSE say MIT. Do not report alt text as an equally operative separate license. Retain pinned LICENSE/attribution with any eventual package.
Research-only model files: general silero_vad.onnx2327524bytes/SHA2561a153a22f4509e292a94e67d6f9b85e8deb25b4988682b7e174c65279d8788e3/opset16; 16k-op15 file1289603bytes/SHA2567ed98ddbad84ccac4cd0aeb3099049280713df825c610a8ed34543318f1b2c49. ONNX checker passes. Public graph has PCM input, float state and int64 sample-rate scalar; wrapper requires512samples plus64context at16k, or256plus32context at8k, state[2,batch,128], reset on rate/batch change. Host ORT1.23.2 synthetic silence gives finite probabilities/state for both supported rates. This does not test quiet speech boundaries, configurable postprocessing or Android/listening acceptance. No integration.
- https://github.com/snakers4/silero-vad/blob/066409f3d9db45a30d21dfcbf9147826ffdd7052/README.md
- https://github.com/snakers4/silero-vad/blob/066409f3d9db45a30d21dfcbf9147826ffdd7052/LICENSE
- https://github.com/snakers4/silero-vad/blob/066409f3d9db45a30d21dfcbf9147826ffdd7052/src/silero_vad/data/silero_vad.onnx
- https://github.com/snakers4/silero-vad/blob/066409f3d9db45a30d21dfcbf9147826ffdd7052/src/silero_vad/data/silero_vad_16k_op15.onnx
- https://github.com/snakers4/silero-vad/blob/066409f3d9db45a30d21dfcbf9147826ffdd7052/src/silero_vad/utils_vad.py
