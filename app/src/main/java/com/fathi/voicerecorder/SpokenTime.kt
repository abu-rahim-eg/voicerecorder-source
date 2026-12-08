package com.fathi.voicerecorder

/** One spoken form for a time in the editing model, and it follows the same four places the boxes use:
 * hours, minutes, seconds, and hundredths. The hundredths place is 0 to 99, ten milliseconds a step, and a
 * hundred of them make one second, so a time never reads "999 milliseconds" and never reads a decimal point.
 * Rounding: a position rounds down, so what he hears is never later than the real time; a length or a movement
 * rounds to the nearest hundredth, and anything under five milliseconds says it is less than one hundredth
 * rather than pretending nothing moved. */
internal object SpokenTime {
    private const val STEP_MS = 1000L / ClockFields.CARRY

    fun milliseconds(frames: Long, rate: Int): String = positionFromMilliseconds(wholeMilliseconds(frames, rate))

    /** The same rounding as the move maths: nearest millisecond, half up, signed. */
    fun wholeMilliseconds(frames: Long, rate: Int): Long {
        require(rate > 0) { "Sample rate must be positive" }
        val negative = frames < 0
        val magnitude = if (negative) -frames else frames
        val ms = (magnitude / rate) * 1000L + ((magnitude % rate) * 1000L + rate / 2L) / rate
        return if (negative) -ms else ms
    }

    /** A position or a length in the project: hours and minutes when there are any, then seconds, then hundredths. */
    fun position(frames: Long, rate: Int): String = positionFromMilliseconds(wholeMilliseconds(frames, rate))

    fun positionFromMilliseconds(ms: Long): String {
        val negative = ms < 0
        val m0 = if (negative) -ms else ms
        val hours = m0 / 3_600_000L
        val minutes = (m0 % 3_600_000L) / 60_000L
        val seconds = (m0 % 60_000L) / 1000L
        val place = (m0 % 1000L) / STEP_MS
        // The last part that is not zero decides how far down to speak. A zero between two spoken parts is still said,
        // so two hours and five seconds never sounds like two and a half hours.
        val last = when {
            place > 0 -> 3
            seconds > 0 -> 2
            minutes > 0 -> 1
            hours > 0 -> 0
            else -> -1
        }
        val parts = mutableListOf<String>()
        if (last >= 0 && hours > 0) parts += hours.toString() + (if (hours == 1L) " hour" else " hours")
        if (last >= 1 && (hours > 0 || minutes > 0)) parts += minutes.toString() + (if (minutes == 1L) " minute" else " minutes")
        if (last >= 2 && (hours > 0 || minutes > 0 || seconds > 0)) parts += seconds.toString() + (if (seconds == 1L) " second" else " seconds")
        if (last >= 3) parts += place.toString() + (if (place == 1L) " hundredth" else " hundredths")
        if (parts.isEmpty()) parts += if (m0 > 0L) "less than one hundredth" else "0 hundredths"
        return (if (negative) "minus " else "") + parts.joinToString(" ")
    }

    /** A length or a movement, rounded to the nearest hundredth. Under five milliseconds it says so. */
    fun count(ms: Long): String {
        val negative = ms < 0
        val m0 = if (negative) -ms else ms
        val place = (m0 + STEP_MS / 2) / STEP_MS
        val body = when {
            place == 0L -> "less than one hundredth"
            place < ClockFields.CARRY -> place.toString() + (if (place == 1L) " hundredth" else " hundredths")
            else -> positionFromMilliseconds(place * STEP_MS)
        }
        return (if (negative) "minus " else "") + body
    }

    /** Milliseconds already in hand, same wording. */
    fun milliseconds(ms: Long): String = positionFromMilliseconds(ms)

    /** A length or a setting that may be zero: zero says off, anything else is spoken in hundredths and seconds.
     * A fade, a gap, a crossfade length and a landmark window all read through this. */
    fun length(ms: Long): String = if (ms <= 0L) "off" else positionFromMilliseconds(ms)
}
