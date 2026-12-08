package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The compressor detector and the de-esser mode are read out on buttons a blind user lands on.
 * They used to be printed as the enum name ("PEAK", "SPLIT_BAND"), which is not words. */
class DynamicsSpeechTest {
    @Test
    fun theDetectorIsSaidInWords() {
        assertEquals("peak", DynamicsAudio.spoken(DynamicsAudio.Detector.PEAK))
        assertEquals("RMS", DynamicsAudio.spoken(DynamicsAudio.Detector.RMS))
        for (d in DynamicsAudio.Detector.values()) {
            // RMS is said as its letters, which is how it is written, so it is the one name that matches.
            if (d != DynamicsAudio.Detector.RMS) assertFalse("A detector must never be read as its enum name: " + d.name, DynamicsAudio.spoken(d).contains(d.name))
        }
    }

    @Test
    fun theDeEssModeIsSaidInWords() {
        assertEquals("wideband", DynamicsAudio.spoken(DynamicsAudio.DeessMode.WIDEBAND))
        assertEquals("split band", DynamicsAudio.spoken(DynamicsAudio.DeessMode.SPLIT_BAND))
        for (m in DynamicsAudio.DeessMode.values()) {
            assertFalse("A mode must never be read as its enum name: " + m.name, DynamicsAudio.spoken(m).contains(m.name))
        }
    }
}
