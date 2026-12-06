# Pinned model reads, en63

GTCRN and NSNet2 bindings now use PinnedModelBytes before inference session
creation. One exact-length allocation, 64 KiB read chunks, early EOF rejection,
one-byte excess probe and SHA256 verification replace unbounded readBytes.
Pinned lengths: GTCRN535190, NSNet2-16k10752459, NSNet2-48k24674890 bytes.
Actual bundled asset lengths and hashes unchanged. Zero-byte bulk reads make
single-byte progress; optional cancellation is checked before allocation/reads.
Current runtime constructors use default cancellation, not cancellation-aware
session creation. This bounds asset reads, not inference memory or Android RAM.

Six regressions cover exact input, truncation/extension/corruption, bounded excess
probe, zero-read progress, cancellation and invalid metadata. No model migration,
downloader, new DSP, Android inference/listening acceptance or APK.
