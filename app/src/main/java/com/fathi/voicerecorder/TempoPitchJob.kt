package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Save formats for the new copy. Encoders already in the app are reused; there is no silent conversion. */
enum class TempoPitchFormat(val extension: String, val label: String) {
    WAV("wav", "WAV 16-bit"), FLAC("flac", "FLAC"), MP3("mp3", "MP3");
    companion object {
        /** "Keep original format": the source's own kind when the app can encode it, else WAV. */
        fun forSource(file: File) = when (file.extension.lowercase()) { "flac" -> FLAC; "mp3" -> MP3; else -> WAV }
    }
}

/** Encodes a finished 16-bit WAV to its final format. The default uses the app's existing exporters. */
fun interface TempoPitchEncoder {
    fun encode(wav: File, dest: File, format: TempoPitchFormat, cancelled: () -> Boolean)
}

internal object AppTempoPitchEncoder : TempoPitchEncoder {
    override fun encode(wav: File, dest: File, format: TempoPitchFormat, cancelled: () -> Boolean) {
        when (format) {
            TempoPitchFormat.WAV -> check(wav.renameTo(dest))
            TempoPitchFormat.FLAC -> LosslessFlacExport.render(wav, dest, 5, cancelled)
            TempoPitchFormat.MP3 -> {
                val info = WavIO.read(wav)
                val rates = Mp3WavExport.bitrates(info.sampleRate)
                require(rates.isNotEmpty()) { "MP3 needs a file at 16 kilohertz, 44100 hertz or 48 kilohertz. Choose WAV or FLAC for this one." }
                val kbps = if (192 in rates) 192 else rates.first()
                LameRuntime(info.sampleRate, info.channels, kbps).use { Mp3WavExport.render(wav, dest, it, cancelled) }
            }
        }
    }
}

