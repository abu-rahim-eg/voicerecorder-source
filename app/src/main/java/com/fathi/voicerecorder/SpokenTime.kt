package com.fathi.voicerecorder

/** One spoken form for a time in the editing model: whole milliseconds, never decimal seconds,
 * never a whole second that swallows a small edit. Nearest millisecond, half up, as the move maths does. */
internal object SpokenTime {
    fun milliseconds(frames: Long, rate: Int): String {
        val ms = wholeMilliseconds(frames, rate)
        return (if (ms < 0) "minus " else "") + count(if (ms < 0) -ms else ms)
    }

    /** The same rounding as the move maths: nearest millisecond, half up, signed. */
    fun wholeMilliseconds(frames: Long, rate: Int): Long {
        require(rate > 0) { "Sample rate must be positive" }
        val negative = frames < 0
        val magnitude = if (negative) -frames else frames
        val ms = (magnitude / rate) * 1000L + ((magnitude % rate) * 1000L + rate / 2L) / rate
        return if (negative) -ms else ms
    }

    /** A position or a length in the project: hours and minutes when there are any, then whole milliseconds.
     * Never decimal seconds, and a small edit is never swallowed by a whole second. */
    fun position(frames: Long, rate: Int): String = positionFromMilliseconds(wholeMilliseconds(frames, rate))

    fun positionFromMilliseconds(ms: Long): String {
        val negative = ms < 0
        val m0 = if (negative) -ms else ms
        val hours = m0 / 3_600_000L
        val minutes = (m0 % 3_600_000L) / 60_000L
        val seconds = (m0 % 60_000L) / 1000L
        val millis = m0 % 1000L
        if (m0 == 0L) return (if (negative) "minus " else "") + count(0L)
        val parts = mutableListOf<String>()
        if (hours > 0) parts += hours.toString() + (if (hours == 1L) " hour" else " hours")
        if (hours > 0 || minutes > 0) parts += minutes.toString() + (if (minutes == 1L) " minute" else " minutes")
        if (seconds > 0) parts += seconds.toString() + (if (seconds == 1L) " second" else " seconds")
        if (millis > 0) parts += count(millis)
        return (if (negative) "minus " else "") + parts.joinToString(" ")
    }

    fun count(ms: Long): String = if (ms == 1L) "1 millisecond" else ms.toString() + " milliseconds"

    /** Milliseconds already in hand, same wording. */
    fun milliseconds(ms: Long): String = (if (ms < 0) "minus " else "") + count(if (ms < 0) -ms else ms)
}
