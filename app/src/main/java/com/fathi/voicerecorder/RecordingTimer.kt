package com.fathi.voicerecorder

/** Explicit recording timer. No inferred clock basis. Monotonic input only. */
internal data class RecordingTimer(val durationMs: Long,val basis: Basis) {
    enum class Basis { ACTIVE, WALL }
    init { require(durationMs>0) }
    fun remaining(activeMs: Long,wallMs: Long): Long = (durationMs-when(basis) {
        Basis.ACTIVE -> activeMs.coerceAtLeast(0)
        Basis.WALL -> wallMs.coerceAtLeast(0)
    }).coerceAtLeast(0)
    fun reached(activeMs: Long,wallMs: Long)=remaining(activeMs,wallMs)==0L
}
