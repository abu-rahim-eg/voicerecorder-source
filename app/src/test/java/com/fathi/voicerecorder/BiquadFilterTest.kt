package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class BiquadFilterTest {
    @Test fun supportedExtremaStayFiniteOnImpulseAndLongSilence() {
        for (rate in listOf(8000,44100,48000,96000,192000))
            for (type in FilterType.values())
                for (frequency in listOf(20f,20000f))
                    for (q in listOf(0.1f,10f))
                        for (gain in listOf(-24f,24f)) {
                            val band=EqBand(1,frequency,gain,q,type)
                            val filter=BiquadFilter();filter.configure(band,rate)
                            repeat(4096) { index ->
                                val output=filter.process(if (index == 0) 0.25f else 0f)
                                assertTrue("Non-finite output: $rate/$type/$frequency/$q/$gain",output.isFinite())
                            }
                        }
    }
    @Test fun neutralGainTypesHaveUnityResponse() {
        for (type in listOf(FilterType.BELL,FilterType.LOW_SHELF,FilterType.HIGH_SHELF)) {
            val filter=BiquadFilter();filter.configure(EqBand(1,1000f,0f,1f,type),48000)
            repeat(4096) { i ->
                val sample=(0.25*sin(2*PI*997*i/48000)).toFloat()
                assertEquals(sample,filter.process(sample),1e-6f)
            }
        }
    }
    @Test fun passSlopeEndpointsRemainFinite() {
        for (rate in listOf(8000,48000,192000))
            for (type in listOf(FilterType.LOW_PASS,FilterType.HIGH_PASS))
                for (slope in 12..96 step 12) {
                    val filter=BandFilter();filter.configure(EqBand(1,1000f,0f,0.71f,type,slopeDb=slope),rate)
                    repeat(8192) { i ->
                        val sample=(0.25*sin(2*PI*997*i/rate)).toFloat()
                        assertTrue("Non-finite slope output: $rate/$type/$slope",filter.process(sample).isFinite())
                    }
                }
    }
}
