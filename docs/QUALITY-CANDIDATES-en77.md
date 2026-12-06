# Declared depth/bitrate quality choices, en77

Settings depth and bitrate pickers plus Record-tab quality picker now use the
same input/encoder declaration filter as rate candidates. Refresh on settings
snapshot or route callbacks. Unsupported current quality stays displayed and is
marked unavailable, no new automatic fallback. Record-tab now re-reads format
and capture settings while visible, so cross-tab changes refresh candidate checks.
System capture exposes only16-bit when WAV-like depth controls apply; selected
lossy-format bitrate is inapplicable because system capture saves WAV, so its
candidate set is empty rather than pretending bitrate changes system audio.

Existing format normalization still applies on explicit format changes. Declared
input arrays can be unspecified, device routing can differ, and no combination
is trial verified. Neither source selection nor main Record format list is fully
capability-filtered. This does not block recording attempts or replace required
short capture/decode/playback acceptance. No DSP change or held gain integration.

200 existing JVM tests, compile/lint pass. No new Android callback/discovery/UI/
TalkBack or physical recording tests; no APK or emulator retry.
