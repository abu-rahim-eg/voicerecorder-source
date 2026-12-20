package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** The thirty band port: the grid, the layer words, the sentence, saving, and what the engine does to the sound. */
class EqPortTest {
    private val rate = 48000

    private fun engine(vararg bands: EqBand): EqEngine {
        val e = EqEngine(); e.replaceLayout(bands.toList()); return e
    }

    private fun tone(hz: Double, count: Int = 24000): FloatArray =
        FloatArray(count) { (0.5 * sin(2.0 * PI * hz * it / rate)).toFloat() }

    private fun rms(samples: FloatArray, from: Int): Double {
        var sum = 0.0
        for (i in from until samples.size) sum += samples[i].toDouble() * samples[i]
        return sqrt(sum / (samples.size - from))
    }

    /** How much the chain changes the level of a steady tone, measured after the filters have settled. */
    private fun ratio(e: EqEngine, hz: Double, settle: Int = 6000): Double {
        val input = tone(hz)
        val chain = EqChain(e, true); chain.prepare(1, rate)
        val output = FloatArray(input.size) { chain.process(input[it], 0) }
        return rms(output, settle) / rms(input, settle)
    }

    @Test fun thirtyBandsSitOnTheIsoGrid() {
        val e = EqEngine()
        assertEquals(30, e.bands.size)
        assertEquals(25f, e.bands.first().freqHz, 0.01f)
        assertEquals(20000f, e.bands.last().freqHz, 0.01f)
        assertEquals(31.5f, e.bands[1].freqHz, 0.01f)
        assertEquals(1000f, e.bands.first { it.freqHz == 1000f }.freqHz, 0.01f)
        assertEquals(4.32f, e.bands.first().q, 0.001f)
        val freqs = e.bands.map { it.freqHz }
        assertEquals(freqs.sorted(), freqs)
        assertEquals(30, freqs.toSet().size)
    }

    @Test fun sixBandsAreStillAvailableForAnOlderLayout() {
        val e = EqEngine(); e.redistribute(6)
        assertEquals(6, e.bands.size)
        assertEquals(20f, e.bands.first().freqHz, 0.5f)
        assertEquals(20000f, e.bands.last().freqHz, 1f)
    }

    @Test fun addingABandSplitsTheWidestGap() {
        val e = engine(EqBand(1, freqHz = 100f), EqBand(2, freqHz = 20000f))
        val added = e.addBand()
        assertEquals(3, e.bands.size)
        // 100 to 20000 is the widest gap, so the new band lands in its middle and everything is renumbered.
        assertEquals(sqrt(100.0 * 20000.0).toFloat(), added.freqHz, 1f)
        assertEquals(listOf(1, 2, 3), e.bands.map { it.id })
        assertEquals(e.bands.sortedBy { it.freqHz }.map { it.freqHz }, e.bands.map { it.freqHz })
    }

    @Test fun theBandCountStopsAtThirtySix() {
        val e = EqEngine()
        while (e.canAddBand) e.addBand()
        assertEquals(EqEngine.MAX_BANDS, e.bands.size)
        assertFalse(e.canAddBand)
        try { e.addBand(); fail() } catch (_: IllegalStateException) {}
        assertEquals(EqEngine.MAX_BANDS, e.bands.size)
    }

    @Test fun layerWordsCoverTheWholeRange() {
        assertEquals("sub", EqSpeech.layer(25f))
        assertEquals("bass", EqSpeech.layer(63f))
        assertEquals("warmth", EqSpeech.layer(100f))
        assertEquals("body", EqSpeech.layer(250f))
        assertEquals("clarity", EqSpeech.layer(500f))
        assertEquals("mid", EqSpeech.layer(1000f))
        assertEquals("presence", EqSpeech.layer(2000f))
        assertEquals("detail", EqSpeech.layer(4000f))
        assertEquals("brilliance", EqSpeech.layer(8000f))
        assertEquals("air", EqSpeech.layer(16000f))
    }

