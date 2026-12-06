# Select playback capture app, en75

Settings chooses all eligible playback apps (existing default) or one visible
launcher app. Search uses labels/package names, no broad QUERY_ALL_PACKAGES
permission. Launcher intent visibility query is declared. Immutable capture
config snapshots selected package; service resolves current UID at capture setup
and adds matching UID alongside existing media/game/unknown usage filters.
Shared-UID groups are rejected rather than falsely claiming per-app isolation.
Missing app/UID lookup failure fails system capture, no fallback to all apps.
No foreground capture consent or same-profile/app-policy restriction is bypassed.
System-only and mic+system use this filter. Global source unchanged.

Not every installed app is visible/selectable: only launcher entries returned
under platform visibility rules. Choosing app does not prove recordability.
No calls/protected audio guarantee. Existing MediaProjection revocation stops
capture. Device routing/UID filtering/mixed source need Android tests.

Official references:
https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration.Builder
https://developer.android.com/media/platform/av-capture

200 existing JVM tests plus compile/lint pass. Source checks entry/config/UID
filter pairing, no actual Android package picker/consent/capture or pixel/
TalkBack acceptance. No APK/emulator/new DSP. Gain audition integration held.
