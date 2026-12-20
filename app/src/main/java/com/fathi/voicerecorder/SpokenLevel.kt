package com.fathi.voicerecorder

/** A level in decibels, said in words. Whole decibels, and "minus" instead of a dash, because a screen reader reads
 * "-42.7 dBFS" as a dash and a point, and a tenth of a decibel never helps a person listening. */
internal object SpokenLevel {
    fun db(value: Double, unit: String = "dBFS"): String {
        if (!value.isFinite()) return "not known"
        val rounded = Math.round(value).toInt()
        val body = if (rounded < 0) "minus " + (-rounded) else rounded.toString()
        return body + " " + unit
    }
}
