package com.fathi.voicerecorder

/** The four-part time he types and hears: hours, minutes, seconds and a fourth place.
 * The fourth place runs 0 to CARRY minus 1, and CARRY of it is one second. He never types or hears a decimal point.
 * CARRY is the one constant. Change it here and every range, label, spoken form and check follows. */
internal object ClockFields {
    /** How many of the fourth place make one second. His rule at 14:58 is 100, so the place runs 0 to 99. */
    const val CARRY = 100
    /** What the fourth place is called when it is spoken. At a carry of 100 each step is a hundredth of a second, so the word says that. */
    const val PLACE_WORD = "hundredths"
    private const val MS_PER_STEP = 1000 / CARRY

    data class Parts(val hours: Int, val minutes: Int, val seconds: Int, val place: Int)

    sealed class Result {
        data class Ok(val ms: Long) : Result()
        data class Refused(val sentence: String) : Result()
    }

    /** A time in milliseconds shown in the four parts. The fourth place rounds down: the field never shows a time later than the real one. */
    fun fromMilliseconds(ms: Long): Parts {
        val m = ms.coerceAtLeast(0L)
        return Parts(
            hours = (m / 3_600_000L).toInt(),
            minutes = ((m % 3_600_000L) / 60_000L).toInt(),
            seconds = ((m % 60_000L) / 1000L).toInt(),
            place = ((m % 1000L) / MS_PER_STEP).toInt()
        )
    }

    fun toMilliseconds(p: Parts): Long =
        p.hours * 3_600_000L + p.minutes * 60_000L + p.seconds * 1000L + p.place * MS_PER_STEP.toLong()

    private fun unit(n: Int, one: String, many: String) = n.toString() + " " + (if (n == 1) one else many)

    /** One hour, 2 minutes, 3 seconds, 30 hundredths. Every part is spoken, including zeros inside, so no part can be confused. */
    fun speak(p: Parts): String =
        unit(p.hours, "hour", "hours") + ", " + unit(p.minutes, "minute", "minutes") + ", " +
            unit(p.seconds, "second", "seconds") + ", " + p.place + " " + PLACE_WORD

    fun speak(ms: Long): String = speak(fromMilliseconds(ms))

    /** Read the four typed parts. Anything that is not a whole number in its place is refused with a sentence, never clamped. */
    fun parse(hours: String, minutes: String, seconds: String, place: String): Result {
        fun whole(text: String, name: String, max: Int?): Int? {
            val t = text.trim()
            return if (t.isEmpty()) 0 else t.toIntOrNull()?.takeIf { it >= 0 && (max == null || it <= max) }
        }
        val h = whole(hours, "hours", null) ?: return Result.Refused("Hours must be a whole number, 0 or more.")
        val m = whole(minutes, "minutes", 59) ?: return Result.Refused("Minutes run from 0 to 59.")
        val s = whole(seconds, "seconds", 59) ?: return Result.Refused("Seconds run from 0 to 59.")
        val c = whole(place, PLACE_WORD, CARRY - 1)
            ?: return Result.Refused("The " + PLACE_WORD + " place runs from 0 to " + (CARRY - 1) + ". " + CARRY + " is one second.")
        return Result.Ok(toMilliseconds(Parts(h, m, s, c)))
    }

    /** The four parts as he types them: numbers separated by spaces, commas, colons or the full stop of the written form. */
    fun typedParts(text: String): List<String> = text.trim().split(Regex("[\\s,:\\.]+")).filter { it.isNotEmpty() }

    /** Two digits, never a locale digit: the written form is the same on every phone. */
    private fun two(text: String): String {
        val t = text.trim()
        return if (t.isEmpty()) "00" else if (t.length == 1 && t[0] in '0'..'9') "0" + t else t
    }

    /** The written form he asked for: hours, a full stop, minutes, a comma, seconds, a comma, hundredths, two digits each.
     * One hour thirty minutes fifteen seconds fifty hundredths is 01.30,15,50. */
    fun written(hours: String, minutes: String, seconds: String, place: String): String =
        two(hours) + "." + two(minutes) + "," + two(seconds) + "," + two(place)

    fun written(ms: Long): String {
        val p = fromMilliseconds(ms)
        return written(p.hours.toString(), p.minutes.toString(), p.seconds.toString(), p.place.toString())
    }

    /** A typed time. Null means it is not four parts yet, so nothing is applied and nothing is refused while he is still typing. */
    fun parseTyped(text: String): Result? {
        val p = typedParts(text)
        return if (p.size != 4) null else parse(p[0], p[1], p[2], p[3])
    }

    /** A new start. It must sit before the end, and the file must hold it. */
    fun checkStart(ms: Long, endMs: Long, durationMs: Long): String? = when {
        ms >= endMs -> "The start must be before the end, which is " + speak(endMs) + "."
        ms > durationMs -> "The file is only " + speak(durationMs) + " long."
        else -> null
    }

    /** A new end. It must sit after the start and inside the file. */
    fun checkEnd(ms: Long, startMs: Long, durationMs: Long): String? = when {
        ms <= startMs -> "The end must be after the start, which is " + speak(startMs) + "."
        ms > durationMs -> "The file ends at " + speak(durationMs) + ". An end later than that is not possible."
        else -> null
    }

    /** Playback inside the chosen start and end. Position outside is brought back inside. */
    fun inside(positionMs: Long, startMs: Long, endMs: Long): Long = positionMs.coerceIn(startMs, maxOf(startMs, endMs))
}
