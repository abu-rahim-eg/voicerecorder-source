package com.fathi.voicerecorder
import kotlin.math.abs
import kotlin.math.pow

/** Finds quiet at the start and end of a file. A 10 ms block is loud when any sample of any channel reaches the threshold,
 * so speech is never cut: the kept part starts [marginMs] before the first loud block and ends [marginMs] after the last. */
object SilenceTrim {
    const val DEFAULT_DB = -50
    const val DEFAULT_MARGIN_MS = 50
    val CHOICES_DB = listOf(-40, -50, -60, -70)
    private const val BLOCK_MS = 10

    /** Returns start and end frame of the kept part, or null when the whole file is below the threshold. */
    fun find(totalFrames: Long, rate: Int, channels: Int, thresholdDb: Int = DEFAULT_DB, marginMs: Int = DEFAULT_MARGIN_MS, read: (Long, Int) -> ShortArray): Pair<Long, Long>? {
        require(thresholdDb in -120..0) { "The silence threshold runs from minus 120 to 0 decibels" }
        require(marginMs in 0..5000) { "The kept margin runs from off to " + SpokenTime.length(5000) + "." }
        val limit = 32768.0 * 10.0.pow(thresholdDb / 20.0)
        val block = maxOf(1L, TrimPlan.msToFrames(BLOCK_MS.toLong(), rate))
        val blocks = (totalFrames + block - 1) / block
        fun loud(b: Long): Boolean {
            val from = b * block; val n = minOf(block, totalFrames - from).toInt()
            val s = read(from, n); var i = 0
            while (i < s.size) { if (abs(s[i].toInt()) >= limit) return true; i++ }
            return false
        }
        var first = 0L
        while (first < blocks && !loud(first)) first++
        if (first >= blocks) return null
        var last = blocks - 1
        while (last > first && !loud(last)) last--
        val margin = TrimPlan.msToFrames(marginMs.toLong(), rate)
        return maxOf(0L, first * block - margin) to minOf(totalFrames, (last + 1) * block + margin)
    }

    fun find(wav: java.io.File, thresholdDb: Int = DEFAULT_DB, marginMs: Int = DEFAULT_MARGIN_MS): Pair<Long, Long>? =
        TempoPitchWavReader(wav).use { r -> find(r.frames, r.sampleRate, r.channels, thresholdDb, marginMs) { s, n -> r.readFrames(s, n) } }
}
