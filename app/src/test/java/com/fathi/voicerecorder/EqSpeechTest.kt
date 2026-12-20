package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class EqSpeechTest {
    @Test fun defaultIsThirtyIsoBandsAndTheCountIsAParameter() {
        val e = EqEngine(); assertEquals(30, e.bands.size)
        assertEquals(25f, e.bands.first().freqHz, 0.01f); assertEquals(20000f, e.bands.last().freqHz, 0.01f)
        e.redistribute(6); assertEquals(6, e.bands.size)
        assertEquals(20f, e.bands.first().freqHz, 0.5f); assertEquals(20000f, e.bands.last().freqHz, 1f)
        e.redistribute(EqEngine.DEFAULT_BANDS); assertEquals(30, e.bands.size)
    }
    @Test fun regionWords() {
        assertEquals("low", EqSpeech.region(100f)); assertEquals("low mid", EqSpeech.region(300f)); assertEquals("mid", EqSpeech.region(1000f))
        assertEquals("high mid", EqSpeech.region(3000f)); assertEquals("high", EqSpeech.region(10000f))
    }
    @Test fun valueIsAWordNeverASign() {
        assertEquals("cut, minus 4 decibels", EqSpeech.gain(-4f)); assertEquals("boost, plus 3 decibels", EqSpeech.gain(3f)); assertEquals("at default", EqSpeech.gain(0f))
        assertEquals("cut, minus 3 and a half decibels", EqSpeech.gain(-3.5f)); assertEquals("at default", EqSpeech.gain(0.04f))
        assertEquals("cut, minus half a decibel", EqSpeech.gain(-0.5f)); assertEquals("boost, plus 2 and a half decibels", EqSpeech.gain(2.5f))
    }
    @Test fun rowSentenceFollowsTheOrder() {
        val b = EqBand(2, freqHz = 300f, gainDb = -4f, q = 1.0f, type = FilterType.LOW_SHELF)
        assertEquals("Band 2, body, below 300 hertz, low shelf, cut, minus 4 decibels, on", EqSpeech.row(b))
        val bell = EqBand(3, freqHz = 1000f, gainDb = 3f, q = 1.414f, type = FilterType.BELL, enabled = false, solo = true)
        val s = EqSpeech.row(bell); assertTrue(s, s.startsWith("Band 3, mid, ")); assertTrue(s, s.endsWith(", boost, plus 3 decibels, off, solo")); assertTrue(s, s.contains(" to "))
        val low = EqSpeech.row(EqBand(1, freqHz = 20f))
        assertTrue(low, low.startsWith("Band 1, sub, "))
        assertTrue(low, low.endsWith(", at default, on"))
        assertTrue(low, low.contains(" hertz, "))
    }
    @Test fun aRangeNeverGoesOutsideTheSettableBand() {
        val top = EqSpeech.row(EqBand(6, freqHz = 20000f))
        assertTrue(top, top.contains(" to 20000 hertz, "))
        assertFalse(top, top.contains("22.46")); assertFalse(top, top.contains("17.7"))
        val bottom = EqSpeech.row(EqBand(1, freqHz = 20f))
        assertTrue(bottom, bottom.contains(", 20 to 22 hertz, "))
        assertFalse(bottom, bottom.contains("18 to"))
        val narrow = EqSpeech.row(EqBand(7, freqHz = 20000f, q = 10f))
        assertTrue(narrow, narrow.contains(" to 20 kilohertz, "))
    }
    @Test fun frequencyWords() {
        assertEquals("200 hertz", EqSpeech.frequency(200f)); assertEquals("1250 hertz", EqSpeech.frequency(1250f)); assertEquals("20 kilohertz", EqSpeech.frequency(20000f))
    }
    @Test fun passFilterSpeaksItsSlope() {
        val b = EqBand(4, freqHz = 80f, type = FilterType.HIGH_PASS, slopeDb = 24)
        assertEquals("Band 4, bass, passes above 80 hertz, high pass, slope 24 decibels per octave, on", EqSpeech.row(b))
    }
    @Test fun stepsStayInsideTheirRanges() {
        assertEquals(20f, EqSpeech.stepFrequency(20f, -1), 0.001f); assertEquals(20000f, EqSpeech.stepFrequency(20000f, 1), 0.001f)
        assertEquals(1059.46f, EqSpeech.stepFrequency(1000f, 1), 0.1f)
        assertEquals(30f, EqSpeech.stepGain(30f, 1), 0f); assertEquals(-30f, EqSpeech.stepGain(-30f, -1), 0f); assertEquals(0.1f, EqSpeech.stepGain(0f, 1), 0f); assertEquals(1f, EqSpeech.stepGainPage(0f, 1), 0f); assertEquals(-0.1f, EqSpeech.stepGain(0f, -1), 0f)
        assertEquals(10f, EqSpeech.stepQ(10f, 1), 0f); assertEquals(0.1f, EqSpeech.stepQ(0.1f, -1), 0f)
        assertEquals(6, EqSpeech.stepSlope(12, -1)); assertEquals(48, EqSpeech.stepSlope(48, 1)); assertEquals(24, EqSpeech.stepSlope(12, 1)); assertEquals(6, EqSpeech.stepSlope(6, -1))
        assertEquals(FilterType.ALL_PASS, EqSpeech.stepType(FilterType.NOTCH, 1)); assertEquals(FilterType.TILT, EqSpeech.stepType(FilterType.BELL, -1)); assertEquals(FilterType.NOTCH, EqSpeech.stepType(FilterType.HIGH_PASS, 1))
    }
    @Test fun typedValuesAreCheckedInTheirRanges() {
        assertEquals(1000f, EqSpeech.parseFrequency("1k")!!, 0.01f); assertEquals(1500f, EqSpeech.parseFrequency("1.5 kHz")!!, 0.01f); assertEquals(800f, EqSpeech.parseFrequency("800 hz")!!, 0.01f)
        assertNull(EqSpeech.parseFrequency("10")); assertNull(EqSpeech.parseFrequency("30k")); assertNull(EqSpeech.parseFrequency("abc"))
        assertEquals(-4f, EqSpeech.parseGain("-4")!!, 0f); assertNull(EqSpeech.parseGain("31")); assertNull(EqSpeech.parseGain("NaN"))
        assertEquals(2f, EqSpeech.parseQ("2")!!, 0f); assertNull(EqSpeech.parseQ("0.05")); assertEquals(36, EqSpeech.parseSlope("36")); assertNull(EqSpeech.parseSlope("3")); assertNull(EqSpeech.parseSlope("9")); assertEquals(6, EqSpeech.parseSlope("6"))
        assertEquals(FilterType.LOW_SHELF, EqSpeech.parseType("low shelf")); assertEquals(FilterType.HIGH_PASS, EqSpeech.parseType("highpass"))
        assertEquals(FilterType.BELL, EqSpeech.parseType("Bell")); assertEquals(FilterType.NOTCH, EqSpeech.parseType("notch")); assertNull(EqSpeech.parseType("banana"))
    }
    @Test fun detailsNameEverything() {
        val d = EqSpeech.details(EqBand(2, freqHz = 300f, gainDb = -4f, q = 1.0f, type = FilterType.BELL))
        assertTrue(d, d.contains("Width Q 1")); assertTrue(d, d.contains("octaves")); assertTrue(d, d.contains("Gain range minus 30 to plus 30 decibels"))
    }
    @Test fun aShapeWithNoGainIsNeverCalledDynamic() {
        // Dynamic scales the band's gain. A notch has none, so the row must not promise it.
        val notch = EqBand(3, freqHz = 1000f, type = FilterType.NOTCH, dynamic = true)
        assertFalse(EqSpeech.row(notch), EqSpeech.row(notch).contains("dynamic"))
        assertFalse(EqSpeech.sentence(notch), EqSpeech.sentence(notch).contains("Dynamic"))
        val bell = EqBand(4, freqHz = 1000f, gainDb = 6f, type = FilterType.BELL, dynamic = true)
        assertTrue(EqSpeech.row(bell), EqSpeech.row(bell).contains("dynamic"))
    }
    @Test fun aPassReportsItsSlopeNotAWidthItDoesNotUse() {
        val pass = EqBand(5, freqHz = 1000f, q = 4.32f, type = FilterType.LOW_PASS, slopeDb = 24)
        val d = EqSpeech.details(pass)
        assertTrue(d, d.contains("Width slope 24 decibels per octave")); assertFalse(d, d.contains("Q 4.32"))
        assertEquals("slope 24 decibels per octave", EqSpeech.width(pass))
    }
}
