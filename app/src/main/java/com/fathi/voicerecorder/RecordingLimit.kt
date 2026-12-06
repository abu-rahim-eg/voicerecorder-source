package com.fathi.voicerecorder

import java.math.BigDecimal

/** Exact timer duration parsing. Enabling a timer still requires an explicit clock basis. */
object RecordingLimit {
    val minuteChoices = listOf(5,10,15,20,30,40,50,60)
    fun hours(text: String): Long? = try {
        val input = text.trim()
        require(input.length <= 64 && input.matches(Regex("[0-9]+(\\.[0-9]+)?"))) { "Invalid hours" }
        val hours = BigDecimal(input)
        if (hours.signum() <= 0) null else hours.multiply(BigDecimal(3600000)).longValueExact().takeIf { it > 0 }
    } catch (_: Exception) { null }
    fun reached(limitMs: Long, measuredMs: Long): Boolean = limitMs > 0 && measuredMs >= limitMs
}
