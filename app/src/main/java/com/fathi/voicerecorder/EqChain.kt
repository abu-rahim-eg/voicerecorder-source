package com.fathi.voicerecorder

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** One band's filter, built from the shape and only the controls that shape uses. */
class BandFilter {
    private val stages = Array(4) { BiquadFilter() }
    private var n = 0
    private val onePole = OnePoleFilter()
    private var onePoleMode = false

    companion object {
        fun shelfQ(shelfSlope: Int): Float = when (shelfSlope) {
            0 -> 0.50f
            2 -> 1.00f
            else -> 0.71f
        }
    }

    fun configure(b: EqBand, sampleRate: Int) {
        onePoleMode = false
        when (b.type) {
            FilterType.LOW_PASS, FilterType.HIGH_PASS -> {
                if (b.slopeDb <= 6) {
                    onePoleMode = true; n = 0
                    onePole.configure(b.type, b.freqHz, sampleRate)
                } else {
                    // Every slope, 12 decibels included, is the Butterworth spread across its sections, so a band's own
                    // width never leaks into a slope. A pass has no width of its own; the stored width waits unused.
                    n = (b.slopeDb / 12).coerceIn(1, 4)
                    val order = 2 * n
                    for (k in 1..n) {
                        val q = 1.0 / (2.0 * cos(PI * (2 * k - 1) / (2.0 * order)))
                        stages[k - 1].configure(b, sampleRate, q)
                    }
                }
            }
            FilterType.TILT -> {
                // One gain that leans the two ends opposite ways around 1000 hertz, whatever the band's frequency says.
                n = 2
                stages[0].configure(b.copy(type = FilterType.LOW_SHELF, freqHz = 1000f, gainDb = -b.gainDb / 2f, q = 0.71f), sampleRate)
                stages[1].configure(b.copy(type = FilterType.HIGH_SHELF, freqHz = 1000f, gainDb = b.gainDb / 2f, q = 0.71f), sampleRate)
            }
            FilterType.NOTCH -> {
                if (b.notchDepthDb >= 59f) {
                    n = 2
                    stages[0].configure(b, sampleRate); stages[1].configure(b, sampleRate)
                } else {
                    // Below a full kill the depth is a peaking cut at the band's own width, so depth changes the filter itself.
                    n = 1
                    stages[0].configure(b.copy(type = FilterType.BELL, gainDb = -b.notchDepthDb), sampleRate)
                }
            }
            FilterType.LOW_SHELF, FilterType.HIGH_SHELF -> {
                n = 1
                stages[0].configure(b.copy(q = shelfQ(b.shelfSlope)), sampleRate)
            }
            else -> { n = 1; stages[0].configure(b, sampleRate) }
        }
    }

    fun process(x: Float): Float {
        if (onePoleMode) return onePole.process(x)
        var y = x
        for (i in 0 until n) y = stages[i].process(y)
        return y
    }
}

/** honorListenOnly is true only for the live preview chain. Render, export and recording chains never honour it, so a listen only key can never leave the filters off a finished file. */
class EqChain(private val engine: EqEngine, private val renderedRegionMask: Boolean = false, private val honorListenOnly: Boolean = false) {
    private val chain = HashMap<Int, Array<BandFilter>>()
    private val soloChain = HashMap<Int, Array<BiquadFilter>>()
    private val dynBand = HashMap<Int, Array<BiquadFilter>>()
    private val dynEnv = HashMap<Int, DoubleArray>()
    private val monitorCut = HashMap<Int, Array<Array<BiquadFilter>>>()
    private var solos: List<EqBand> = emptyList()
    private var active: List<EqBand> = emptyList()
    private var dynamics: List<EqBand> = emptyList()
    private var monitors: List<EqBand> = emptyList()
    private var dynAttack = HashMap<Int, Double>()
    private var dynRelease = HashMap<Int, Double>()
    private var dynLinear = HashMap<Int, Double>()
    private var dynThreshold = HashMap<Int, Double>()
    private val dynDetect = HashMap<Int, DoubleArray>()
    private var dynDecay = HashMap<Int, Double>()
    private var dynRatio = HashMap<Int, Double>()
    private var outGain = 1f
    private var configuredChannels = 0
    private var configuredRate = 0

    fun reset() {
        chain.clear(); soloChain.clear(); dynBand.clear(); dynEnv.clear(); dynDetect.clear(); monitorCut.clear()
    }

    private fun isGainType(t: FilterType) =
        t == FilterType.BELL || t == FilterType.LOW_SHELF || t == FilterType.HIGH_SHELF || t == FilterType.TILT

    private fun clampedGain(b: EqBand): Float {
        return b.gainDb.coerceIn(-EqEngine.GAIN_LIMIT_DB, EqEngine.GAIN_LIMIT_DB)
    }

