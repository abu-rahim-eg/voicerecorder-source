package com.fathi.voicerecorder

/** A level in decibels, said in words. Whole decibels, and "minus" instead of a dash, because a screen reader reads
 * "-42.7 dBFS" as a dash and a point, and a tenth of a decibel never helps a person listening. */
internal object SpokenLevel {
    /** A linear sample peak as words: whole decibels relative to full scale, "minus" below it and "above full scale"
     * when the samples went over. A peak of 1.0348213 is read out as digits and a point otherwise. */
    fun peak(linear: Double): String {
        if (!linear.isFinite() || linear <= 0.0) return "silent"
        val decibels = 20.0 * kotlin.math.log10(linear)
        val rounded = Math.round(decibels).toInt()
        return if (rounded > 0) rounded.toString() + " decibels above full scale" else db(decibels, "decibels")
    }

    /** The words for a level whose control moves in half decibels: "3 and a half decibels", "half a decibel",
     * "0 decibels". A decimal is never said, and the number he hears is the number that was applied. */
    fun halfPhrase(value: Double, unit: String = "decibels"): String {
        if (!value.isFinite()) return "not known"
        val halves = Math.round(Math.abs(value) * 2.0).toInt()
        val whole = halves / 2
        val half = halves % 2 != 0
        val tail = if (unit.isBlank()) "" else " " + unit
        return when {
            whole == 0 && half -> if (unit.isBlank()) "half" else "half a " + unit.removeSuffix("s")
            whole == 0 -> "0" + tail
            half -> whole.toString() + " and a half" + tail
            else -> whole.toString() + tail
        }
    }

    /** A value whose control moves in quarters, said in words: "2 and a half semitones", "a quarter of a semitone",
     * "three quarters of a semitone". A decimal is never said, and the number he hears is the number that was applied. */
    fun quarterPhrase(quarters: Int, unit: String = "semitones"): String {
        val q = Math.abs(quarters)
        val whole = q / 4
        val rem = q % 4
        val singular = unit.removeSuffix("s")
        val words = when {
            rem == 0 -> if (whole == 0) "0 " + unit else whole.toString() + " " + unit
            whole == 0 -> when (rem) {
                1 -> "a quarter of a " + singular
                2 -> "half a " + singular
                else -> "three quarters of a " + singular
            }
            else -> whole.toString() + " and " + when (rem) {
                1 -> "a quarter " + unit
                2 -> "a half " + unit
                else -> "three quarters " + unit
            }
        }
        return words.trim()
    }

    /** A half-step level with its sign as a word: "minus 3 and a half decibels", "11 decibels". */
    fun halfLevel(value: Double, unit: String = "decibels"): String =
        (if (value < 0) "minus " else "") + halfPhrase(value, unit)

    /** A value whose control moves in tenths, said in words: "12 milliseconds and 3 tenths", "half a millisecond",
     * "a tenth of a millisecond". A decimal is never said, and nothing is rounded away silently. */
    fun tenthsPhrase(tenths: Int, unit: String = "milliseconds"): String {
        val t = Math.abs(tenths)
        val whole = t / 10
        val rem = t % 10
        val singular = unit.removeSuffix("s")
        val words = when {
            rem == 0 -> if (whole == 0) "0 " + unit else whole.toString() + " " + unit
            whole == 0 -> when (rem) {
                1 -> "a tenth of a " + singular
                5 -> "half a " + singular
                else -> rem.toString() + " tenths of a " + singular
            }
            rem == 5 -> whole.toString() + " and a half " + unit
            else -> whole.toString() + " " + unit + " and " + rem + " tenths"
        }
        return words.trim()
    }

    fun db(value: Double, unit: String = "dBFS"): String {
        if (!value.isFinite()) return "not known"
        val rounded = Math.round(value).toInt()
        val body = if (rounded < 0) "minus " + (-rounded) else rounded.toString()
        return body + " " + unit
    }
}
