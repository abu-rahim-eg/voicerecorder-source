package com.fathi.voicerecorder

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    private fun set(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0
        a1 = na1 / na0; a2 = na2 / na0
    }

    fun configure(band: EqBand, sampleRate: Int, qOverride: Double? = null) {
        val f = band.freqHz.toDouble().coerceIn(10.0, sampleRate * 0.49)
        val w0 = 2.0 * PI * f / sampleRate
        val c = cos(w0)
        val q = (qOverride ?: band.q.toDouble()).coerceAtLeast(0.05)
        val alpha = sin(w0) / (2.0 * q)
        val a = 10.0.pow(band.gainDb / 40.0)
        val sa = sqrt(a)
        when (band.type) {
            FilterType.BELL -> set(
                1 + alpha * a, -2 * c, 1 - alpha * a,
                1 + alpha / a, -2 * c, 1 - alpha / a
            )
            FilterType.LOW_SHELF -> set(
                a * ((a + 1) - (a - 1) * c + 2 * sa * alpha),
                2 * a * ((a - 1) - (a + 1) * c),
                a * ((a + 1) - (a - 1) * c - 2 * sa * alpha),
                (a + 1) + (a - 1) * c + 2 * sa * alpha,
                -2 * ((a - 1) + (a + 1) * c),
                (a + 1) + (a - 1) * c - 2 * sa * alpha
            )
            FilterType.HIGH_SHELF -> set(
                a * ((a + 1) + (a - 1) * c + 2 * sa * alpha),
                -2 * a * ((a - 1) + (a + 1) * c),
                a * ((a + 1) + (a - 1) * c - 2 * sa * alpha),
                (a + 1) - (a - 1) * c + 2 * sa * alpha,
                2 * ((a - 1) - (a + 1) * c),
                (a + 1) - (a - 1) * c - 2 * sa * alpha
            )
            FilterType.LOW_PASS -> set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            FilterType.HIGH_PASS -> set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            FilterType.NOTCH -> set(1.0, -2 * c, 1.0, 1 + alpha, -2 * c, 1 - alpha)
            // All pass: magnitude untouched, phase turned. No gain.
            FilterType.ALL_PASS -> set(1 - alpha, -2 * c, 1 + alpha, 1 + alpha, -2 * c, 1 - alpha)
            // Tilt is built from two shelves by BandFilter; alone it is a straight wire.
            FilterType.TILT -> set(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
        }
    }

    fun configureBandpass(freqHz: Float, q: Float, sampleRate: Int) {
        val f = freqHz.toDouble().coerceIn(10.0, sampleRate * 0.49)
        val w0 = 2.0 * PI * f / sampleRate
        val alpha = sin(w0) / (2.0 * q.toDouble().coerceAtLeast(0.05))
        set(alpha, 0.0, -alpha, 1 + alpha, -2 * cos(w0), 1 - alpha)
    }

    fun process(input: Float): Float {
        val x = input.toDouble()
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y.toFloat()
    }
}

/** One pole stage, for the six decibel per octave slope, which is a single pole. */
class OnePoleFilter {
    private var a = 1.0
    private var y = 0.0
    private var highPass = false

    fun configure(type: FilterType, freqHz: Float, sampleRate: Int) {
        val f = freqHz.toDouble().coerceIn(10.0, sampleRate * 0.49)
        a = 1.0 - exp(-2.0 * PI * f / sampleRate)
        highPass = type == FilterType.HIGH_PASS
        y = 0.0
    }

    fun process(input: Float): Float {
        val x = input.toDouble()
        y += a * (x - y)
        return (if (highPass) x - y else y).toFloat()
    }
}
