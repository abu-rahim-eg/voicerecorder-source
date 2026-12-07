# Studio Pro: how to build this source

## بالعربي باختصار

المشروع ده تطبيق أندرويد مكتوب بـ Kotlin، اسمه Studio Pro، ومعرّف الحزمة `com.fathi.voicerecorder`.

اللي محتاجه على أي جهاز عشان تبني:
- JDK 17.
- أندرويد SDK: منصة `android-34`، أدوات بناء `34.0.0`، و`platform-tools`.
- NDK `28.2.13676358` و CMake `3.22.1` للكود الأصلي (sonic للسرعة والنغمة، ومكتبة قياس الجهارة).
- Gradle 8.7. خد بالك: مفيش `gradlew` جوه المشروع، فالأمر هو `gradle` مش `./gradlew`.
- بايثون 3 لسكربتات الفحص، ومفيش مكتبات خارجية مطلوبة.
- `ffmpeg` على المسار، لسكربت واحد بس (فحص ملفات FLAC).

اللي لازم تعرفه قبل ما تبني:
- مفيش APK اتبني من الشجرة دي ولا مرة، ومفيش مفتاح توقيع في أي مكان. أي بناء release بيطلع ملف غير موقَّع.
- الأوامر اللي تحت كلها حقيقية، ومكتوب جنب كل واحد إذا كان مجرَّب على CI ولا لأ. اللي مش مجرَّب مكتوب عليه كده صريح.
- مفيش حاجة في المشروع ده محتاجة ويندوز. البناء بيشتغل على لينكس زي ما هو.

---

## What this is

An Android application written in Kotlin with Jetpack Compose, package `com.fathi.voicerecorder`, compiled against API 34 and running on API 29 and above. It has a small amount of native code built with the Android NDK.

Two rules apply to every build:
- The repository is source only. A build is produced only when the owner asks for one.
- The release signing key does not exist here. Anyone producing a release APK must supply their own key.

## Requirements, with the versions this tree expects

### JDK 17

The build sets `jvmTarget = "17"`. Continuous integration uses Temurin 17. Another JDK 17 distribution works the same way; a newer JDK is not tested with Gradle 8.7 here.

### Gradle 8.7, and there is no wrapper script

`gradle/wrapper/gradle-wrapper.properties` names `gradle-8.7-bin.zip`, but the tree carries no `gradlew`, no `gradlew.bat` and no `gradle-wrapper.jar`. So `./gradlew` does not exist. Install Gradle 8.7 and call `gradle`. Continuous integration does exactly that.

If you want the wrapper, run `gradle wrapper --gradle-version 8.7` once; that adds files this tree does not have today.

### Android SDK

- platform: `android-34` (that is `compileSdk = 34` and `targetSdk = 34`)
- build tools: `34.0.0`
- `platform-tools`
- `minSdk = 29`

### NDK and CMake

The native build needs both:

- NDK `28.2.13676358` (that is `ndkVersion` in `app/build.gradle.kts`)
- CMake `3.22.1` (that is the version in `externalNativeBuild`)

`app/src/main/cpp/CMakeLists.txt` builds the tempo and pitch engine from the bundled sonic sources. The loudness meter is also native. Only `arm64-v8a` is built, so an x86 emulator image will not run the native code.

Continuous integration installs the NDK and CMake only for the optional APK step, because compiling Kotlin and running the unit tests does not need them. A real `assembleDebug` does need them.

### Python 3

Every script under `verification/` uses the Python standard library only. There is nothing to `pip install`. Python 3.8 or newer is enough.

### ffmpeg, for one script only

`verification/check_flac_host.py` runs `ffmpeg` to check the FLAC fixtures. It takes the executable name or path with `--ffmpeg`. No other script needs it.

## Commands that continuous integration runs on every push

These are the commands with a verdict behind them. The workflow file is `.github/workflows/build.yml`, and the runs are recorded in `docs/CI-RUNS.md`.

Set up the SDK first:

```
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
```

Then the two steps the workflow runs, in order:

```
python3 verification/check_english_source.py
gradle :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug --no-daemon
```

For a local build, Gradle also needs to know where the SDK is, either through `ANDROID_HOME` or through a `local.properties` file in the repository root:

```
echo "sdk.dir=$ANDROID_HOME" > local.properties
```

`local.properties` is never committed; it is a machine path.

## Building an APK

These two commands are untested in this project: no APK has ever been built from this tree, so treat them as the standard Android commands they are, not as verified steps.

Debug APK:

