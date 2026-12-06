#!/bin/sh
# Host-only delay fixture, not Android speed or quality acceptance. Requires GCC sanitizers.
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
source="$here/../speexdsp-1.2.1"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT HUP INT TERM
cc -O1 -g -fsanitize=address,undefined -DFLOATING_POINT -DUSE_SMALLFT -DEXPORT= \
 -I"$source/include" -I"$source/libspeexdsp" "$here/speex-delay-host.c" \
 "$source/libspeexdsp/preprocess.c" "$source/libspeexdsp/mdf.c" \
 "$source/libspeexdsp/fftwrap.c" "$source/libspeexdsp/filterbank.c" "$source/libspeexdsp/smallft.c" \
 -lm -o "$work/speex-delay-host"
ASAN_OPTIONS=detect_leaks=1 "$work/speex-delay-host"
