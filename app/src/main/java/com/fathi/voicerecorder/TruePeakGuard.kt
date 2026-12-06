package com.fathi.voicerecorder

import kotlin.math.*

/** Post-limiter true-peak guard uses constant attenuation, not a claimed oversampled gain envelope. */
internal object TruePeakGuard {
    const val HEADROOM_DB=0.5
    fun attenuation(measuredPeak: Double,ceilingDb: Double): Double {
        require(measuredPeak.isFinite() && measuredPeak>=0 && ceilingDb.isFinite() && ceilingDb in -24.0..0.0)
        if(measuredPeak==0.0)return 1.0
        val allowed=10.0.pow((ceilingDb-HEADROOM_DB)/20)
        return min(1.0,allowed/measuredPeak)
    }
}
