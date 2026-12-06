# Recording CPU sleep management, en71

Service worker requests a PARTIAL_WAKE_LOCK for capture and local finalization,
including MP3/FLAC encoding. Timeout120 seconds, renewal60 seconds, non-reference
counted, closed in worker finally and service destruction. Renewal failure logs
and closes the lease. Initial acquisition failure logs and allows capture without
promising sleep protection. No screen lock, battery exemption request or bypass
of foreground microphone/Android background/OEM restrictions. Paused recording
retains the lock because capture worker still reads and awaits resume. Battery
cost and unverified background behavior are stated in Settings.

Official API and release guidance checked:
https://developer.android.com/reference/android/os/PowerManager.WakeLock
https://developer.android.com/develop/background-work/background-tasks/awake/wakelock/release

Existing200 JVM tests, compile/lint pass. Source invariants check permission,
service acquisition/finally/destruction release and timed acquire. Actual lock
renewal, battery usage, screen-off capture, service destruction and OEM limits
are not tested on Android. No unlimited-duration or no-stop guarantee. No APK,
emulator, timer basis or preset destination assumption.
