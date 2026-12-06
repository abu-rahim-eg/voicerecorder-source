package com.fathi.voicerecorder
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Crossfade at one point of one file. The last [lengthFrames] before the point fade out while the first [lengthFrames] after
 * the point fade in, overlapped. The file gets shorter by [lengthFrames]. Needs at least that much audio on both sides. */
data class CrossfadePlan(val totalFrames: Long, val rate: Int, val pointFrame: Long, val lengthFrames: Long, val curve: Curve = Curve.EQUAL_POWER) {
    enum class Curve(val label: String) { EQUAL_POWER("Equal power"), LINEAR("Linear") }
    init {
        require(rate in 8000..192000 && totalFrames > 0)
        require(lengthFrames >= 1) { "Crossfade length must be at least one sample" }
        require(lengthFrames <= pointFrame && pointFrame + lengthFrames <= totalFrames) { "Not enough audio on both sides of the point for this length" }
    }
    val outputFrames get() = totalFrames - lengthFrames
    val lengthMs get() = (lengthFrames * 1000 + rate / 2) / rate
    /** Where the crossfade sits in the output file. */
    val joinInOutput get() = (pointFrame - lengthFrames) until pointFrame
    fun gains(i: Long): Pair<Float, Float> {
        val t = (i + 1.0) / (lengthFrames + 1.0)
        return if (curve == Curve.EQUAL_POWER) cos(t * PI / 2).toFloat() to sin(t * PI / 2).toFloat() else (1 - t).toFloat() to t.toFloat()
    }
    /** The crossfaded block from the [before] and [after] pieces (each [lengthFrames] frames, interleaved 16-bit). */
    fun mix(before: ShortArray, after: ShortArray, channels: Int): ShortArray {
        require(before.size == after.size && before.size == (lengthFrames * channels).toInt())
        val out = ShortArray(before.size)
        for (f in 0 until lengthFrames.toInt()) { val (go, gi) = gains(f.toLong())
            for (c in 0 until channels) { val k = f * channels + c
                out[k] = Math.round(before[k] * go + after[k] * gi).coerceIn(-32768, 32767).toShort() } }
        return out
    }
    companion object {
        val DEFAULT_MS:Int get() = AppLimits.get(AppLimits.Key.CROSSFADE_DEFAULT_MS)
        val CHOICES_MS = listOf(20, 50, 100, 200, 500, 1000, 2000)
        const val MAX_MS = 2000
        val PREVIEW_SECONDS:Int get() = AppLimits.get(AppLimits.Key.CROSSFADE_PREVIEW)
        fun maxLengthFrames(total: Long, point: Long) = minOf(point, total - point)
        fun suffix(p: CrossfadePlan) = "_xfade_" + p.lengthMs + "ms_at_" + ((p.pointFrame * 1000 + p.rate / 2) / p.rate) + "ms"
    }
}

object FileCrossfade {
    fun outputFile(source: File, dir: File, plan: CrossfadePlan, extension: String): File {
        val base = source.nameWithoutExtension + CrossfadePlan.suffix(plan)
        var f = File(dir, "$base.$extension"); var n = 2
        while (f.exists()) { f = File(dir, "${base}_$n.$extension"); n++ }
        return f
    }

    /** About [CrossfadePlan.PREVIEW_SECONDS] seconds before the join, the join, and as much after, as heard in the result. */
    fun preview(wav: File, plan: CrossfadePlan): TempoPitchJob.Pcm = TempoPitchWavReader(wav).use { r ->
        require(r.frames == plan.totalFrames && r.sampleRate == plan.rate) { "The file changed since the window opened" }
        val ch = r.channels; val L = plan.lengthFrames.toInt(); val pre = CrossfadePlan.PREVIEW_SECONDS.toLong() * r.sampleRate
        val a = maxOf(0L, plan.pointFrame - L - pre); val head = r.readFrames(a, (plan.pointFrame - L - a).toInt())
        val mixed = plan.mix(r.readFrames(plan.pointFrame - L, L), r.readFrames(plan.pointFrame, L), ch)
        val tailCount = minOf(pre, plan.totalFrames - (plan.pointFrame + L)).toInt(); val tail = r.readFrames(plan.pointFrame + L, tailCount)
        TempoPitchJob.Pcm(r.sampleRate, ch, head + mixed + tail)
    }

    fun run(
        source: File, outDir: File, plan: CrossfadePlan, onProgress: (Float) -> Unit = {}, isCancelled: () -> Boolean = { false },
        decodedInput: File = source, format: TempoPitchFormat = TempoPitchFormat.WAV, encoder: TempoPitchEncoder = AppTempoPitchEncoder
    ): File? {
        val dest = outputFile(source, outDir, plan, format.extension)
        val work = File(outDir, dest.name + ".part.wav")
        try {
            TempoPitchWavReader(decodedInput).use { r ->
                require(r.frames == plan.totalFrames && r.sampleRate == plan.rate) { "The file changed since the window opened" }
                val L = plan.lengthFrames; val ch = r.channels
                TempoPitchJob.WavSink(work, r.sampleRate, ch).use { sink ->
                    fun copy(from: Long, until: Long): Boolean { var pos = from
                        while (pos < until) { if (isCancelled()) return false
                            val chunk = r.readFrames(pos, minOf(8192L, until - pos).toInt()); if (chunk.isEmpty()) break
                            sink.write(chunk, chunk.size); pos += chunk.size / ch; onProgress(pos.toFloat() / r.frames) }
                        return true }
                    if (!copy(0, plan.pointFrame - L)) return null
                    val mixed = plan.mix(r.readFrames(plan.pointFrame - L, L.toInt()), r.readFrames(plan.pointFrame, L.toInt()), ch)
                    sink.write(mixed, mixed.size)
                    if (!copy(plan.pointFrame + L, plan.totalFrames)) return null
                }
            }
            if (isCancelled()) return null
            encoder.encode(work, dest, format, isCancelled)
            if (isCancelled()) { dest.delete(); return null }
            return dest
        } catch (e: Throwable) { if (dest.exists() && format != TempoPitchFormat.WAV) dest.delete(); throw e }
        finally { work.delete() }
    }
}
