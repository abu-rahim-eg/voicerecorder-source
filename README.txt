VoiceRecorder, independent Android source project

Language: Kotlin. UI: Jetpack Compose. Build scripts: Gradle Kotlin DSL.
Application ID: com.fathi.voicerecorder. This is not the separate Fathi Record app.

Current expansion is source-only development, not a new installer release.
The earlier fix3 installer does not contain these expansion changes.
Read docs/EXPANSION-AUDIT-20261123.md for implemented, partial and missing work.

Local source verification
1. Install JDK 17, Gradle 8.7 and Android SDK platform 34/build tools.
2. Open this directory in Android Studio or configure your Android SDK location
   using an untracked local.properties file or ANDROID_HOME.
3. Use a UTF-8 environment, including for user-filename regression tests.
4. Run python3 verification/check_english_source.py.
5. Run gradle :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug.
   These commands do not assemble an APK.

CI
The included workflow verifies source, unit tests and lint on pushes.
APK assembly is manual-only and requires the build_apk input. A workflow switch
is not user authorization: request a build only when the app owner asks for one.
No workflow has been uploaded or run as part of this source checkpoint.

Signing
No private key, password or local signing file belongs in this source archive.
The original independent debug signer must be supplied separately through an
approved secure process for update-compatible builds. A fresh Android Studio or
CI runner normally generates a different debug signer: do not treat that output
as update-compatible. Do not replace the original key or borrow another app's key.

Storage and language
New installs use the Recordings directory. Existing legacy recordings remain in
place and retain their names, including Arabic user names. The app's authored UI
is English-only. Broad storage access remains a current architectural limitation.
No preset destination has been chosen, created or migrated for this expansion.

Acceptance boundary
Compilation, JVM tests and lint are host/source checks only. Actual Android UI
pixels, TalkBack focus, microphone/system capture, background/notification behavior,
storage failures, device capability trials and listening quality are unverified.
Do not call the app complete, error-free or ready based on the test count.
New DSP engines are not integrated merely because their research notes exist.
No further emulator retries or APK assembly are part of the current scope.
