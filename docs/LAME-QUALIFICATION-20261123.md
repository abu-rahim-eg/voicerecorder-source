# LAME 4.0 MP3 qualification, 23 November 2026

## Result

A pinned, decoder-free LAME 4.0 host build encodes synthetic stereo PCM in bounded blocks and independently decodes to the exact original sample count at 16, 44.1 and 48 kHz when the final LAME tag is rewritten after flush. This is a host format smoke test, not Android integration, listening approval, lossy-quality acceptance or a new app format.

## Source integrity

Owner download pages identify stable 4.0, released July 2026. SourceForge also lists a 4.1 beta, which was not selected. Downloaded mirror archive has 1,496,810 bytes and SHA256 3df5124d5ad3a98312ffd7ba6a9b36230e4f8a3e66d3ce0f425e336c32d216eb. Both size and hash match the independently recorded FreeBSD ports update. No wrapper binary was downloaded or used.

## Build and trial

Research-only host configuration: decoder disabled, frontend disabled, shared library enabled, static library disabled. Built library identifies itself as 4.0. No host library, source tarball or new dependency is included in the Android app.

Synthetic stereo trial: distinct 440/880 Hz channel signals, one second plus 143 samples, CBR 128 kbps, joint stereo, quality 2, 4,096-frame input blocks. Every configuration/encode return code was checked. Final flush output was appended, then the final LAME tag replaced its reserved initial frame. FFmpeg independently decoded each MP3 to PCM16 WAV.

| Input rate | Input samples/channel | Decoded samples/channel | Channels | MP3 bytes | Encoder delay | Padding |
|---|---:|---:|---:|---:|---:|---:|
| 16,000 | 16,143 | 16,143 | 2 | 18,432 | 576 | 1,137 |
| 44,100 | 44,243 | 44,243 | 2 | 17,135 | 576 | 1,261 |
| 48,000 | 48,143 | 48,143 | 2 | 16,896 | 576 | 817 |

Exact length does not mean decoded audio is lossless. Decoder support for gapless tags varies, so target-player behavior remains a separate acceptance check.

## Real API distinctions

The exact header exposes input/output sample rate, channel count/mode, bitrate, VBR mode/quality/limits, algorithm quality, reservoir and tag settings. They should be offered only with verified valid combinations, not an invented universal range.

The float APIs are easy to confuse: lame_encode_buffer_float expects short-style magnitude near +/-32768, while the ieee_float APIs expect normalized +/-1 full scale. Mixing these contracts can produce nearly silent output or severe distortion. Interleaved input sample count is frames per channel, not total scalar samples. The header's conservative output allocation is 1.25 * input frames + 7200 bytes; flush requires at least 7200 bytes. Setters and initialization can reject a combination and must not silently fall back.

Flush is mandatory. The final LAME tag is obtained only after flush and must replace the reserved beginning frame, with bookkeeping for optional leading tags. Delay/padding are not an arbitrary edit or an extra-silence feature.

## License and packaging boundary

Pinned COPYING is GNU Library GPL version 2 text. Exact library/source headers and any later-version grants need to be retained with the shipped library and build/relinking arrangements. Attribution alone is not a complete compliance plan.

The owner website's old license note warns about an older mpglib decoder. The 4.0 archive LICENSE does not repeat that warning; configure uses an external libmpg123 path if decoder is enabled. This research disabled decoder entirely. Do not carry a stale website statement forward as proof that the decoder-free 4.0 encoder links the older GPL decoder.

Android ABI toolchain/build, JNI lifecycle/cancellation/error handling, native licensing/relinking plan, target-player delay/padding behavior and device capture/encoding remain unqualified. There is no Android NDK installed in the inspected build environment. No NDK was installed and no APK assembled. The next real milestone is an authorized Android codec implementation/qualification, not another host claim.

Sources:
- https://lame.sourceforge.io/download.php
- https://sourceforge.net/projects/lame/files/lame/4.0/
- https://mirrors.omnios.org/lame/
- https://lists.freebsd.org/archives/dev-commits-ports-all/2026-July/215778.html
- Exact archive include/lame.h, configure.ac, LICENSE and COPYING, verified hash above.
