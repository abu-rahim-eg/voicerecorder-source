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

    fun db(value: Double, unit: String = "dBFS"): String {
        if (!value.isFinite()) return "not known"
        val rounded = Math.round(value).toInt()
        val body = if (rounded < 0) "minus " + (-rounded) else rounded.toString()
        return body + " " + unit
    }
}
