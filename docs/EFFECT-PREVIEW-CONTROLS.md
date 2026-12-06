# Non-destructive effect preview controls
23 November 2026

## User intent and held interpretation

The user asked for controls/suggestions and hearing audio after adding the effect. His phrase about what was removed is being clarified, as is engine scope. This design does not select GTCRN versus NSNet2, implement residual listening, authorize training or authorize an APK.

## Proposed interaction

- Original / Processed A/B selector, one shared playhead, play/pause, seek and loop. Switching retains content position and playback intent. A/B means the source of this effect versus this effect's result, not a misleading comparison to an unrelated stage.
- Parameter changes immediately make the prior processed version unavailable. If that version was playing, pause and select Original. Show Rendering or Failed explicitly. Never play old output as the new parameter result.
- Enable Processed and Apply only after complete, aligned output has passed file integrity/format/sample-count validation. A numeric duration check alone does not establish sample alignment.
- Apply commits the selected result to the editing draft, not over the original file. Cancel abandons pending work and restores the prior accepted state. Final save remains separate and no-overwrite.
- Bypass/A-B and output gain are app controls. A dry/wet blend, if selected, is also an app control and can reintroduce original noise. It must not be mislabeled as a native engine suppression parameter.
- Removed-audio audition is held. If the user means aligned residual, it would be original minus processed, not a clean isolated-noise guarantee. It may contain speech. Meaning, alignment, clipping policy and audition need separate qualification before exposing it.

## Current implementation boundary

PreviewTransport is a pure, engine-independent state model for shared position, original/processed selection, play intent, loop, rendering/failure and Apply readiness. Render tokens reject stale or duplicate results. Accepted audio/save ownership remains with EditDraft.

This model is not connected to Media3, a Compose control surface, rendered files or a denoising engine. It produces no audio and does not claim any user-visible control works yet. No layout was created, so there is no UI screenshot or visual acceptance. Playback switching still needs device tests for decoder delay, seek behavior and audible transitions.

The next integration step requires resolved engine scope and an approved, source-qualified effect path. Residual mode remains absent. Timer and preset directory remain unrelated held decisions.

User confirmation now resolves engine scope to GTCRN and real NSNet2 variants and removed-audio meaning to original-minus-aligned-processed. ResidualPreview implements separate float WAV difference rendering, not playback/UI yet. Equal lengths do not establish alignment, and residual can contain speech. Latest user also requests exact FathiRecord filter order; presentation and DSP chain order must follow the supplied reference separately.
