# Preset storage safety, en62

Preset loading now enforces the 1 MiB byte bound while reading, not only from
an initial length observation. UTF-8 decoding rejects malformed sequences rather
than replacing bytes. Same-directory symlink entries and a symlink selected as
the preset directory are rejected consistently before listing/loading/saving or
replacement. Staged writes use the same bounded readback and check encoded size.

Four regressions cover same-directory links, linked directory writes/listing,
a synthetic growing stream crossing the byte limit and malformed UTF-8 without
file changes. These complement previous no-overwrite/exact-identity replacement
and invalid-name tests. This is not a hostile filesystem race-proof guarantee:
checks and opens remain separate and ancestor replacement races are not solved.

The helper is still not connected to a chosen preset folder or selector. No
preset destination chosen, no filesystem migration, no user presets rewritten.
No UI/audio changes, new DSP, Android acceptance or APK.
