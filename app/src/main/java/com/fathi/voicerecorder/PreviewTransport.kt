package com.fathi.voicerecorder

/** Engine-independent, non-destructive comparison transport. No audio processing or file mutation. */
internal class PreviewTransport(val durationMs: Long) {
    init { require(durationMs > 0) { "Preview needs a nonempty recording" } }
    enum class Side { ORIGINAL, PROCESSED }
    enum class ResultState { EMPTY, RENDERING, READY, FAILED }
    class Render internal constructor(internal val generation: Long)
    data class View(val side: Side, val positionMs: Long, val playRequested: Boolean,
                    val loop: Boolean, val resultState: ResultState, val issue: String?, val canApply: Boolean)
    private var generation=0L
    private var current: Render?=null
    private var state=ResultState.EMPTY
    private var side=Side.ORIGINAL
    private var position=0L
    private var playing=false
    private var loop=false
    private var issue: String?=null
    private var closed=false

    @Synchronized fun view(): View = View(side,position,playing,loop,state,issue,!closed && state==ResultState.READY)

    /** Parameter changes invalidate the previous result immediately, never audition stale output. */
    @Synchronized fun beginRender(): Render {
        check(!closed)
        generation++
        current=Render(generation)
        state=ResultState.RENDERING;issue=null
        if (side==Side.PROCESSED) { side=Side.ORIGINAL }
        return current!!
    }

    /** Caller first verifies the rendered audio, alignment and full duration. */
    @Synchronized fun rendered(render: Render, alignedDurationMs: Long): Boolean {
        check(!closed)
        if (current !== render || render.generation!=generation) return false
        require(alignedDurationMs==durationMs) { "Processed preview must match the complete aligned original" }
        state=ResultState.READY;issue=null;current=null
        return true
    }

    @Synchronized fun failed(render: Render, message: String): Boolean {
        check(!closed)
        if (current !== render || render.generation!=generation) return false
        require(message.isNotBlank())
        state=ResultState.FAILED;side=Side.ORIGINAL;playing=false;issue=message;current=null
        return true
    }

    /** Switching sides preserves the shared content position and playback intent. */
    @Synchronized fun select(selection: Side): Boolean {
        check(!closed)
        if (selection==Side.PROCESSED && state!=ResultState.READY) return false
        side=selection
        return true
    }
    @Synchronized fun seekTo(milliseconds: Long) { check(!closed);position=milliseconds.coerceIn(0,durationMs) }
    @Synchronized fun play() { check(!closed);if (position==durationMs) position=0;playing=true }
    @Synchronized fun pause() { check(!closed);playing=false }
    @Synchronized fun setLoop(enabled: Boolean) { check(!closed);loop=enabled }
    @Synchronized fun playbackPosition(milliseconds: Long) { check(!closed);position=milliseconds.coerceIn(0,durationMs) }
    @Synchronized fun ended() {
        check(!closed)
        if (loop) { position=0;playing=true } else { position=durationMs;playing=false }
    }
    /** Cancels the preview session only. Original/accepted audio belongs to the draft transaction. */
    @Synchronized fun close() { generation++;current=null;state=ResultState.EMPTY;side=Side.ORIGINAL;playing=false;closed=true }
}
