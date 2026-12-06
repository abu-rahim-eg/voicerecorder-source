#!/bin/sh
set -eu
: "${JAVA_HOME:?Set JDK17}"; : "${KOTLIN_STDLIB:?Set Kotlin stdlib jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vr-webrtc-runtime-host}
cmake -S "$root/native" -B "$work" -DCMAKE_BUILD_TYPE=Release
cmake --build "$work" --target vrwebrtc vrspeex --parallel 2
cp="$root/app/build/tmp/kotlin-classes/debug:$KOTLIN_STDLIB"
mkdir -p "$work/classes"
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/WebrtcRuntimeHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.WebrtcRuntimeHost
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/WebrtcStreamHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.WebrtcStreamHost
"$JAVA_HOME/bin/javac" -cp "$cp:$work/classes" -d "$work/classes" "$root/native/tests/WebrtcConnectedHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.WebrtcConnectedHost
"$JAVA_HOME/bin/javac" -cp "$cp:$work/classes" -d "$work/classes" "$root/native/tests/SpeexCaptureHost.java" "$root/native/tests/DenoiseSessionHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.DenoiseSessionHost
