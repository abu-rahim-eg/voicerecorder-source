package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * Fade in and fade out on a single audio file (outside a multitrack project). Milliseconds, 20 ms by default.
 * Same curve maths as multitrack clip fades. Writes a new numbered copy, the original is never changed.
 */
object FileFade {
    val DEFAULT_MS:Int get() = AppLimits.get(AppLimits.Key.FADE_DEFAULT_MS)
    val CHOICES = listOf(5, 10, 15, 20, 30, 40, 50, 60)
    /** The choices that can be said in the hundredths place: ten milliseconds a step, and nothing under one hundredth.
     * Five and fifteen milliseconds are not here because the place has no room for them. */
    val CHOICES_HUNDREDTHS: List<Int> get() = CHOICES.filter { it % 10 == 0 }
    const val MAX_MS = 10000
    val PREVIEW_SECONDS:Int get() = AppLimits.get(AppLimits.Key.FADE_PREVIEW)
    enum class Curve(val label: String) { LINEAR("Linear"), EQUAL_POWER("Equal power") }

    data class Params(val inMs: Int = DEFAULT_MS, val outMs: Int = DEFAULT_MS, val curve: Curve = Curve.LINEAR) {
        val isIdentity: Boolean get() = inMs == 0 && outMs == 0
        fun suffix() = "_fade_in" + inMs + "_out" + outMs + (if (curve == Curve.EQUAL_POWER) "_eq" else "")
    }

    fun frames(ms: Int, rate: Int): Long = ms.toLong() * rate / 1000

    /** Refuses values out of range, or fades that together are longer than the file. */
    fun validate(p: Params, rate: Int, totalFrames: Long) {
        require(p.inMs in 0..MAX_MS && p.outMs in 0..MAX_MS) { "A fade runs from off to " + SpokenTime.length(MAX_MS.toLong()) + "." }
        require(frames(p.inMs, rate) + frames(p.outMs, rate) <= totalFrames) { "The two fades together are longer than the file. Use shorter fades." }
    }

    /** Gain at global frame [i] of [total]. One-frame fades start silent, like multitrack fades. */
    fun gain(i: Long, total: Long, fi: Long, fo: Long, curve: Curve): Double {
        fun rise(v: Double) = if (curve == Curve.LINEAR) v else sin(v * PI / 2)
        var g = 1.0
        if (fi > 0 && i < fi) g *= rise(if (fi == 1L) 0.0 else i.toDouble() / (fi - 1))
        if (fo > 0 && i >= total - fo) g *= rise(if (fo == 1L) 0.0 else (total - 1 - i).toDouble() / (fo - 1))
        return g
    }

