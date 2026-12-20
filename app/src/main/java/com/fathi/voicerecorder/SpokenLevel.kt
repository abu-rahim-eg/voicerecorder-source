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

    fun db(value: Double, unit: String = "dBFS"): String {
        if (!value.isFinite()) return "not known"
        val rounded = Math.round(value).toInt()
        val body = if (rounded < 0) "minus " + (-rounded) else rounded.toString()
        return body + " " + unit
    }
}
