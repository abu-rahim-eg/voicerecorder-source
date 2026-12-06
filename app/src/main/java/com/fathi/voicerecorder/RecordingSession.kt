package com.fathi.voicerecorder

/** Thread-safe recording lifecycle; clock is monotonic and supplied by the caller. */
class RecordingSession(private val now: () -> Long) {
    enum class State { IDLE, RECORDING, PAUSED, FINISHING }
    @Volatile var state = State.IDLE; private set
    @Volatile var boundary = 0L; private set
    @Volatile var cancelled = false; private set
    private var activeFrom = 0L
    private var activeMs = 0L

    @Synchronized fun start(): Boolean {
        if (state != State.IDLE) return false
        boundary++; cancelled = false; activeMs = 0; activeFrom = now(); state = State.RECORDING
        return true
    }
    @Synchronized fun togglePause(): Boolean = when (state) {
        State.RECORDING -> { boundary++; activeMs += (now() - activeFrom).coerceAtLeast(0); state = State.PAUSED; true }
        State.PAUSED -> { boundary++; activeFrom = now(); state = State.RECORDING; true }
        else -> false
    }
    @Synchronized fun finish(cancel: Boolean = false) {
        if (state == State.IDLE) return
        if (state == State.FINISHING) {
            // Explicit cancellation may arrive while encoding or publishing after capture stops.
            if (cancel) cancelled = true
            return
        }
        if (state == State.RECORDING) activeMs += (now() - activeFrom).coerceAtLeast(0)
        boundary++; cancelled = cancel; state = State.FINISHING
    }
    @Synchronized fun acceptsAudio(readBoundary: Long): Boolean =
        state == State.RECORDING && readBoundary == boundary

    /** Commit one already-read block atomically against manual pause/finish boundaries.
     * No microphone reads or UI callbacks belong inside this block. */
    @Synchronized fun commitAudio(readBoundary:Long,commit:()->Unit):Boolean {
        if(!acceptsAudio(readBoundary))return false
        commit();return true
    }

    @Synchronized fun complete() { state = State.IDLE; activeMs = 0; activeFrom = 0 }
    @Synchronized fun elapsedMs(): Long = activeMs +
        if (state == State.RECORDING) (now() - activeFrom).coerceAtLeast(0) else 0
}
