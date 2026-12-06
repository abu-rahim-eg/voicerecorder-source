package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class TempoPitchSettingsTest {
    private class Mem : TempoPitchSettings.Store {
        val m = mutableMapOf<String, Any?>()
        override fun getInt(key: String, default: Int) = (m[key] as? Int) ?: default
        override fun getBoolean(key: String, default: Boolean) = (m[key] as? Boolean) ?: default
        override fun getString(key: String) = m[key] as? String
        override fun clear() = m.clear()
        override fun commit(ints: Map<String, Int>, booleans: Map<String, Boolean>, string: Pair<String, String?>) {
            m.putAll(ints); m.putAll(booleans); if (string.second == null) m.remove(string.first) else m[string.first] = string.second
        }
    }
    @Test fun defaultsAreHundredZeroKeepOnLiveOff() {
        val v = TempoPitchSettings.load(Mem())
        assertEquals(TempoPitchSettings.Values(100, 0, true, true, null), v)
    }
    @Test fun roundTripAndForget() {
        val s = Mem()
        TempoPitchSettings.save(s, TempoPitchSettings.Values(150, 5, true, false, TempoPitchFormat.FLAC))
        assertEquals(TempoPitchSettings.Values(150, 5, true, false, TempoPitchFormat.FLAC), TempoPitchSettings.load(s))
        TempoPitchSettings.forget(s)
        assertEquals(TempoPitchSettings.Values(), TempoPitchSettings.load(s))
    }
    @Test fun badStoredValuesAreClampedAndTapeZeroesPitch() {
        val s = Mem(); s.m["tempo_percent"] = 900; s.m["pitch_quarters"] = -400; s.m["format"] = "OGG"
        assertEquals(TempoPitchSettings.Values(200, -48, true, true, null), TempoPitchSettings.load(s))
        TempoPitchSettings.save(s, TempoPitchSettings.Values(120, 5, false, false, null))
        assertEquals(0, TempoPitchSettings.load(s).pitchQuarters)
    }
}

class TempoPitchTapeParamsTest {
    @Test fun tapeIgnoresPitchAndHasOwnSuffix() {
        val p = TempoPitchParams.clamped(1.5f, 7f, keepPitch = false)
        assertEquals(0f, p.pitchSemitones, 0f); assertFalse(p.keepPitch)
        assertEquals("_t150_tape", p.fileSuffix())
        assertTrue(TempoPitchParams.clamped(1f, 7f, false).isIdentity)
        assertFalse(TempoPitchParams(1f, 7f).isIdentity)
    }
    @Test fun sonicTapeChangesLengthAndKeepsNothingElse() {
        val rate = 16000; val pcm = ShortArray(rate * 2) { (8000 * Math.sin(2 * Math.PI * 200 * it / rate)).toInt().toShort() }
        val keep = SonicEngine().process(pcm, rate, 1, TempoPitchParams(1.5f, 0f, true), {}, { false })!!
        val tape = SonicEngine().process(pcm, rate, 1, TempoPitchParams(1.5f, 0f, false), {}, { false })!!
        fun zc(a: ShortArray) = (1 until a.size).count { (a[it - 1] < 0) != (a[it] < 0) }.toDouble() / a.size * rate / 2
        assertEquals(200.0, zc(keep), 15.0)       // pitch kept
        assertEquals(300.0, zc(tape), 20.0)       // pitch moved with speed
        assertEquals(pcm.size / 1.5, keep.size.toDouble(), pcm.size * 0.03)
        assertEquals(pcm.size / 1.5, tape.size.toDouble(), pcm.size * 0.03)
    }
}

class PitchStepsTest {
    @Test fun spokenValues() {
        assertEquals("plus 1.25 semitones", PitchSteps.spoken(5)); assertEquals("minus 0.5 semitones", PitchSteps.spoken(-2))
        assertEquals("0 semitones", PitchSteps.spoken(0)); assertEquals("plus 1 semitone", PitchSteps.spoken(4))
        assertEquals("plus 12 semitones", PitchSteps.spoken(48)); assertEquals("minus 0.25 semitones", PitchSteps.spoken(-1))
        assertEquals("plus 0.75 semitones", PitchSteps.spoken(3))
    }
    @Test fun stepsAreExactQuarters() {
        var q = 0; repeat(5) { q++ }
        assertEquals(1.25f, PitchSteps.semitones(q), 0f)
        assertEquals(-12f, PitchSteps.semitones(PitchSteps.clamp(-100)), 0f); assertEquals(12f, PitchSteps.semitones(PitchSteps.clamp(100)), 0f)
        assertEquals(97, (PitchSteps.MIN..PitchSteps.MAX).count())
    }
    @Test fun parseAcceptsOnlyQuarterMultiplesInRange() {
        assertEquals(5, PitchSteps.parse("1.25")); assertEquals(5, PitchSteps.parse("+1.25")); assertEquals(-2, PitchSteps.parse("-0.5"))
        assertEquals(5, PitchSteps.parse("1,25")); assertEquals(48, PitchSteps.parse("12")); assertEquals(-48, PitchSteps.parse("-12"))
        assertNull(PitchSteps.parse("1.3")); assertNull(PitchSteps.parse("12.25")); assertNull(PitchSteps.parse("abc")); assertNull(PitchSteps.parse("NaN")); assertNull(PitchSteps.parse(""))
    }
    @Test fun suffixKeepsQuartersApart() {
        assertEquals("_t100_p+1.25", TempoPitchParams(1f, 1.25f).fileSuffix()); assertEquals("_t100_p+1", TempoPitchParams(1f, 1f).fileSuffix())
        assertEquals("_t100_p-0.5", TempoPitchParams(1f, -0.5f).fileSuffix()); assertEquals("_t125_p+3", TempoPitchParams(1.25f, 3f).fileSuffix())
        assertEquals("_t100_p-2", TempoPitchParams(1f, -2f).fileSuffix())
    }
    @Test fun quarterPitchMovesFrequency() {
        val rate = 16000; val pcm = ShortArray(rate * 2) { (8000 * Math.sin(2 * Math.PI * 200 * it / rate)).toInt().toShort() }
        val out = SonicEngine().process(pcm, rate, 1, TempoPitchParams(1f, 0.25f), {}, { false })!!
        val hz = (1 until out.size).count { (out[it - 1] < 0) != (out[it] < 0) }.toDouble() / out.size * rate / 2
        assertEquals(200.0 * Math.pow(2.0, 0.25 / 12), hz, 3.0)
    }
}
