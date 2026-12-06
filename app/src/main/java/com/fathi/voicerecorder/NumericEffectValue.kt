package com.fathi.voicerecorder

import java.math.BigDecimal

/** Direct EQ values, not dB/Q confused with slider coordinates. */
internal object NumericEffectValue {
    fun parse(text: String,minimum: Float,maximum: Float): Float? {
        if(text.length>64 || !text.trim().matches(Regex("-?[0-9]+(\\.[0-9]+)?"))) return null
        return text.trim().toFloatOrNull()?.takeIf { it.isFinite() && it>=minimum && it<=maximum }
    }
    fun step(value: Float,delta: Float,minimum: Float,maximum: Float): Float {
        require(value.isFinite() && delta.isFinite() && minimum.isFinite() && maximum.isFinite() && minimum<=maximum)
        return BigDecimal(value.toString()).add(BigDecimal(delta.toString())).toFloat().coerceIn(minimum,maximum)
    }
}
