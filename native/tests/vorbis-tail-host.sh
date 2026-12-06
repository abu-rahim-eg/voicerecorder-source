#!/bin/sh
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to JDK17}"
: "${KOTLIN_STDLIB:?Set KOTLIN_STDLIB to matching local kotlin-stdlib jar}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vr-vorbis-tail-host}
cmake -S "$root/native" -B "$work" -DCMAKE_BUILD_TYPE=Release
cmake --build "$work" --target vrvorbis --parallel 2
mkdir -p "$work/classes"
fixtures=$(mktemp -d)
trap 'rm -rf "$fixtures"' EXIT HUP INT TERM
cp="$root/app/build/tmp/kotlin-classes/debug:$KOTLIN_STDLIB"
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/VorbisTailHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.VorbisTailHost "$fixtures"
python3 - "$fixtures" <<'PY'
import pathlib,subprocess,json,sys
for p in sorted(pathlib.Path(sys.argv[1]).glob('*.ogg')):
 _,rate,channels,frames=p.stem.split('-');rate,channels,frames=map(int,(rate,channels,frames))
 info=json.loads(subprocess.check_output(['ffprobe','-v','error','-show_streams','-of','json',str(p)]))['streams'][0]
 assert info['codec_name']=='vorbis' and int(info['sample_rate'])==rate and int(info['channels'])==channels
 assert int(info['duration_ts'])==frames,(p.name,info['duration_ts'],frames)
 pcm=subprocess.check_output(['ffmpeg','-v','error','-i',str(p),'-f','s16le','-acodec','pcm_s16le','-'])
 decoded=len(pcm)//(2*channels)
 print(f'{p.name} granuleFrames={frames} decodedFrames={decoded}')
 # Decoder-specific mismatch is evidence, not an encoder-failure conclusion.
print('Metadata passed. FFmpeg decoded lengths above are diagnostic, not a sample-count acceptance claim.')
PY

# Independent system libvorbisfile decoder, linked explicitly to installed Linux sonames.
cc -O2 -I"$root/native/libvorbis-1.3.7/include" -I"$root/native/libogg-1.3.6/include" \
 -I"$work/libogg-1.3.6/include" "$root/native/tests/vorbis-count-host.c" \
 -Wl,-l:libvorbisfile.so.3 -Wl,-l:libvorbis.so.0 -Wl,-l:libogg.so.0 -o "$work/vorbis-count-host"
"$work/vorbis-count-host" "$fixtures"/*.ogg
printf '%s\n' 'PASS libvorbisfile declared/decoded lengths. Android playback and other decoders remain unverified.'

"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/VorbisCreateHost.java"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work/classes:$cp" com.fathi.voicerecorder.VorbisCreateHost "$work/libvrvorbis.so"
