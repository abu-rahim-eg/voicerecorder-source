package com.fathi.voicerecorder

/** Validated tempo/pitch request. tempo 0.5..2.0 (1 = unchanged), pitchSemitones -12..12. */
data class TempoPitchParams(val tempo: Float, val pitchSemitones: Float, val keepPitch: Boolean = true) {
    val pitchRatio: Float get() = Math.pow(2.0, pitchSemitones / 12.0).toFloat()
    /** With keepPitch false (tape style) the speed change also moves the voice height and pitchSemitones is ignored. */
    val isIdentity: Boolean get() = tempo == 1f && (!keepPitch || pitchSemitones == 0f)

    companion object {
        const val TEMPO_MIN = 0.5f
        const val TEMPO_MAX = 2.0f
        const val PITCH_MIN = -12f
        const val PITCH_MAX = 12f
        fun clamped(tempo: Float, pitchSemitones: Float, keepPitch: Boolean = true) = TempoPitchParams(
            tempo.coerceIn(TEMPO_MIN, TEMPO_MAX), if (keepPitch) pitchSemitones.coerceIn(PITCH_MIN, PITCH_MAX) else 0f, keepPitch
        )
    }

    /** File-name suffix, e.g. "_t125_p+3". */
    fun fileSuffix(): String {
        val t = Math.round(tempo * 100)
        if (!keepPitch) return "_t$t" + "_tape"
        return "_t$t" + "_p" + PitchSteps.suffix(pitchSemitones)
    }
}

/** One processing session. Chunks go in with write, processed chunks come out with read. Not thread safe. */
interface TempoPitchStream : AutoCloseable {
    /** [frames] frames of interleaved samples from the start of [samples]. */
    fun write(samples: ShortArray, frames: Int)
    /** Fills [out] with interleaved samples and returns the FRAME count read (0 when nothing is ready). */
    fun read(out: ShortArray): Int
    /** No more input: lets the last audio come out. */
    fun flush()
}

/** Library-agnostic engine. The only implementations are Sonic (Java port, default) and Sonic through JNI (optional). */
interface TempoPitchEngine {
    val engineName: String
    fun openStream(sampleRate: Int, channels: Int, params: TempoPitchParams): TempoPitchStream =
        throw UnsupportedOperationException("$engineName has no streaming support")

    /** Whole-array convenience over the stream. Null if cancelled. Used for short previews. */
    fun process(
        input: ShortArray, sampleRate: Int, channels: Int, params: TempoPitchParams,
        onProgress: (Float) -> Unit = {}, isCancelled: () -> Boolean = { false }
    ): ShortArray? {
        val parts = ArrayList<ShortArray>(); var total = 0
        openStream(sampleRate, channels, params).use { s ->
            val buf = ShortArray(8192 * channels * 4)
            fun drain() { while (true) { val n = s.read(buf); if (n <= 0) break; parts.add(buf.copyOf(n * channels)); total += n * channels } }
            val frames = input.size / channels; var pos = 0
            while (pos < frames) {
                if (isCancelled()) return null
                val n = minOf(8192, frames - pos)
                s.write(input.copyOfRange(pos * channels, (pos + n) * channels), n)
                drain(); pos += n; onProgress(pos.toFloat() / frames)
            }
            s.flush(); drain()
        }
        val result = ShortArray(total); var o = 0
        for (c in parts) { c.copyInto(result, o); o += c.size }
        return result
    }
}

/** Sonic via the official pure-Java port (sonic.Sonic, Apache-2.0). No native build needed. */
class SonicEngine : TempoPitchEngine {
    override val engineName = "Sonic (Apache-2.0, Java port)"
    override fun openStream(sampleRate: Int, channels: Int, params: TempoPitchParams): TempoPitchStream {
        val s = sonic.Sonic(sampleRate, channels)
        if (params.keepPitch) { s.speed = params.tempo; s.pitch = params.pitchRatio } else { s.setRate(params.tempo) }
        s.quality = 1
        return object : TempoPitchStream {
            override fun write(samples: ShortArray, frames: Int) = s.writeShortToStream(samples, frames)
            override fun read(out: ShortArray) = s.readShortFromStream(out, out.size / channels)
            override fun flush() = s.flushStream()
            override fun close() {}
        }
    }
}

/** Optional: Sonic through the C library and JNI (libvrsonic). Not built by default (unverified native build). */
class SonicNativeEngine : TempoPitchEngine {
    override val engineName = "Sonic (Apache-2.0, native)"
    override fun openStream(sampleRate: Int, channels: Int, params: TempoPitchParams): TempoPitchStream {
        check(params.keepPitch) { "Tape style uses the Java Sonic engine" }
        val h = SonicNative.create(sampleRate, channels, params.tempo, params.pitchRatio)
        check(h != 0L) { "Native Sonic could not start" }
        return object : TempoPitchStream {
            override fun write(samples: ShortArray, frames: Int) { SonicNative.write(h, samples, frames) }
            override fun read(out: ShortArray) = SonicNative.read(h, out, out.size / channels)
            override fun flush() { SonicNative.flush(h) }
            override fun close() = SonicNative.destroy(h)
        }
    }
}

/** Chooses an engine. Java Sonic is the default; native Sonic only when asked for. */
object TempoPitchEngineFactory {
    fun create(preferNative: Boolean = false): TempoPitchEngine {
        if (preferNative) { try { Class.forName("com.fathi.voicerecorder.SonicNative"); return SonicNativeEngine() } catch (e: Throwable) { AppLog.error("Native Sonic engine unavailable, using fallback",e) } }
        return SonicEngine()
    }
}

/** Pitch is chosen in quarter-semitone steps (0.25). Quarters are whole numbers, so there is no float drift. */
object PitchSteps {
    const val MIN = -48
    const val MAX = 48
    fun semitones(quarters: Int): Float = quarters / 4f
    fun clamp(quarters: Int) = quarters.coerceIn(MIN, MAX)
    private fun number(q: Int): String {
        val a = Math.abs(q); val whole = a / 4
        return when (a % 4) { 0 -> "$whole"; 1 -> "$whole.25"; 2 -> "$whole.5"; else -> "$whole.75" }
    }
    /** Signed plain number, e.g. 1.25 or -0.5. */
    fun plain(q: Int): String = (if (q < 0) "-" else "") + number(q)
    /** Spoken or written, e.g. "plus 1.25 semitones", "minus 0.5 semitones", "0 semitones". */
    fun spoken(q: Int): String {
        if (q == 0) return "0 semitones"
        return (if (q > 0) "plus " else "minus ") + number(q) + (if (Math.abs(q) == 4) " semitone" else " semitones")
    }
    /** File-name part: +3, -0.5, +1.25. */
    fun suffix(semitones: Float): String {
        val q = Math.round(semitones * 4f)
        return (if (q >= 0) "+" else "-") + number(q)
    }
    /** Typed value like "1.25", "+1.25", "-0.5", "1,25". Null unless a multiple of 0.25 inside the range. */
    fun parse(text: String): Int? {
        val d = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (!d.isFinite()) return null
        val q = d * 4.0
        if (Math.abs(q - Math.rint(q)) > 1e-9) return null
        val r = Math.rint(q).toInt()
        return if (r in MIN..MAX) r else null
    }
}
