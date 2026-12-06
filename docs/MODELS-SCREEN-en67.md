# Installed models and licenses screen, en67

Settings opens Models and licenses. Lists actual bundled GTCRN and NSNet2
16/48k with pinned size, hash, version/derivation and required input. Each
Verify installed model action reads asset in bounded 64 KiB chunks, checks exact
size/SHA256 with cancellation, and reports only byte integrity, not inference or
Android compatibility. No recording file is read/uploaded by verification.
License buttons open bundled license/attribution text including Speex, LAME and
ONNX Runtime; Android runtime notice-completeness caveat is kept visible.

No downloader, delete-model button, asset migration or missing-model fetch.
Bundled assets remain in each app update, so requested update de-duplication is
still missing. No new model, engine or processing behavior. No external website
opened. Catalog lengths/hashes verified against actual source assets.

Existing198 JVM tests plus compile/lint pass; source invariant checks screen
entry/dispatch. No Android asset-loading UI/scroll/focus/TalkBack pixels or device
inference acceptance, no APK/emulator. This is an inspectable model-management
slice, not a complete model manager.
