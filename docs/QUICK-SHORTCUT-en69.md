# Opt-in quick recording launcher shortcut, en69

Settings adds/removes a dynamic launcher shortcut, disabled by default. It opens
MainActivity and starts only while resumed, with existing microphone/storage
checks and separate Android system-audio consent when selected. Active recording
is not paused, stopped or discarded by shortcut. Missing permission asks through
existing flow; after granting, user retries. Unsupported launcher/error shown.

Shortcut carries a private random proof tied to local preferences. Exported main
activity does not start recording from action-name alone. Proof rotates on enable
and is removed on disable, also invalidating old pinned shortcuts. It is not
printed, logged or included in source. No background receiver/activity launch,
new permission, new DSP or recording policy bypass. Dynamic shortcut, not an
automatically pinned home-screen icon. Launcher support varies.

Existing198 JVM tests, compile/lint pass. No actual Android ShortcutManager,
launcher, permission/consent/activity lifecycle or foreground capture acceptance;
no pixel/TalkBack validation, APK or emulator. No timer/preset choice implied.
