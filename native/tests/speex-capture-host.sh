#!/bin/sh
# Run testDebugUnitTest first to compile app classes. No APK assembly required.
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to JDK17}"
: "${KOTLIN_STDLIB:?Set KOTLIN_STDLIB to the matching local kotlin-stdlib jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vr-speex-capture-host}
cmake -S "$root/native" -B "$work" -DCMAKE_BUILD_TYPE=Release
cmake --build "$work" --target vrspeex --parallel 2
mkdir -p "$work/classes"
cp="$root/app/build/tmp/kotlin-classes/debug:$KOTLIN_STDLIB"
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/SpeexCaptureHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.SpeexCaptureHost
