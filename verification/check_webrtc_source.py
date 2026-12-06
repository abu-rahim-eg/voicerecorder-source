"""Verify retained upstream NSx sources and the single reviewed local patch. No network."""
from pathlib import Path
import hashlib
import json
import struct
root=Path(__file__).resolve().parents[1]
base=root/'native/webrtc-nsx'
pins=json.loads((base/'UPSTREAM-SHA256.json').read_text())
changed='modules/audio_processing/ns/noise_suppression_x.c'
guard=b'  if (self == NULL) return NULL;  /* Local allocation-failure guard. */\n'
assert changed in pins and len(pins)>=31
for name,digest in pins.items():
    path=Path(name)
    assert not path.is_absolute() and '..' not in path.parts
    data=(base/'webrtc'/path).read_bytes()
    if name==changed:
        assert data.count(guard)==1
        data=data.replace(guard,b'')
    assert hashlib.sha256(data).hexdigest()==digest, name
for name in ('LICENSE','PATENTS','AUTHORS'):
    assert (base/name).read_bytes()==(root/'app/src/main/assets/licenses'/f'WebRTC-NSx-{name}.txt').read_bytes()
# Inspect actual ELF program headers, no dependence on external readelf formatting.
for abi in ('arm64-v8a','armeabi-v7a','x86','x86_64'):
    data=(root/'app/src/main/jniLibs'/abi/'libvrwebrtc.so').read_bytes()
    assert data[:4]==b'\x7fELF' and data[5]==1
    if data[4]==2:
        offset=struct.unpack_from('<Q',data,32)[0]
        size,count=struct.unpack_from('<HH',data,54)
        load=lambda pos:(struct.unpack_from('<I',data,pos)[0],struct.unpack_from('<Q',data,pos+48)[0])
    else:
        assert data[4]==1
        offset=struct.unpack_from('<I',data,28)[0]
        size,count=struct.unpack_from('<HH',data,42)
        load=lambda pos:(struct.unpack_from('<I',data,pos)[0],struct.unpack_from('<I',data,pos+28)[0])
    alignments=[alignment for kind,alignment in (load(offset+i*size) for i in range(count)) if kind==1]
    assert alignments and all(n>=16384 for n in alignments),abi
print(f'PASS {len(pins)} retained upstream source/header hashes after removing only the reviewed allocation guard; exact notices and four ABI ELF LOAD alignments. Not binary/source reproducibility or Android execution proof.')
