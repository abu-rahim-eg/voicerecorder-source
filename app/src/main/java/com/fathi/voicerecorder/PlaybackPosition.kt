package com.fathi.voicerecorder

/** Millisecond transport arithmetic only, not decoded-frame or gapless timeline evidence. */
internal object PlaybackPosition {
    fun clamp(position: Long, duration: Long): Long = position.coerceIn(0L, duration.coerceAtLeast(0L))
    fun shift(position: Long, delta: Long, duration: Long): Long {
        val end = duration.coerceAtLeast(0L)
        val at = clamp(position, end)
        return if (delta >= 0L) {
            if (delta >= end - at) end else at + delta
        } else {
            // No negation of delta, which could be Long.MIN_VALUE.
            if (delta <= -at) 0L else at + delta
        }
    }
}
