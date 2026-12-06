#!/bin/sh
# Host codec fixture only. Build the retained LAME tarball for Linux before running.
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to JDK17}"
: "${KOTLIN_STDLIB:?Set matching Kotlin stdlib jar}"
: "${LAME_HOST_DIR:?Set folder containing host libmp3lame.so built from retained source}"
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${1:-/tmp/vr-mp3-tail-host}
mkdir -p "$work/source" "$work/classes"
tar -xzf "$root/native/lame/lame-4.0.tar.gz" -C "$work/source"
cc -shared -fPIC -O2 -I"$work/source/lame-4.0/include" -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
 "$root/native/lame/lame_jni.c" -L"$LAME_HOST_DIR" -lmp3lame -o "$work/libvrlame.so"
cp="$root/app/build/tmp/kotlin-classes/debug:$KOTLIN_STDLIB"
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/Mp3TailHost.java"
fixtures=$(mktemp -d)
trap 'rm -rf "$fixtures"' EXIT HUP INT TERM
LD_LIBRARY_PATH="$LAME_HOST_DIR${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" "$JAVA_HOME/bin/java" -Djava.library.path="$work:$LAME_HOST_DIR" -cp "$work/classes:$cp" com.fathi.voicerecorder.Mp3TailHost "$fixtures"
python3 - "$fixtures" <<'PY'
import pathlib,subprocess,json,sys
rows=[]
for p in sorted(pathlib.Path(sys.argv[1]).glob('*.mp3')):
 _,rate,ch,n=p.stem.split('-');rate,ch,n=map(int,(rate,ch,n))
 info=json.loads(subprocess.check_output(['ffprobe','-v','error','-show_streams','-of','json',str(p)]))['streams'][0]
 assert info['codec_name']=='mp3' and int(info['sample_rate'])==rate and int(info['channels'])==ch
 pcm=subprocess.check_output(['ffmpeg','-v','error','-i',str(p),'-f','s16le','-acodec','pcm_s16le','-'])
 decoded=len(pcm)//(2*ch);rows.append((p.name,n,decoded));print(f'{p.name} sourceFrames={n} ffmpegDecodedFrames={decoded}')
print('Decoder count mismatches:',sum(n!=d for _,n,d in rows),'of',len(rows))
print('Metadata/decode succeeded. Printed counts are evidence, not a blanket gapless/device/listening acceptance claim.')
PY

python3 "$root/native/tests/mpg123-count-host.py" "$fixtures"

"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work/classes" "$root/native/tests/LameBoundsHost.java"
LD_LIBRARY_PATH="$LAME_HOST_DIR${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" "$JAVA_HOME/bin/java" -Djava.library.path="$work:$LAME_HOST_DIR" -cp "$work/classes:$cp" com.fathi.voicerecorder.LameBoundsHost