```
sdkmanager "ndk;28.2.13676358" "cmake;3.22.1"
gradle assembleDebug --no-daemon
```

The result is `app/build/outputs/apk/debug/app-debug.apk`. A debug APK is signed with a throwaway debug key, so it installs over another debug build only, never over a release build.

Release APK:

```
gradle assembleRelease --no-daemon
```

There is no `signingConfigs` block in `app/build.gradle.kts`, so this produces `app/build/outputs/apk/release/app-release-unsigned.apk`. It will not install as it is. Signing it needs a keystore that does not exist in this repository; whoever holds the app's identity supplies it, and it must never be committed.

## Verification scripts

Each script prints `PASS: ...` lines and exits non-zero on the first failed assertion.

`verification/check_english_source.py` is the one continuous integration runs. It checks that no Arabic text is authored into the interface outside the named preserved folder identifiers, that the legacy recordings folder is still readable, that the sharing paths, the package id and the source-only CI gate are as decided, and that no keystore or `local.properties` appears in what the repository tracks or in a stage manifest that sits beside the tree.

```
python3 verification/check_english_source.py
```

`verification/check_manifest.py` checks an extracted snapshot against its stage manifest: every path present, every SHA-256 matching, no signing material and no `local.properties` in the list. Give it the manifest path.

```
python3 verification/check_manifest.py /path/to/VoiceRecorder-enNNN-SOURCE-SHA256-xxxxxxxx.json
```

These three are source checks. They are not run by continuous integration and have not been run on this tree during the current review, so treat them as untested here:

```
python3 verification/check_webrtc_source.py
python3 verification/check_model_maintenance.py
python3 verification/check_english_source_selftest.py
```

The FLAC fixture checks need `ffmpeg` and are untested here:

```
python3 verification/check_flac_host.py --ffmpeg ffmpeg
python3 verification/test_flac_host.py
```

## Packaging a stage

`verification/mkcp2.py` is the packager. A stage is three files written to one folder: a delta zip holding every file that changed since the stage before it plus `DELETED.txt`, a whole-tree manifest with a SHA-256 per path, and a details file naming the stage, the commit, the counts, the sizes and the hashes.

Run it from the repository root. `VR_REPO` overrides the repository path and `VR_DOWNLOADS` overrides the output folder (default `/downloads`).

```
cd /path/to/repository
python3 verification/mkcp2.py <commit> <stage-label> [previous-manifest.json]
```

The previous manifest is found automatically from the stage number when the earlier stages are in the same output folder. The script diffs the whole tree against that manifest, refuses build caches and the manifest itself as tree content, and checks its own delta against the target manifest before writing anything.

To re-check the whole chain in the output folder:

```
python3 verification/mkcp2.py --verify
```

It prints `chain consistent` when every delta is exactly the whole-tree difference from the stage before it.

## Applying the correction deltas, in order

Three stages were packaged before the packager was hardened, and each has a correction zip that must be applied on top of its own delta, before the next stage:

- `en504`: the delta is missing the `local.properties` deletion record.
- `en515`: the manifest of that stage listed `SOURCE-SHA256.json` inside its own tree.
- `en518`: the delta is missing `.gitignore` and `.github/workflows/build.yml`, plus one cache-file deletion.

So the order is: apply the stage delta, then that stage's correction, then check the manifest.

```
mkdir tree && cd tree
unzip -o /path/VoiceRecorder-en504-delta-*.zip
unzip -o /path/VoiceRecorder-en504-CORRECTION-*.zip
python3 ../verification/check_manifest.py /path/VoiceRecorder-en504-CORRECTION-SOURCE-SHA256-*.json
```

The same three lines for `en515` and for `en518`. Every correction zip carries a `CORRECTION-NOTE.txt` saying what it fixes. From the stage after `en518` on, no correction is needed: apply the deltas in stage order and check each manifest.

## What is untested, said plainly

- `assembleDebug` and `assembleRelease` have never run for this project. Nothing here has been installed on a phone.
- The release signing key does not exist, so no signed release APK can be produced today.
- The three source checks and the two FLAC scripts listed above were not run on this tree.
- No audio has been heard from any build of this source, and nothing has been measured on a device.

## What needs Windows

Nothing in this repository does. The Android build, the native build with the NDK, the verification scripts and the packager all run on Linux, which is what continuous integration uses. The bundled FLAC, Vorbis and LAME sources carry their own Windows build files, but the Android build reaches them through the NDK on any host, so Windows is not required for anything here.