    @Test fun theSentenceCarriesTheWholeBand() {
        val b = EqBand(7, freqHz = 1000f, gainDb = 3f, q = 4.32f, type = FilterType.BELL,
            dynamic = true, dynThresholdDb = -30f, dynRatio = 4f, solo = true)
        val s = EqSpeech.sentence(b)
        assertTrue(s, s.startsWith("Band 7, mid. "))
        assertTrue(s, s.contains("From 884 to 1116 hertz. "))
        assertTrue(s, s.contains("Bell. "))
        assertTrue(s, s.contains("boost, plus 3 decibels, in a range of minus 30 to plus 30 decibels. "))
        assertTrue(s, s.contains("On."))
        assertTrue(s, s.contains("Dynamic from minus 30 decibels, ratio 4 to 1."))
        assertTrue(s, s.contains("Solo: you hear only this band's region."))
        val muted = EqSpeech.sentence(b.copy().also { it.regionAudible = false })
        assertTrue(muted, muted.contains("Muted. That region is taken out of the sound."))
        val pass = EqSpeech.sentence(EqBand(4, freqHz = 80f, type = FilterType.HIGH_PASS, slopeDb = 24))
        assertTrue(pass, pass.contains("24 decibels per octave."))
        val shelf = EqSpeech.sentence(EqBand(5, freqHz = 100f, type = FilterType.LOW_SHELF, gainDb = 2f, shelfSlope = 0))
        assertTrue(shelf, shelf.contains("Shelf slope gentle."))
        val notch = EqSpeech.sentence(EqBand(6, freqHz = 1000f, type = FilterType.NOTCH, notchDepthDb = 12f))
        assertTrue(notch, notch.contains("Cutting 12 decibels."))
        val monitor = EqSpeech.sentence(EqBand(8, freqHz = 2000f, monitor = true))
        assertTrue(monitor, monitor.contains("Monitor: you hear the mix without this band."))
    }

    @Test fun anOlderNineFieldRowStillLoads() {
        val old = "meta,3.0,false;1,1000.0,2.0,4.3,BELL,true,false,12,true;2,200.0,-4.0,1.0,LOW_SHELF,true,false,24,false"
        val snap = EqSnapshot.decode(old)
        assertEquals(3f, snap.outputGainDb, 0f)
        assertEquals(2, snap.bands.size)
        val first = snap.bands[0]
        assertFalse(first.monitor); assertFalse(first.dynamic)
        assertEquals(-30f, first.dynThresholdDb, 0f)
        assertEquals(4f, first.dynRatio, 0f)
        assertEquals(5f, first.dynAttackMs, 0f)
        assertEquals(120f, first.dynReleaseMs, 0f)
        assertEquals(60f, first.notchDepthDb, 0f)
        assertEquals(1, first.shelfSlope)
        assertFalse(snap.bands[1].regionAudible)
    }

    @Test fun everyNewSettingSurvivesSaveAndLoad() {
        val e = EqEngine()
        val b = e.bands[10]
        b.monitor = true; b.dynamic = true; b.dynThresholdDb = -12f; b.dynRatio = 9f
        b.dynAttackMs = 2.5f; b.dynReleaseMs = 300f; b.notchDepthDb = 18f; b.shelfSlope = 2
        b.type = FilterType.NOTCH; b.slopeDb = 6
        e.listenOnly = true
        val text = EqSnapshot.capture(e).encode()
        val back = EqSnapshot.decode(text)
        val same = back.bands.first { it.id == b.id }
        assertEquals(-12f, same.dynThresholdDb, 0f)
        assertEquals(9f, same.dynRatio, 0f)
        assertEquals(2.5f, same.dynAttackMs, 0f)
        assertEquals(300f, same.dynReleaseMs, 0f)
        assertEquals(18f, same.notchDepthDb, 0f)
        assertEquals(2, same.shelfSlope)
        assertEquals(6, same.slopeDb)
        assertTrue(same.monitor); assertTrue(same.dynamic)
        assertEquals(FilterType.NOTCH, same.type)
        // Listen only is a listening state, never part of the saved settings.
        assertFalse(EqSnapshot.decode(text).let { s -> EqEngine().also { s.applyTo(it) }.listenOnly })
    }

