#!/usr/bin/env python3
"""Host-only FLAC fixture verification. Never modifies fixtures or app outputs."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import wave

FIXTURES = Path(__file__).resolve().parents[1] / 'app/src/test/resources/flac-timeline'


def pcm16(frames, channels):
    return b''.join(struct.pack('<h', ((i * 7919) % 65536) - 32768)
                    for i in range(frames * channels))


def run(command):
    result = subprocess.run(command, capture_output=True, timeout=30, check=False)
    if result.returncode:
        raise RuntimeError('Host codec command failed: ' + result.stderr.decode('utf-8', errors='replace')[-4000:])
    return result.stdout


def verify(ffmpeg):
    executable = shutil.which(ffmpeg)
    if executable is None:
        raise RuntimeError('ffmpeg executable not found')
    version = run([executable, '-version']).decode('utf-8', errors='replace').splitlines()[0]
    entries = json.loads((FIXTURES / 'manifest.json').read_text())
    if not isinstance(entries, list) or not 1 <= len(entries) <= 32:
        raise ValueError('Invalid fixture manifest')
    results = []
    seen = set()
    with tempfile.TemporaryDirectory(prefix='vr-flac-host-') as temporary:
        root = Path(temporary)
        for item in entries:
            name = item['file']
            if not isinstance(name, str) or Path(name).name != name or not name.endswith('.flac') or name in seen:
                raise ValueError('Invalid or repeated fixture filename')
            seen.add(name)
            rate, channels, frames = (item[k] for k in ('rate', 'channels', 'frames'))
            if any(type(x) is not int for x in (rate, channels, frames)) or not (8000 <= rate <= 192000 and 1 <= channels <= 8 and 1 <= frames <= 1000000):
                raise ValueError('Fixture format exceeds host runner bounds')
            expected = pcm16(frames, channels)
            fixture = FIXTURES / name
            if fixture.is_symlink() or not fixture.is_file() or fixture.stat().st_size > 16 * 1024 * 1024:
                raise ValueError('Invalid fixture file')
            if hashlib.sha256(fixture.read_bytes()).hexdigest() != item['flac_sha256']:
                raise ValueError('Stored FLAC hash mismatch: ' + name)
            if hashlib.md5(expected).hexdigest() != item['pcm_md5']:
                raise ValueError('Generated PCM digest mismatch: ' + name)
            # No rate/channel conversion is requested on decode.
            decoded = root / 'decoded.wav'
            def decode_matches(source):
                run([executable, '-nostdin', '-v', 'error', '-y', '-i', str(source), '-map', '0:a:0', '-c:a', 'pcm_s16le', str(decoded)])
                with wave.open(str(decoded), 'rb') as wav:
                    if (wav.getframerate(), wav.getnchannels(), wav.getsampwidth(), wav.getnframes()) != (rate, channels, 2, frames):
                        raise ValueError('Decoded WAV format/count mismatch: ' + name)
                    if wav.readframes(frames + 1) != expected:
                        raise ValueError('Decoded PCM mismatch: ' + name)
            decode_matches(fixture)
            raw = root / 'input.pcm'
            raw.write_bytes(expected)
            encoded = root / 'roundtrip.flac'
            run([executable, '-nostdin', '-v', 'error', '-y', '-f', 's16le', '-ar', str(rate), '-ac', str(channels), '-i', str(raw), '-c:a', 'flac', str(encoded)])
            decode_matches(encoded)
            results.append(dict(file=name, rate=rate, channels=channels, frames=frames,
                                pcm_bytes=len(expected), pcm_md5=item['pcm_md5'], exact_pcm=True))
    return dict(scope='host-only, not Android decoder or gapless certification', ffmpeg=version, fixtures=results)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--ffmpeg', default='ffmpeg', help='ffmpeg executable name or path')
    args = parser.parse_args()
    print(json.dumps(verify(args.ffmpeg), indent=2))
