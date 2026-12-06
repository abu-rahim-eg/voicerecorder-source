#!/bin/sh
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to JDK17}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vr-vorbis-host-smoke}
cmake -S "$root/native" -B "$work" -DCMAKE_BUILD_TYPE=Release
cmake --build "$work" --target vrvorbis --parallel 2
mkdir -p "$work/classes"
"$JAVA_HOME/bin/javac" -d "$work/classes" "$root/native/tests/VorbisRuntime.java"
for rate in 44100 48000; do
 for channels in 1 2; do
  for bitrate in 64 96 128 160 192; do
   out="$work/grid-$rate-$channels-$bitrate.ogg"
   "$JAVA_HOME/bin/java" -cp "$work/classes" com.fathi.voicerecorder.VorbisRuntime "$work/libvrvorbis.so" "$out" "$channels" "$rate" "$bitrate"
   ffmpeg -v error -i "$out" -f null -
  done
 done
done
printf '%s\n' 'Host codec smoke grid passed, not Android or human listening acceptance.'