    @Test fun aBellBoostsItsOwnFrequency() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f))
        val r = ratio(e, 1000.0)
        assertTrue("ratio $r", r > 3.5 && r < 4.4)
    }

    @Test fun aMutedBandSkipsItsShapeAndItsDynamic() {
        val muted = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f, regionAudible = false, dynamic = true, dynThresholdDb = -40f))
        val r = ratio(muted, 1000.0)
        assertTrue("muted ratio $r", abs(r - 1.0) < 0.02)
    }

    @Test fun aDynamicBandDoesNothingBelowItsThreshold() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f, dynamic = true, dynThresholdDb = 0f, dynRatio = 4f))
        val r = ratio(e, 1000.0)
        assertTrue("below threshold ratio $r", abs(r - 1.0) < 0.05)
    }

    @Test fun aDynamicBandAppliesItsGainAboveItsThreshold() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f, dynamic = true, dynThresholdDb = -40f, dynRatio = 4f))
        val r = ratio(e, 1000.0)
        assertTrue("above threshold ratio $r", r > 1.5 && r < 4.2)
    }

    @Test fun monitorTakesTheBandOutOfTheMix() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 0f, q = 4.32f, monitor = true))
        val r = ratio(e, 1000.0)
        assertTrue("monitor ratio $r", r < 0.3)
    }

    @Test fun soloHearsOnlyItsOwnRegion() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 0f, q = 4.32f, solo = true), EqBand(2, freqHz = 6000f, gainDb = 9f, q = 4.32f))
        val at = ratio(e, 1000.0)
        val away = ratio(e, 6000.0)
        assertTrue("solo at its own frequency $at", at > 0.6)
        assertTrue("solo away from it $away", away < 0.2)
    }

    @Test fun allPassKeepsTheLevel() {
        val e = engine(EqBand(1, freqHz = 1000f, q = 4.32f, type = FilterType.ALL_PASS))
        val r = ratio(e, 1000.0)
        assertTrue("all pass ratio $r", abs(r - 1.0) < 0.05)
    }

    @Test fun tiltLeansTheTwoEndsOppositeWays() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 6f, q = 4.32f, type = FilterType.TILT))
        val low = ratio(e, 100.0)
        val pivot = ratio(e, 1000.0)
        val high = ratio(e, 8000.0)
        assertTrue("low end $low", low < 0.8)
        assertTrue("high end $high", high > 1.2)
        assertTrue("pivot $pivot", abs(pivot - 1.0) < 0.25)
    }

    @Test fun notchDepthCutsLessThanAFullKill() {
        val full = engine(EqBand(1, freqHz = 1000f, q = 4.32f, type = FilterType.NOTCH, notchDepthDb = 60f))
        val partial = engine(EqBand(1, freqHz = 1000f, q = 4.32f, type = FilterType.NOTCH, notchDepthDb = 12f))
        val fullRatio = ratio(full, 1000.0)
        val partialRatio = ratio(partial, 1000.0)
        assertTrue("full $fullRatio", fullRatio < 0.05)
        assertTrue("partial $partialRatio", partialRatio > 0.1 && partialRatio < 0.8)
    }

    @Test fun theGainRangeIsMinusThirtyToPlusThirtyOnEveryBand() {
        val inside = engine(EqBand(1, freqHz = 1000f, gainDb = 20f, q = 4.32f))
        val top = engine(EqBand(1, freqHz = 1000f, gainDb = 30f, q = 4.32f))
        val over = engine(EqBand(1, freqHz = 1000f, gainDb = 30f, q = 4.32f)); over.bands[0].gainDb = 40f // as if set past the range behind the screen's back; the chain still holds it at 30
        val insideRatio = ratio(inside, 1000.0); val topRatio = ratio(top, 1000.0); val overRatio = ratio(over, 1000.0)
        // 20 dB is not clamped early: ten times the amplitude, not four.
        assertTrue("inside $insideRatio", insideRatio > 8.0 && insideRatio < 11.5)
        // Exactly 30 dB works, and 40 dB is held at 30.
        assertTrue("top $topRatio", topRatio > 25.0)
        assertEquals(topRatio, overRatio, topRatio * 0.02)
    }

    @Test fun minusAndPlusThirtySaveLoadAndAreSpokenWithSigns() {
        val e = EqEngine()
        e.bands[3].gainDb = 30f; e.bands[4].gainDb = -30f
        val back = EqSnapshot.decode(EqSnapshot.capture(e).encode())
        assertEquals(30f, back.bands[3].gainDb, 0f); assertEquals(-30f, back.bands[4].gainDb, 0f)
        assertEquals("boost, plus 30 decibels", EqSpeech.gain(30f)); assertEquals("cut, minus 30 decibels", EqSpeech.gain(-30f))
        assertEquals(30f, EqSpeech.parseGain("30")!!, 0f); assertEquals(-30f, EqSpeech.parseGain("-30")!!, 0f)
        assertTrue(EqSpeech.sentence(back.bands[3]).contains("in a range of minus 30 to plus 30 decibels"))
    }

    @Test fun anOlderLayoutWithATwelveOrTwentyFourRangeLoadsAndTheRangeIsThirty() {
        val old = "meta,0.0,false;1,1000.0,18.0,4.32,BELL,true,false,12,true,false,false,-30.0,4.0,5.0,120.0,60.0,1,12"
        val b = EqSnapshot.decode(old).bands.single()
        assertEquals(18f, b.gainDb, 0f)
        assertEquals(30f, EqEngine.GAIN_LIMIT_DB, 0f)
    }

    @Test fun dynamicValuesAreSpokenWithSignsAndStayInRange() {
        assertEquals("minus 30 decibels", EqSpeech.threshold(-30f)); assertEquals("0 decibels", EqSpeech.threshold(0f))
        assertEquals("4 to 1", EqSpeech.ratio(4f)); assertEquals("5 milliseconds", EqSpeech.milliseconds(5f))
        assertEquals(-60f, EqSpeech.stepDynThreshold(-60f, -1), 0f); assertEquals(0f, EqSpeech.stepDynThreshold(0f, 1), 0f)
        assertEquals(1f, EqSpeech.stepDynRatio(1f, -1), 0f); assertEquals(20f, EqSpeech.stepDynRatio(20f, 1), 0f)
        assertEquals(100f, EqSpeech.stepDynAttack(100f, 1), 0f); assertEquals(2000f, EqSpeech.stepDynRelease(2000f, 1), 0f)
        assertNull(EqSpeech.parseDynThreshold("5")); assertEquals(-12f, EqSpeech.parseDynThreshold("-12")!!, 0f)
        assertEquals("plus 3", EqSpeech.signed(3.0)); assertEquals("minus 12", EqSpeech.signed(-12.0))
    }

    @Test fun listenOnlyOnlyAffectsTheLivePreviewChainNeverRenderOrExport() {
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f)); e.listenOnly = true
        val input = tone(1000.0)
        fun gainOf(chain: EqChain): Double {
            chain.prepare(1, rate); val out = FloatArray(input.size) { chain.process(input[it], 0) }
            return rms(out, 6000) / rms(input, 6000)
        }
        assertTrue("render chain must still filter", gainOf(EqChain(e, true)) > 3.0)
        assertTrue("default chain must still filter", gainOf(EqChain(e)) > 3.0)
        assertEquals(1.0, gainOf(EqChain(e, false, true)), 0.001)
    }

    @Test fun aLowDynamicBandIsNotReadAsSilentTwiceACycle() {
        val b = EqBand(1, freqHz = 40f, gainDb = 12f, q = 4.32f, dynamic = true, dynThresholdDb = -30f, dynRatio = 20f, dynAttackMs = 5f, dynReleaseMs = 120f)
        val e = engine(b)
        val input = FloatArray(48000) { (0.5 * sin(2.0 * PI * 40.0 * it / rate)).toFloat() }
        val chain = EqChain(e); chain.prepare(1, rate)
        val out = FloatArray(input.size) { chain.process(input[it], 0) }
        val g = DoubleArray(10) { k -> rms(out.copyOfRange(24000 + k * 2000, 26000 + k * 2000), 0) / rms(input.copyOfRange(24000 + k * 2000, 26000 + k * 2000), 0) }
        assertTrue("steady lift expected, saw ${g.toList()}", g.max() - g.min() < 0.15 * g.max())
    }

    @Test fun aTwelveDecibelPassIsButterworthNotTheBandsOwnWidth() {
        // At the cutoff a Butterworth pass is 0.707 of the input. The band's own width of 4.32 would make it about 4.3 times louder.
        val e = engine(EqBand(1, freqHz = 1000f, q = 4.32f, type = FilterType.LOW_PASS, slopeDb = 12))
        val input = tone(1000.0); val chain = EqChain(e); chain.prepare(1, rate)
        val out = FloatArray(input.size) { chain.process(input[it], 0) }
        val g = rms(out, 6000) / rms(input, 6000)
        assertEquals(0.7071, g, 0.03)
    }

    @Test fun aDynamicNotchDoesNothing() {
        // Notch has no gain for the dynamic change to scale, so the band is a plain notch and adds no lift.
        val e = engine(EqBand(1, freqHz = 1000f, gainDb = 12f, q = 4.32f, type = FilterType.NOTCH, notchDepthDb = 3f, dynamic = true))
        val input = tone(1000.0); val chain = EqChain(e); chain.prepare(1, rate)
        val out = FloatArray(input.size) { chain.process(input[it], 0) }
        assertTrue("no lift expected, saw " + (rms(out, 6000) / rms(input, 6000)), rms(out, 6000) / rms(input, 6000) <= 1.01)
    }
}
