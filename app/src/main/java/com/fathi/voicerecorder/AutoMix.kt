package com.fathi.voicerecorder

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Levels the microphone and the system audio before they are added together.
 *
 * Two sources summed at full scale clip: this keeps each one near a target peak, brings a quiet one up, and
 * holds the sum under a ceiling, so a loud recording with both sources no longer distorts. A level set by hand
 * for a source replaces the automatic level for that source only, and the other source keeps being levelled.
 * Nothing here changes the sound without a word: [notice] is the sentence that says what it settled on. */
class AutoMix(
    private val sampleRate: Int,
    private val settings: Settings = Settings(),
    private val targetPeakDb: Double = -12.0,
    private val ceilingDb: Double = -1.0,
    private val maxBoostDb: Double = 18.0,
    private val maxCutDb: Double = 24.0,
    private val attackMs: Double = 5.0,
    private val releaseMs: Double = 300.0,
    private val quietFloorDb: Double = -60.0
) {
    /** automatic: level both sources by itself. micDb and systemDb: a level set by hand, which wins over the
     * automatic one for that source. null means that source is levelled automatically. */
    data class Settings(val automatic: Boolean = true, val micDb: Double? = null, val systemDb: Double? = null) {
        fun validate() {
            micDb?.let { require(it.isFinite() && it in -24.0..24.0) { "A microphone level must be from minus 24 to 24 decibels." } }
            systemDb?.let { require(it.isFinite() && it in -24.0..24.0) { "A system audio level must be from minus 24 to 24 decibels." } }
        }
        val micByHand: Boolean get() = micDb != null
        val systemByHand: Boolean get() = systemDb != null
        /** True when at least one source is still being levelled by the app. */
        val levelsSomething: Boolean get() = automatic && (!micByHand || !systemByHand)
    }

    /** The level applied to the microphone in the last block, in decibels. */
    var micGainDb = 0.0
        private set
    /** The level applied to the system audio in the last block, in decibels. */
    var systemGainDb = 0.0
        private set
    /** How much the sum was lowered in the last block to stay under the ceiling. Zero when it did not need it. */
    var sumTrimDb = 0.0
        private set
    /** True once the sum has ever had to be lowered, so the notice can say so. */
    var everTrimmed = false
        private set

    private var sumScratch = DoubleArray(0)
    private var micScratch = ShortArray(0)
    private var systemScratch = ShortArray(0)
    private var outScratch = ShortArray(0)

    fun reset() {
        micGainDb = 0.0
        systemGainDb = 0.0
        sumTrimDb = 0.0
        everTrimmed = false
    }

    /** Mixes the two sources into the microphone buffer, which becomes the mixed audio. len is a byte count and
     * must be a whole number of 16-bit frames. The system buffer is left as it was. */
    fun mixBytes(mic: ByteArray, system: ByteArray, len: Int) {
        val frames = len / 2
        require(frames > 0 && len % 2 == 0) { "A mix needs whole 16-bit frames" }
        if (micScratch.size < frames) micScratch = ShortArray(frames)
        if (systemScratch.size < frames) systemScratch = ShortArray(frames)
        if (outScratch.size < frames) outScratch = ShortArray(frames)
        for (i in 0 until frames) {
            micScratch[i] = (((mic[2 * i + 1].toInt() shl 8) or (mic[2 * i].toInt() and 0xff)).toShort())
            systemScratch[i] = (((system[2 * i + 1].toInt() shl 8) or (system[2 * i].toInt() and 0xff)).toShort())
        }
        mix(micScratch, systemScratch, frames, outScratch)
        for (i in 0 until frames) {
            val v = outScratch[i].toInt()
            mic[2 * i] = (v and 0xff).toByte()
            mic[2 * i + 1] = ((v shr 8) and 0xff).toByte()
        }
    }

    /** The same work on samples: a source may be null when only one is recorded, and the result goes to out. */
    fun mix(mic: ShortArray?, system: ShortArray?, frames: Int, out: ShortArray) {
        require(frames >= 0 && out.size >= frames) { "The mix needs room for every frame" }
        if (frames == 0) return
        if (sumScratch.size < frames) sumScratch = DoubleArray(frames)
        val blockMs = frames * 1000.0 / sampleRate
        val attack = exp(-blockMs / attackMs)
        val release = exp(-blockMs / releaseMs)
        micGainDb = nextGain(micGainDb, peakOf(mic, frames), settings.micDb, attack, release)
        systemGainDb = nextGain(systemGainDb, peakOf(system, frames), settings.systemDb, attack, release)
        val micGain = linear(micGainDb)
        val systemGain = linear(systemGainDb)
        var peak = 0.0
        for (i in 0 until frames) {
            val v = (if (mic != null) mic[i].toDouble() * micGain else 0.0) +
                (if (system != null) system[i].toDouble() * systemGain else 0.0)
            sumScratch[i] = v
            if (abs(v) > peak) peak = abs(v)
        }
        val ceilingSamples = 32767.0 * linear(ceilingDb)
        val trim = if (peak > ceilingSamples) ceilingSamples / peak else 1.0
        sumTrimDb = if (trim < 1.0) 20.0 * log10(trim) else 0.0
        if (trim < 1.0) everTrimmed = true
        for (i in 0 until frames) {
            out[i] = Math.round(sumScratch[i] * trim).coerceIn(-32768L, 32767L).toInt().toShort()
        }
    }

    private fun nextGain(current: Double, peak: Double, manual: Double?, attack: Double, release: Double): Double {
        if (manual != null) return manual
        if (!settings.automatic) return 0.0
        // Measured against full scale: a 16-bit sample is compared with 32768, not with 1.0.
        val peakDb = 20.0 * log10(max(peak, 1e-9) / 32768.0)
        // Nothing above the quiet floor to level against: hold, do not amplify the noise floor.
        if (peakDb < quietFloorDb) return current
        val wanted = (targetPeakDb - peakDb).coerceIn(-maxCutDb, maxBoostDb)
        val coefficient = if (wanted < current) attack else release
        return coefficient * current + (1.0 - coefficient) * wanted
    }

    private fun peakOf(source: ShortArray?, frames: Int): Double {
        if (source == null) return 0.0
        var peak = 0
        for (i in 0 until frames) {
            val v = abs(source[i].toInt())
            if (v > peak) peak = v
        }
        return peak.toDouble()
    }

    /** What the mix is doing, as one spoken message. Said once per recording, after it has settled. */
    fun notice(): String {
        val mic = level(micGainDb)
        val system = level(systemGainDb)
        val parts = ArrayList<String>()
        when {
            settings.micDb != null && settings.systemDb != null ->
                parts += "Both levels are set by hand: microphone $mic, system audio $system. Automatic leveling is not used."
            !settings.automatic ->
                parts += "Automatic leveling is off, so the microphone and system audio are mixed at their own levels: microphone $mic, system audio $system."
            else -> {
                parts += "Automatic leveling is on: the microphone settled at $mic and system audio at $system."
                if (settings.micDb != null) parts += "The microphone level is set by hand at $mic, so leveling does not change it."
                if (settings.systemDb != null) parts += "The system audio level is set by hand at $system, so leveling does not change it."
            }
        }
        if (everTrimmed) {
            parts += "The mix is held under the ceiling and is currently lowered by " + level(-sumTrimDb) + " so it does not clip."
        }
        return parts.joinToString(" ")
    }

    companion object {
        /** A level as a person says it: "6 decibels", "minus 3 and a half decibels", "0 decibels". Never a decimal,
         * and never a dash, because this sentence is read out once per recording. */
        fun level(db: Double): String = SpokenLevel.halfLevel(db)

        private fun linear(db: Double): Double = 10.0.pow(db / 20.0)
    }
}
