package com.fathi.voicerecorder

import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The microphone plus system audio mix. Two sources summed at full scale clip, and a quiet pair stays
 * unheard: these checks cover the loud case, the quiet case and a level set by hand. */
class AutoMixTest {
    private val rate = 48000
    private val frames = 1024
    // -1 dBFS, rounded the way the mixer rounds its output: the peak sample of a trimmed block
    // lands on the rounded ceiling, not on the floor of it.
    private val ceilingSamples = Math.round(32767.0 * Math.pow(10.0, -1.0 / 20.0)).toInt()

    private fun sine(amplitude: Double, hz: Double): ShortArray =
        ShortArray(frames) { (amplitude * 32767.0 * sin(2.0 * Math.PI * hz * it / rate)).toInt().toShort() }

    private fun worst(samples: ShortArray): Int = (0 until frames).maxOf { abs(samples[it].toInt()) }

    @Test
    fun bothSourcesLoudNeverClip() {
        val mic = sine(0.9, 220.0)
        val system = sine(0.9, 330.0)
        val rawPeak = (0 until frames).maxOf { abs(mic[it].toInt() + system[it].toInt()) }
        assertTrue("the plain sum has to clip, or this check proves nothing", rawPeak > 32767)

        val mixer = AutoMix(rate, AutoMix.Settings())
        val out = ShortArray(frames)
        var peak = 0
        repeat(200) {
            mixer.mix(mic, system, frames, out)
            peak = maxOf(peak, worst(out))
        }
        assertTrue("the mix clipped at $peak", peak <= 32767)
        assertTrue("the mix has to stay under the ceiling, peak was $peak", peak <= ceilingSamples)
        assertTrue("the notice has to say leveling is on", mixer.notice().contains("Automatic leveling is on"))
        assertTrue("both sources have to be lowered, microphone " + mixer.micGainDb + " system audio " + mixer.systemGainDb,
            mixer.micGainDb < 0.0 && mixer.systemGainDb < 0.0)
    }

    @Test
    fun aQuietPairIsBroughtUp() {
        val mic = sine(0.01, 220.0)
        val system = sine(0.01, 330.0)
        val mixer = AutoMix(rate, AutoMix.Settings())
        val out = ShortArray(frames)
        val before = worst(mic)
        repeat(200) { mixer.mix(mic, system, frames, out) }
        assertTrue("the microphone has to be lifted, it settled at " + mixer.micGainDb, mixer.micGainDb > 12.0)
        assertTrue("the system audio has to be lifted, it settled at " + mixer.systemGainDb, mixer.systemGainDb > 12.0)
        assertTrue("the quiet pair has to come up, $before to " + worst(out), worst(out) > before * 4)
        assertTrue("nothing was lowered here", !mixer.notice().contains("held under the ceiling"))
    }

    @Test
    fun aLevelSetByHandWinsOverTheAutomaticOne() {
        val mic = sine(0.9, 220.0)
        val system = sine(0.9, 330.0)
        val mixer = AutoMix(rate, AutoMix.Settings(automatic = true, micDb = -6.0))
        val out = ShortArray(frames)
        repeat(50) { mixer.mix(mic, system, frames, out) }
        assertEquals("the microphone keeps the level set by hand", -6.0, mixer.micGainDb, 1e-9)
        assertTrue("the system audio is still levelled by the app, it settled at " + mixer.systemGainDb,
            mixer.systemGainDb < -3.0)
        val notice = mixer.notice()
        assertTrue("the notice has to say leveling is on: " + notice, notice.contains("Automatic leveling is on"))
        assertTrue("the notice has to say the microphone is set by hand: " + notice,
            notice.contains("microphone level is set by hand at minus 6 decibels"))
    }

    @Test
    fun levelingOffLeavesBothSourcesAtTheirOwnLevelsButStillStopsClipping() {
        val mic = sine(0.9, 220.0)
        val system = sine(0.9, 330.0)
        val mixer = AutoMix(rate, AutoMix.Settings(automatic = false))
        val out = ShortArray(frames)
        var peak = 0
        repeat(20) {
            mixer.mix(mic, system, frames, out)
            peak = maxOf(peak, worst(out))
        }
        assertEquals(0.0, mixer.micGainDb, 1e-9)
        assertEquals(0.0, mixer.systemGainDb, 1e-9)
        assertTrue("even with leveling off the mix must not clip, peak $peak", peak <= ceilingSamples)
        assertTrue("the notice has to say leveling is off", mixer.notice().contains("Automatic leveling is off"))
    }

    @Test
    fun theByteMixerWritesTheMixedAudioBackIntoTheMicrophoneBuffer() {
        val mixer = AutoMix(rate, AutoMix.Settings())
        val micBytes = ByteArray(frames * 2)
        val systemBytes = ByteArray(frames * 2)
        for (i in 0 until frames) {
            val m = (8000 * sin(2.0 * Math.PI * 220.0 * i / rate)).toInt()
            val s = (8000 * sin(2.0 * Math.PI * 330.0 * i / rate)).toInt()
            micBytes[2 * i] = (m and 0xff).toByte()
            micBytes[2 * i + 1] = ((m shr 8) and 0xff).toByte()
            systemBytes[2 * i] = (s and 0xff).toByte()
            systemBytes[2 * i + 1] = ((s shr 8) and 0xff).toByte()
        }
        val systemCopy = systemBytes.copyOf()
        repeat(20) { mixer.mixBytes(micBytes, systemBytes, micBytes.size) }
        assertTrue("the system buffer is read only", systemCopy.contentEquals(systemBytes))
        val decoded = ShortArray(frames) { ((micBytes[2 * it + 1].toInt() shl 8) or (micBytes[2 * it].toInt() and 0xff)).toShort() }
        assertTrue("the mixed audio has to land in the microphone buffer", worst(decoded) > 1000)
    }
}
