package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Tempo and pitch of a 32-bit float WAV stage of the filter list, with Sonic. The result is a float WAV again.
 * Sonic keeps its audio as 16-bit inside, so samples are rounded to 16-bit steps at its input and values beyond full scale
 * are clipped (counted in the result). Output length changes with the tempo. */
internal object TempoPitchAudio {
    data class Result(val outputFrames: Long, val clippedSamples: Long)

    fun render(input: File, output: File, p: TempoPitchParams, cancelled: () -> Boolean = { false }): Result {
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile != output.canonicalFile)
        val snapshot = VerifiedWavSource.capture(input, cancelled); val info = snapshot.info
        require(info.bits == 32 && info.encoding == 3 && info.dataSize > 0)
        val temp = File.createTempFile(".tempo_", ".part", output.absoluteFile.parentFile)
        var clipped = 0L; var produced = 0L
        try {
            RandomAccessFile(input, "r").use { source -> RandomAccessFile(temp, "rw").use { target ->
                source.seek(info.dataOffset); target.write(ByteArray(44))
                val ch = info.channels
                val sonic = sonic.Sonic(info.sampleRate, ch)
                if (p.keepPitch) { sonic.speed = p.tempo; sonic.pitch = p.pitchRatio } else sonic.setRate(p.tempo)
                sonic.quality = 1
                val inBytes = ByteArray(4096 * info.frameSize); val inBuf = ByteBuffer.wrap(inBytes).order(ByteOrder.LITTLE_ENDIAN)
                val floats = FloatArray(4096 * ch); val out = FloatArray(4096 * ch)
                val outBytes = ByteArray(out.size * 4); val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
                fun drain() { while (true) { val n = sonic.readFloatFromStream(out, 4096); if (n <= 0) break
                    outBuf.clear(); for (i in 0 until n * ch) outBuf.putFloat(out[i]); target.write(outBytes, 0, n * ch * 4); produced += n } }
                var left = info.dataSize
                while (left > 0) {
                    if (cancelled()) throw CancellationException("Tempo and pitch cancelled")
                    val n = minOf(left, inBytes.size.toLong()).toInt(); source.readFully(inBytes, 0, n)
                    val frames = n / info.frameSize
                    for (i in 0 until frames * ch) {
                        val x = inBuf.getFloat(i * 4)
                        val c = if (x > 1f) { clipped++; 1f } else if (x < -1f) { clipped++; -1f } else if (x.isNaN()) 0f else x
                        floats[i] = Math.round(c * 32767f) / 32767f
                    }
                    sonic.writeFloatToStream(floats, frames); drain(); left -= n
                }
                sonic.flushStream(); drain()
                require(produced > 0) { "Engine returned no audio" }
                WavIO.header(target, produced * info.frameSize, info.sampleRate, ch, 32); target.fd.sync()
            } }
            check(DraftJournal.identity(input, cancelled) == snapshot.identity) { "Tempo and pitch input changed" }
            if (cancelled()) throw CancellationException("Tempo and pitch cancelled")
            Files.move(temp.toPath(), output.toPath())
            return Result(produced, clipped)
        } finally { temp.delete() }
    }
}
