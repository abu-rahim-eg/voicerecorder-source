# en43 GTCRN follow-up

133 JVM tests, Kotlin compile and lint pass. Dialog content scrolls, action rows wrap, loop has an accessibility label, backgrounding pauses preview, playback errors surface. These are source changes, not inspected pixels or TalkBack acceptance. No device retry, APK or Android runtime claim.

Synthetic real-model host reference: 2049 samples, 9 frames. Kotlin input spectrum and reconstructed result match the reference within 2e-6. Fixture records pinned GTCRN and ORT 1.23.2 provenance. This does not execute Android ONNX binding.

Runtime dependency com.microsoft.onnxruntime:onnxruntime-android:1.23.2. Its AAR manifest adds no network permission or telemetry initializer. Binding explicitly disables telemetry and runs local CPU with one intra/inter-op thread. Chosen over inspected 1.32 package with automatic telemetry initializer/network permissions. No network capture proof.

Android AAR carries no notices. Same-version host notices are preserved; Android-specific notice completeness remains unverified after upstream tagged-file/archive retrieval failed.

Latest scope excludes RNNoise, includes remaining reference methods/files/models and their real controls. DeepFilterNet weights licensing clarified by upstream commit 7b14b895fe7fc42cab72b4a4c1e49c982bd6404b on Nov6,2026: all code and model weights dual MIT/Apache2.
https://github.com/Rikorose/DeepFilterNet/commit/7b14b895fe7fc42cab72b4a4c1e49c982bd6404b
https://github.com/rikorose/DeepFilterNet