    fun prepare(channels: Int, sampleRate: Int) {
        require(channels > 0 && sampleRate > 0) { "Invalid equalizer audio configuration" }
        if (channels != configuredChannels || sampleRate != configuredRate) {
            reset(); configuredChannels = channels; configuredRate = sampleRate
        }
        val raw = engine.bands.map { it.copy() }
        // The band's gain never leaves the range the band is set to work in.
        val bands = raw.map { b -> if (b.gainDb == clampedGain(b)) b else b.copy().also { it.gainDb = clampedGain(b) } }
        require(renderedRegionMask || engine.bypass || bands.all { it.regionAudible }) { "Persistent region mute needs rendered WAV preview/export. Realtime EQ cannot ignore it; unmute regions or bypass EQ." }
        val ids = bands.map { it.id }.toSet()
        chain.keys.retainAll(ids); soloChain.keys.retainAll(ids)
        dynBand.keys.retainAll(ids); dynEnv.keys.retainAll(ids); dynDetect.keys.retainAll(ids); monitorCut.keys.retainAll(ids)
        solos = bands.filter { it.solo }
        // Precedence per band: solo, monitor, mute, on or off, dynamic, shape.
        val shaped = bands.filter { !it.solo && !it.monitor && it.regionAudible && it.enabled && !it.dynamic }
        active = shaped.filter { !(isGainType(it.type) && abs(it.gainDb) < 0.05f) || it.type == FilterType.TILT }
        monitors = if (solos.isEmpty()) bands.filter { it.monitor && it.regionAudible } else emptyList()
        // Dynamic scales the band's gain, so a shape with no gain is never treated as dynamic.
        dynamics = if (solos.isEmpty()) bands.filter { it.dynamic && it.regionAudible && !it.monitor && isGainType(it.type) } else emptyList()
        outGain = 10f.pow(engine.outputGainDb / 20f)
        for (b in active) {
            chain.getOrPut(b.id) { Array(channels) { BandFilter() } }.forEach { it.configure(b, sampleRate) }
        }
        for (b in solos) {
            soloChain.getOrPut(b.id) { Array(channels) { BiquadFilter() } }
                .forEach { it.configureBandpass(b.freqHz, b.q, sampleRate) }
        }
        for (b in dynamics) {
            dynBand.getOrPut(b.id) { Array(channels) { BiquadFilter() } }
                .forEach { it.configureBandpass(b.freqHz, b.q, sampleRate) }
            dynEnv.getOrPut(b.id) { DoubleArray(channels) }
            dynDetect.getOrPut(b.id) { DoubleArray(channels) }
            // The level detector holds the peak for 40 milliseconds so a low band is not read as silent twice a cycle.
            dynDecay[b.id] = exp(-1.0 / (0.040 * sampleRate))
            dynAttack[b.id] = 1.0 - exp(-1.0 / (b.dynAttackMs.coerceIn(0.1f, 100f) * 0.001 * sampleRate))
            dynRelease[b.id] = 1.0 - exp(-1.0 / (b.dynReleaseMs.coerceIn(5f, 2000f) * 0.001 * sampleRate))
            dynLinear[b.id] = 10.0.pow(clampedGain(b) / 20.0)
            dynThreshold[b.id] = b.dynThresholdDb.coerceIn(-60f, 0f).toDouble()
            dynRatio[b.id] = b.dynRatio.coerceIn(1f, 20f).toDouble()
        }
        for (b in monitors) {
            // Two notches at the band's own frequency and width: the mix with this band taken out.
            monitorCut.getOrPut(b.id) {
                Array(channels) { Array(2) { BiquadFilter().also { f -> f.configure(b.copy(type = FilterType.NOTCH), sampleRate) } } }
            }
        }
    }

    fun process(x: Float, channel: Int): Float {
        if (engine.bypass || (honorListenOnly && engine.listenOnly)) return x
        var y = x
        if (solos.isNotEmpty()) {
            y = 0f
            for (b in solos) y += soloChain[b.id]!![channel].process(x)
        } else {
            for (b in active) y = chain[b.id]!![channel].process(y)
            for (b in dynamics) {
                val bp = dynBand[b.id]!![channel].process(x)
                val state = dynEnv[b.id]!!
                val det = dynDetect[b.id]!!
                det[channel] = maxOf(abs(bp.toDouble()), det[channel] * dynDecay[b.id]!!)
                val level = 20.0 * log10(det[channel].coerceAtLeast(1e-9))
                val over = level - dynThreshold[b.id]!!
                val ratio = dynRatio[b.id]!!
                val target = if (over <= 0.0) 0.0 else 1.0 - 1.0 / ratio
                val coeff = if (target > state[channel]) dynAttack[b.id]!! else dynRelease[b.id]!!
                state[channel] += coeff * (target - state[channel])
                y += (state[channel] * (dynLinear[b.id]!! - 1.0) * bp).toFloat()
            }
            for (b in monitors) for (f in monitorCut[b.id]!![channel]) y = f.process(y)
        }
        return y * outGain
    }

    fun processPcm16(buf: ByteArray, len: Int, channels: Int) {
        require(channels > 0 && len in 0..buf.size && len % (channels * 2) == 0) { "Invalid PCM16 audio block" }
        if (engine.bypass || (honorListenOnly && engine.listenOnly)) return
        if (solos.isEmpty() && active.isEmpty() && dynamics.isEmpty() && monitors.isEmpty() && outGain == 1f) return
        var i = 0
        var c = 0
        while (i + 1 < len) {
            val v = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
            val y = (process(v / 32768f, c) * 32768f).roundToInt().coerceIn(-32768, 32767)
            buf[i] = (y and 0xff).toByte()
            buf[i + 1] = ((y shr 8) and 0xff).toByte()
            i += 2
            c = (c + 1) % channels
        }
    }
}