    /** Applies the fades in place to interleaved [samples] that start at global frame [startFrame]. */
    fun apply(samples: ShortArray, channels: Int, startFrame: Long, totalFrames: Long, fi: Long, fo: Long, curve: Curve) {
        val n = samples.size / channels
        for (f in 0 until n) {
            val g = gain(startFrame + f, totalFrames, fi, fo, curve)
            if (g == 1.0) continue
            for (c in 0 until channels) samples[f * channels + c] = Math.round(samples[f * channels + c] * g).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    class Part(val pcm: TempoPitchJob.Pcm, val startFrame: Long, val totalFrames: Long)

    /** First or last [PREVIEW_SECONDS] of a 16-bit WAV, read without loading the whole file. */
    fun readPart(wav: File, fromEnd: Boolean): Part = TempoPitchWavReader(wav).use { r ->
        val count = minOf(r.frames, PREVIEW_SECONDS.toLong() * r.sampleRate)
        val start = if (fromEnd) r.frames - count else 0L
        Part(TempoPitchJob.Pcm(r.sampleRate, r.channels, r.readFrames(start, count.toInt())), start, r.frames)
    }

    /** The part as heard with the fades (copy), or untouched when [edited] is false. */
    fun render(part: Part, p: Params, edited: Boolean): TempoPitchJob.Pcm {
        require(part.pcm.samples.isNotEmpty()) { "No audio data in this file" }
        if (!edited) return part.pcm
        validate(p, part.pcm.sampleRate, part.totalFrames)
        val out = part.pcm.samples.copyOf()
        apply(out, part.pcm.channels, part.startFrame, part.totalFrames, frames(p.inMs, part.pcm.sampleRate), frames(p.outMs, part.pcm.sampleRate), p.curve)
        return TempoPitchJob.Pcm(part.pcm.sampleRate, part.pcm.channels, out)
    }

    fun outputFile(source: File, dir: File, p: Params, extension: String): File {
        val base = source.nameWithoutExtension + p.suffix()
        var f = File(dir, "$base.$extension"); var n = 2
        while (f.exists()) { f = File(dir, "${base}_$n.$extension"); n++ }
        return f
    }

    /** Streams the file through the fades into a new file of [format]. Null if cancelled (no partial file). */
    fun run(
        source: File, outDir: File, p: Params, onProgress: (Float) -> Unit = {}, isCancelled: () -> Boolean = { false },
        decodedInput: File = source, format: TempoPitchFormat = TempoPitchFormat.WAV, encoder: TempoPitchEncoder = AppTempoPitchEncoder
    ): File? {
        require(!p.isIdentity) { "Both fades are off, nothing to change" }
        val dest = outputFile(source, outDir, p, format.extension)
        val work = File(outDir, dest.name + ".part.wav")
        try {
            TempoPitchWavReader(decodedInput).use { r ->
                require(r.frames > 0) { "No audio data in WAV" }
                validate(p, r.sampleRate, r.frames)
                val fi = frames(p.inMs, r.sampleRate); val fo = frames(p.outMs, r.sampleRate)
                TempoPitchJob.WavSink(work, r.sampleRate, r.channels).use { sink ->
                    var pos = 0L
                    while (pos < r.frames) {
                        if (isCancelled()) return null
                        val chunk = r.readFrames(pos, 8192)
                        if (chunk.isEmpty()) break
                        apply(chunk, r.channels, pos, r.frames, fi, fo, p.curve)
                        sink.write(chunk, chunk.size)
                        pos += chunk.size / r.channels; onProgress(pos.toFloat() / r.frames)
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

/** Last used fade window values. Global, not per file. Plain numbers and switches only. */
object FileFadeSettings {
    data class Values(
        val inMs: Int = FileFade.DEFAULT_MS, val outMs: Int = FileFade.DEFAULT_MS, val curve: FileFade.Curve = FileFade.Curve.LINEAR,
        val previewEdited: Boolean = true, val format: TempoPitchFormat? = null
    ) {
        fun sanitized() = copy(inMs = inMs.coerceIn(0, FileFade.MAX_MS), outMs = outMs.coerceIn(0, FileFade.MAX_MS))
        fun params() = FileFade.Params(inMs, outMs, curve)
    }
    interface Store {
        fun getInt(key: String, default: Int): Int
        fun getString(key: String): String?
        fun put(ints: Map<String, Int>, strings: Map<String, String?>)
        fun clear()
    }
    fun load(s: Store) = Values(
        s.getInt("in_ms", FileFade.DEFAULT_MS), s.getInt("out_ms", FileFade.DEFAULT_MS),
        runCatching { FileFade.Curve.valueOf(s.getString("curve") ?: "") }.getOrDefault(FileFade.Curve.LINEAR),
        s.getInt("preview_edited", 1) != 0, runCatching { TempoPitchFormat.valueOf(s.getString("format") ?: "") }.getOrNull()
    ).sanitized()
    fun save(s: Store, v: Values) {
        val x = v.sanitized()
        s.put(mapOf("in_ms" to x.inMs, "out_ms" to x.outMs, "preview_edited" to if (x.previewEdited) 1 else 0), mapOf("curve" to x.curve.name, "format" to x.format?.name))
    }
    fun forget(s: Store) = s.clear()
    fun androidStore(context: Context): Store = object : Store {
        private val p = context.applicationContext.getSharedPreferences("file_fade", Context.MODE_PRIVATE)
        override fun getInt(key: String, default: Int) = runCatching { p.getInt(key, default) }.getOrDefault(default)
        override fun getString(key: String) = runCatching { p.getString(key, null) }.getOrNull()
        override fun put(ints: Map<String, Int>, strings: Map<String, String?>) {
            val e = p.edit(); ints.forEach { (k, v) -> e.putInt(k, v) }
            strings.forEach { (k, v) -> if (v == null) e.remove(k) else e.putString(k, v) }; e.apply()
        }
        override fun clear() { p.edit().clear().apply() }
    }
}

/** Fade in and fade out of a 32-bit float WAV stage of the filter list. Keeps every frame and channel, no 16-bit step. */
internal object FadeAudio {
    fun render(input: File, output: File, p: FileFade.Params, cancelled: () -> Boolean = { false }) {
        require(!output.exists() && !java.nio.file.Files.isSymbolicLink(output.toPath()) && input.canonicalFile != output.canonicalFile)
        val snapshot = VerifiedWavSource.capture(input, cancelled); val info = snapshot.info
        require(info.bits == 32 && info.encoding == 3 && info.dataSize > 0)
        val total = info.dataSize / info.frameSize
        FileFade.validate(p, info.sampleRate, total)
        val fi = FileFade.frames(p.inMs, info.sampleRate); val fo = FileFade.frames(p.outMs, info.sampleRate)
        val temp = File.createTempFile(".fade_", ".part", output.absoluteFile.parentFile)
        try {
            java.io.RandomAccessFile(input, "r").use { source -> java.io.RandomAccessFile(temp, "rw").use { target ->
                source.seek(info.dataOffset); target.write(ByteArray(44))
                val bytes = ByteArray(4096 * info.frameSize); val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                var left = info.dataSize; var frame = 0L
                while (left > 0) {
                    if (cancelled()) throw java.util.concurrent.CancellationException("Fade cancelled")
                    val n = minOf(left, bytes.size.toLong()).toInt(); source.readFully(bytes, 0, n)
                    for (at in 0 until n step info.frameSize) {
                        val g = FileFade.gain(frame, total, fi, fo, p.curve).toFloat()
                        if (g != 1f) for (ch in 0 until info.channels) buffer.putFloat(at + ch * 4, buffer.getFloat(at + ch * 4) * g)
                        frame++
                    }
                    target.write(bytes, 0, n); left -= n
                }
                WavIO.header(target, info.dataSize, info.sampleRate, info.channels, 32); target.fd.sync()
            } }
            check(DraftJournal.identity(input, cancelled) == snapshot.identity) { "Fade input changed" }
            if (cancelled()) throw java.util.concurrent.CancellationException("Fade cancelled")
            java.nio.file.Files.move(temp.toPath(), output.toPath())
        } finally { temp.delete() }
    }
}
