package com.fathi.voicerecorder
import java.io.File

/** Cuts one file to the kept range of a [TrimPlan] and writes a new copy. The original is never changed. */
object FileTrim {
    const val LOOP_SECONDS = TrimPlan.LOOP_MS / 1000
    val DELETED_PREVIEW_SECONDS:Int get() = AppLimits.get(AppLimits.Key.DELETED_PREVIEW)

    fun suffix(plan: TrimPlan) = "_trim_" + plan.cutStartMs + "ms_" + plan.cutEndMs + "ms"

    fun outputFile(source: File, dir: File, plan: TrimPlan, extension: String): File {
        val base = source.nameWithoutExtension + suffix(plan)
        var f = File(dir, "$base.$extension"); var n = 2
        while (f.exists()) { f = File(dir, "${base}_$n.$extension"); n++ }
        return f
    }

    /** Frames [from, until) of a 16-bit WAV as playable audio, clipped to the file. At most [maxFrames] frames. */
    fun readRange(wav: File, range: LongRange, maxFrames: Long = Int.MAX_VALUE.toLong() / 4): TempoPitchJob.Pcm = TempoPitchWavReader(wav).use { r ->
        val from = range.first.coerceIn(0, r.frames); val until = (range.last + 1).coerceIn(from, r.frames)
        val count = minOf(until - from, maxFrames)
        TempoPitchJob.Pcm(r.sampleRate, r.channels, if (count <= 0) ShortArray(0) else r.readFrames(from, count.toInt()))
    }

    fun planFor(wav: File): TrimPlan = TempoPitchWavReader(wav).use { r -> require(r.frames > 0) { "No audio data in this file" }; TrimPlan(r.frames, r.sampleRate) }

    /** Streams the kept range into a new file of [format]. Null if cancelled (no partial file). */
    fun run(
        source: File, outDir: File, plan: TrimPlan, onProgress: (Float) -> Unit = {}, isCancelled: () -> Boolean = { false },
        decodedInput: File = source, format: TempoPitchFormat = TempoPitchFormat.WAV, encoder: TempoPitchEncoder = AppTempoPitchEncoder
    ): File? {
        require(!plan.isUntouched) { "Nothing is cut, nothing to change" }
        val dest = outputFile(source, outDir, plan, format.extension)
        val work = File(outDir, dest.name + ".part.wav")
        try {
            TempoPitchWavReader(decodedInput).use { r ->
                require(r.frames == plan.totalFrames && r.sampleRate == plan.rate) { "The file changed since the trim window opened" }
                TempoPitchJob.WavSink(work, r.sampleRate, r.channels).use { sink ->
                    var pos = plan.startFrame
                    while (pos < plan.endFrame) {
                        if (isCancelled()) return null
                        val chunk = r.readFrames(pos, minOf(8192L, plan.endFrame - pos).toInt())
                        if (chunk.isEmpty()) break
                        sink.write(chunk, chunk.size)
                        pos += chunk.size / r.channels; onProgress((pos - plan.startFrame).toFloat() / plan.keptFrames)
                    }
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
