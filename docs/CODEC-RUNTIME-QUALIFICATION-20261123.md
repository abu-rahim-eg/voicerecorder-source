# Codec and runtime qualification, 23 November 2026

## Outcome

GTCRN has a reproducible off-app audition with pinned models and complete-duration reconstruction. Integration remains held for user listening approval and Android qualification. FLAC has a documented platform route but no successful device encode/decode trial. No final Android inference-runtime version is selected.

## GTCRN complete duration

The host reproduction now explicitly reconstructs the original input length. The owner demo has 156,302 samples at 16 kHz; the default reference reconstruction returns 156,160. Explicit length returns all 156,302. A bypass STFT/overlap-add roundtrip differs by at most 6.13e-8. Synthetic endpoint impulses at lengths 1, 255, 256, 257, 511, 512, 513 and 1,025 all retain exact length and finite processed output. These are host numerical checks, not listening or Android acceptance.

The owner example mixes periodic Hann preprocessing with symmetric Hann reconstruction in its ONNX branch. Using periodic square-root Hann for both matches stored owner enh.wav to about one PCM16 quantization step. Both pinned ONNX variants produce identical output on the bundled demo. Audition assets and the host reproduction script are separate research artifacts, not app code or dependencies.

Source: https://github.com/Xiaobin-Rong/gtcrn/blob/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/stream/gtcrn_stream.py

## Android ONNX Runtime package inspection

Research-only downloads from Maven Central were inspected without adding dependencies to the app. Both match repository SHA1 sidecars. These are integrity consistency checks, not independent signature verification.

| Version | AAR bytes | SHA256 | Manifest and native observations |
|---|---:|---|---|
| 1.23.2 | 30,241,654 | 82048d1f462218adae4ba76477089ab0ba76093d84f733540066db1a8ba6b827 | minSdk24; no network permissions or telemetry initializer in inspected manifest; four ABI native sets |
| 1.32.0 | 59,335,382 | 8e8dbb412ed4939675a157702f0c1e3621b436a645af7f7244536ac20bfad628 | minSdk24; INTERNET and ACCESS_NETWORK_STATE permissions; automatic TelemetryInitializer provider; four ABI native sets |

1.32.0 sources.jar confirms the automatic provider constructs a native HTTP telemetry transport and supplies device/system context. A setTelemetry(false) Java API exists, but no pre-initializer privacy guarantee was verified. This is a dependency/privacy fit issue, not evidence of an attack or proof that a particular payload is sent. Do not silently merge this provider/permissions into a local-audio app.

1.23.2 sources.jar lacks those Android telemetry transport classes. That narrower observation is not proof of every native behavior or a recommendation to choose an older release without security/support review. Neither AAR contains standalone license/third-party-notice files. The POM declares MIT, but bundled component attribution still needs recovery. Attempts to fetch corresponding owner repository tag LICENSE/ThirdPartyNotices returned 404 in this run. This remains a concrete packaging blocker.

The arm64 runtime and JNI libraries in both AARs declare 16,384-byte ELF LOAD alignment. This does not prove final APK zip alignment or execution on a 16 KB device. Uncompressed arm64 runtime+JNI is about 19.45 MB for 1.23.2 and 36.43 MB for 1.32.0, not a runtime-RAM measurement. Four ABI sets are included in each package.

Sources:
- https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.23.2/
- https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.32.0/
- https://onnxruntime.ai/docs/get-started/with-mobile.html
- https://onnxruntime.ai/docs/tutorials/mobile/deploy-android.html

## FLAC format route

Official MediaFormat documents compression level 0 through 8. This is compression/CPU tradeoff, not a lossless-versus-lossy quality slider. MediaCodec documents FLAC CSD as the fLaC marker plus mandatory STREAMINFO, optionally more metadata blocks. A raw .flac writer must account for that header and encoded frames, avoid duplicated configuration bytes, drain EOS and validate the resulting stream. Renaming encoded output or handing it to an unrelated muxer is not sufficient.

The pinned AOSP C2SoftFlacEnc implementation accepts PCM16 or float input. Float is clamped/converted to 24-bit integer for FLAC; it is not preservation of arbitrary 32-bit float values. The source configures FLAC bits-per-sample as 16 or 24 respectively. Device implementations can differ. A 24-bit WAV path through float would need an exact conversion test, and float WAV export cannot be advertised as bit-lossless under that route.

A supported codec declaration is not an encode/decode trial. Proposed first qualification is PCM16 mono/stereo at documented rates, exact sample-count and decoded-byte comparison, configuration/EOS/error cleanup, then 24-bit/float behavior separately. No app format option or codec dependency was changed. Real device execution remains blocked by the current no-emulator-retry constraint, not by an invented user choice.

Sources:
- https://developer.android.com/reference/android/media/MediaFormat
- https://developer.android.com/reference/android/media/MediaCodec
- https://developer.android.com/reference/android/media/MediaMuxer
- https://developer.android.com/media/platform/supported-formats
- https://android.googlesource.com/platform/frameworks/av/+/a85402ed266a020c9ba03ccc1b181cd33d170e84/media/codec2/components/flac/C2SoftFlacEnc.cpp

## Remaining milestones

1. User listens to the private GTCRN pair and approves or rejects that engine's audible result. No approval yet.
2. Select/review a runtime with complete attribution, an acceptable startup/network profile and supported Android packaging. No dependency added.
3. Implement any approved engine with persistent state, matching windows and complete-duration output, then test on Android before performance claims.
4. Build FLAC encode/decode qualification before exposing a supported user-facing format. No APK authority is implied.
5. Preset destination and timer basis remain separate held decisions.


## GTCRN controls, exact scope

The pinned exported graph accepts complex spectrum plus conv/tra/inter caches only. No native strength, threshold, attack/release, noise profile, wet/dry or room control is exposed. Caches are required processing state, not user controls. FFT/hop/rate and architectural constants are model contracts, not arbitrary sound settings.

The simple ONNX file is a simplified export, not a second sound preset; both models gave identical full-demo output in our trial. DNS3 and VCTK-DEMAND training checkpoints are separately supplied candidates; only the DNS3 owner export was followed here. Another trained candidate needs a separate export/qualification/audition.

Bypass/A-B, output gain or a correctly aligned dry/wet blend could be app wrapper controls. A blend reintroduces some original noise; it is not a native suppression-strength parameter. No such control was added, and no approval was inferred from the user's question.