/** Streams a WAV in frame chunks (16/24/32-bit PCM or 32-bit float to 16-bit) so long files never sit in memory. */
class TempoPitchWavReader(private val file: File) : AutoCloseable {
    private val raf = RandomAccessFile(file, "r")
    val sampleRate: Int; val channels: Int; val frames: Long
    private val fmt: Int; private val bits: Int; private val dataOffset: Long
    init {
        val head = ByteArray(minOf(raf.length(), 65536L).toInt()); raf.readFully(head)
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        require(b.limit() >= 12 && tag(b, 0) == "RIFF" && tag(b, 8) == "WAVE") { "Not a WAV file" }
        var pos = 12; var rate = 0; var ch = 0; var bt = 0; var f = 0; var off = -1L; var size = 0L
        while (pos + 8 <= b.limit()) {
            val id = tag(b, pos); val sz = b.getInt(pos + 4).toLong() and 0xffffffffL; val body = pos + 8
            if (id == "fmt " && body + 16 <= b.limit()) { f = b.getShort(body).toInt() and 0xffff; ch = b.getShort(body + 2).toInt(); rate = b.getInt(body + 4); bt = b.getShort(body + 14).toInt() }
            if (id == "data") { off = body.toLong(); size = minOf(sz, raf.length() - body); break }
            pos = (body + sz + (sz and 1)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        require(off >= 0) { "No audio data in WAV" }
        require(ch in 1..2 && rate > 0 && ((f == 1 && bt in intArrayOf(16, 24, 32)) || (f == 3 && bt == 32))) {
            "Tempo and pitch need a WAV with 1 or 2 channels (16, 24 or 32-bit PCM, or 32-bit float)"
        }
        sampleRate = rate; channels = ch; fmt = f; bits = bt; dataOffset = off; frames = size / (bt / 8 * ch)
    }
    private fun tag(b: ByteBuffer, at: Int) = String(ByteArray(4) { b.get(at + it) }, Charsets.US_ASCII)

    fun readFrames(start: Long, count: Int): ShortArray {
        val n = minOf(count.toLong(), (frames - start).coerceAtLeast(0)).toInt()
        val bytes = bits / 8; val raw = ByteArray(n * channels * bytes)
        raf.seek(dataOffset + start * channels * bytes); raf.readFully(raw)
        val b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(n * channels) { i ->
            val o = i * bytes
            when {
                fmt == 3 -> Math.round(b.getFloat(o).coerceIn(-1f, 1f) * 32767f).toShort()
                bits == 16 -> b.getShort(o)
                bits == 24 -> (((b.get(o + 2).toInt() shl 16) or ((b.get(o + 1).toInt() and 255) shl 8) or (b.get(o).toInt() and 255)) shr 8).toShort()
                else -> (b.getInt(o) shr 16).toShort()
            }
        }
    }
    override fun close() = raf.close()
}

/** Applies a TempoPitchEngine to a WAV in chunks and writes a NEW numbered copy. Never touches the source file. */
object TempoPitchJob {
    class Pcm(val sampleRate: Int, val channels: Int, val samples: ShortArray)

    fun readWav16(file: File): Pcm = TempoPitchWavReader(file).use { r ->
        require(r.frames <= Int.MAX_VALUE / r.channels) { "File too large to read at once" }
        Pcm(r.sampleRate, r.channels, r.readFrames(0, r.frames.toInt()))
    }

    internal class WavSink(file: File, private val rate: Int, private val ch: Int) : AutoCloseable {
        private val raf = RandomAccessFile(file, "rw"); private var bytes = 0L
        init { raf.setLength(0); raf.write(ByteArray(44)) }
        fun write(s: ShortArray, count: Int) {
            val b = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) b.putShort(s[i]); raf.write(b.array()); bytes += count * 2L
        }
        override fun close() {
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt((36 + bytes).toInt()).put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(16)
            h.putShort(1).putShort(ch.toShort()).putInt(rate).putInt(rate * ch * 2).putShort((ch * 2).toShort()).putShort(16)
            h.put("data".toByteArray()).putInt(bytes.toInt())
            raf.seek(0); raf.write(h.array()); raf.close()
        }
    }

    fun writeWav16(file: File, pcm: Pcm) = WavSink(file, pcm.sampleRate, pcm.channels).use { it.write(pcm.samples, pcm.samples.size) }

    /** First free name: name_t125_p+3.ext, then name_t125_p+3_2.ext, ... */
    fun outputFile(source: File, dir: File, params: TempoPitchParams, extension: String = "wav"): File {
        val base = source.nameWithoutExtension + params.fileSuffix()
        var f = File(dir, "$base.$extension"); var n = 2
        while (f.exists()) { f = File(dir, "${base}_$n.$extension"); n++ }
        return f
    }

    /**
     * Streams decodedInput (default: source) through the engine into a new file of [format]. Returns null if cancelled;
     * no partial file is left. Identity params are refused. Input is converted to 16-bit.
     */
    fun run(
        source: File, outDir: File, engine: TempoPitchEngine, params: TempoPitchParams,
        onProgress: (Float) -> Unit = {}, isCancelled: () -> Boolean = { false },
        decodedInput: File = source, format: TempoPitchFormat = TempoPitchFormat.WAV,
        encoder: TempoPitchEncoder = AppTempoPitchEncoder
    ): File? {
        require(!params.isIdentity) { "Tempo 1.00x and pitch 0 change nothing" }
        val dest = outputFile(source, outDir, params, format.extension)
        val work = File(outDir, dest.name + ".part.wav")
        var produced = 0L
        try {
            TempoPitchWavReader(decodedInput).use { r ->
                require(r.frames > 0) { "No audio data in WAV" }
                WavSink(work, r.sampleRate, r.channels).use { sink ->
                    engine.openStream(r.sampleRate, r.channels, params).use { s ->
                        val buf = ShortArray(8192 * r.channels * 4)
                        fun drain() { while (true) { val n = s.read(buf); if (n <= 0) break; sink.write(buf, n * r.channels); produced += n } }
                        var pos = 0L
                        while (pos < r.frames) {
                            if (isCancelled()) return null
                            val chunk = r.readFrames(pos, 8192)
                            s.write(chunk, chunk.size / r.channels); drain()
                            pos += chunk.size / r.channels; onProgress(pos.toFloat() / r.frames)
                        }
                        s.flush(); drain()
                    }
                }
            }
            if (isCancelled()) return null
            require(produced > 0) { "Engine returned no audio" }
            encoder.encode(work, dest, format, isCancelled)
            if (isCancelled()) { dest.delete(); return null }
            return dest
        } catch (e: Throwable) { if (dest.exists() && format != TempoPitchFormat.WAV) dest.delete(); throw e }
        finally { work.delete() }
    }
}
