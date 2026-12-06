package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class TempoPitchParamsTest {
    @Test fun clampsToRange() {
        val p = TempoPitchParams.clamped(5f, -40f)
        assertEquals(2.0f, p.tempo, 0f); assertEquals(-12f, p.pitchSemitones, 0f)
    }
    @Test fun octaveIsRatioTwo() {
        assertEquals(2.0f, TempoPitchParams(1f, 12f).pitchRatio, 1e-5f)
        assertEquals(0.5f, TempoPitchParams(1f, -12f).pitchRatio, 1e-5f)
    }
    @Test fun suffixAndIdentity() {
        assertEquals("_t125_p+3", TempoPitchParams(1.25f, 3f).fileSuffix())
        assertEquals("_t100_p-2", TempoPitchParams(1f, -2f).fileSuffix())
        assertTrue(TempoPitchParams(1f, 0f).isIdentity)
    }
}
