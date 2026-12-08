package com.fathi.voicerecorder

import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** The eight shapes the equalizer offers. Notch and all pass take no gain; tilt takes one. */
enum class FilterType(val label: String) {
    BELL("Bell"), LOW_SHELF("Low shelf"), HIGH_SHELF("High shelf"),
    LOW_PASS("Low pass"), HIGH_PASS("High pass"), NOTCH("Notch"),
    ALL_PASS("All pass"), TILT("Tilt")
}

/** One band. Every setting is per band and saved with the project. */
data class EqBand(
    val id: Int,
    @Volatile var freqHz: Float = 1000f,
    @Volatile var gainDb: Float = 0f,
    @Volatile var q: Float = EqEngine.ISO_Q,
    @Volatile var type: FilterType = FilterType.BELL,
    @Volatile var enabled: Boolean = true,
    @Volatile var solo: Boolean = false,
    @Volatile var slopeDb: Int = 12,
    @Volatile var regionAudible: Boolean = true,
    /** Monitor plays the mix without this band. The opposite of solo. */
    @Volatile var monitor: Boolean = false,
    /** Dynamic: below the threshold the band does nothing, above it applies its gain scaled by the ratio. */
    @Volatile var dynamic: Boolean = false,
    @Volatile var dynThresholdDb: Float = -30f,
    @Volatile var dynRatio: Float = 4f,
    @Volatile var dynAttackMs: Float = 5f,
    @Volatile var dynReleaseMs: Float = 120f,
    /** Notch cut depth. 60 is a full kill. */
    @Volatile var notchDepthDb: Float = 60f,
    /** Shelf slope: 0 gentle, 1 medium, 2 steep. */
    @Volatile var shelfSlope: Int = 1
)

class EqEngine {
    @Volatile var bands = CopyOnWriteArrayList<EqBand>(); private set

    /** Publish a fully validated layout in one reference swap, never clear then refill. */
    fun replaceLayout(next: List<EqBand>) {
        EqSnapshot(outputGainDb, bypass, next).encode()
        bands = CopyOnWriteArrayList(next.map { it.copy() })
    }

    @Volatile var outputGainDb = 0f
    @Volatile var bypass = false

    /** Listen only: he hears the original while every filter stays on the file. Never affects render or export. */
    @Volatile var listenOnly = false

    init { redistribute(DEFAULT_BANDS) }

    companion object {
        /** Thirty bands on the ISO one third octave grid, which is now the default. */
        const val DEFAULT_BANDS = 30
        /** Kept for older callers. Advanced mode is no longer the door to thirty bands. */
        const val ADVANCED_BANDS = 30
        const val MAX_BANDS = 36
        /** Every band on every shape works from minus 30 to plus 30 decibels. One range, nothing per shape. */
        const val GAIN_LIMIT_DB = 30f
        const val ISO_Q = 4.32f
        val ISO_FREQUENCIES = floatArrayOf(
            25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f,
            250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f, 2000f,
            2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
        )
        /** The region a band covers at its own width, clamped to what the app can set. */
        fun regionOf(freqHz: Float, q: Float): Pair<Float, Float> {
            val width = freqHz / q.coerceAtLeast(0.05f)
            val low = (freqHz - width / 2f).coerceAtLeast(20f)
            val high = (freqHz + width / 2f).coerceAtMost(20000f)
            return low to high
        }
    }

    val canAddBand: Boolean get() = bands.size < MAX_BANDS

    /** Thirty bands take the ISO grid; any other count spreads evenly from 20 to 20000 hertz. */
    fun redistribute(count: Int = DEFAULT_BANDS) {
        val n = count.coerceIn(1, MAX_BANDS)
        val list = ArrayList<EqBand>()
        if (n == ISO_FREQUENCIES.size) {
            ISO_FREQUENCIES.forEachIndexed { i, hz -> list.add(EqBand(id = i + 1, freqHz = hz, q = ISO_Q)) }
        } else {
            val minF = ln(20.0); val maxF = ln(20000.0)
            for (i in 0 until n) {
                val t = if (n == 1) 0.5 else i.toDouble() / (n - 1)
                list.add(EqBand(id = i + 1, freqHz = exp(minF + t * (maxF - minF)).toFloat(), q = ISO_Q))
            }
        }
        bands = CopyOnWriteArrayList(list)
    }

    /** Neutralize current bands without deleting added bands or moving frequencies. */
    fun resetNeutral() {
        bands.forEach {
            it.gainDb = 0f; it.type = FilterType.BELL; it.enabled = true; it.solo = false
            it.regionAudible = true; it.monitor = false; it.dynamic = false
            it.notchDepthDb = 60f; it.shelfSlope = 1
        }
        outputGainDb = 0f; bypass = false; listenOnly = false
    }

    /** A new band goes into the middle of the widest gap in octaves, then everything is re-sorted and renumbered. */
    fun addBand(): EqBand {
        check(canAddBand) { "The equalizer already holds the most bands it can, " + MAX_BANDS }
        val sorted = bands.sortedBy { it.freqHz }
        var bestLow = 20f; var bestHigh = 20000f; var bestSpan = -1.0
        fun consider(low: Float, high: Float) {
            if (high <= low) return
            val span = ln(high.toDouble() / low.toDouble())
            if (span > bestSpan) { bestSpan = span; bestLow = low; bestHigh = high }
        }
        if (sorted.isEmpty()) { consider(20f, 20000f) }
        else {
            consider(20f, sorted.first().freqHz)
            for (i in 0 until sorted.size - 1) consider(sorted[i].freqHz, sorted[i + 1].freqHz)
            consider(sorted.last().freqHz, 20000f)
        }
        val next = sorted.toMutableList()
        next.add(EqBand(id = 0, freqHz = sqrt(bestLow.toDouble() * bestHigh.toDouble()).toFloat(), q = ISO_Q))
        next.sortBy { it.freqHz }
        val renumbered = next.mapIndexed { i, b -> b.copy(id = i + 1) }
        bands = CopyOnWriteArrayList(renumbered)
        return bands.first { it.freqHz == sqrt(bestLow.toDouble() * bestHigh.toDouble()).toFloat() }
    }

    fun removeBand(id: Int) {
        if (bands.none { it.id == id }) return
        val renumbered = bands.filter { it.id != id }.sortedBy { it.freqHz }.mapIndexed { i, b -> b.copy(id = i + 1) }
        bands = CopyOnWriteArrayList(renumbered)
    }
}
