package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Sample-exact cut of a 32-bit float WAV stage to the kept range of a TrimPlan. Copies bytes, no resampling, no
 * 16-bit step, stereo kept. The input file is never changed. */
internal object TrimAudio {
    fun render(input: File, output: File, startFrame: Long, endFrame: Long, cancelled: () -> Boolean = { false }) {
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile != output.canonicalFile)
        val snapshot = VerifiedWavSource.capture(input, cancelled); val info = snapshot.info
        require(info.bits == 32 && info.encoding == 3 && info.dataSize > 0)
        val total = info.dataSize / info.frameSize
        require(startFrame in 0 until endFrame && endFrame <= total) { "Trim range is outside the file" }
        val temp = File.createTempFile(".trim_", ".part", output.absoluteFile.parentFile)
        try {
            RandomAccessFile(input, "r").use { source -> RandomAccessFile(temp, "rw").use { target ->
                source.seek(info.dataOffset + startFrame * info.frameSize); target.write(ByteArray(44))
                val bytes = ByteArray(4096 * info.frameSize); var left = (endFrame - startFrame) * info.frameSize
                val kept = left
                while (left > 0) {
                    if (cancelled()) throw CancellationException("Trim cancelled")
                    val n = minOf(left, bytes.size.toLong()).toInt(); source.readFully(bytes, 0, n); target.write(bytes, 0, n); left -= n
                }
                WavIO.header(target, kept, info.sampleRate, info.channels, 32); target.fd.sync()
            } }
            check(DraftJournal.identity(input, cancelled) == snapshot.identity) { "Trim input changed" }
            if (cancelled()) throw CancellationException("Trim cancelled")
            Files.move(temp.toPath(), output.toPath())
        } finally { temp.delete() }
    }
    fun render(input: File, output: File, plan: TrimPlan, cancelled: () -> Boolean = { false }) = render(input, output, plan.startFrame, plan.endFrame, cancelled)
}
