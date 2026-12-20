package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Conversion for a filter that only runs at another rate.
 *
 * [frames] is the exact frame count the result must have, because every later stage and the aligned preview
 * compare the result with the file frame by frame. The caller knows that number: converting a stage to a filter's
 * rate keeps the duration, and converting the filter's result back has to land on the stage's own length. A round
 * trip can land a frame short or long, so the end is trimmed or padded with silence. Nothing at the start moves. */
internal object AlignedRateConversion {
    fun render(source: File, output: File, targetRate: Int, frames: Long, cancelled: () -> Boolean = {false}) {
        val before = WavIO.read(source)
        require(before.channels in 1..2 && before.dataSize > 0) { "This file has to have audio and one or two channels before its rate can be converted. Nothing was changed." }
        require(targetRate != before.sampleRate) { "This file is already at " + targetRate + " hertz. Nothing was changed." }
        require(frames > 0) { "The length the converted file must have was not given. Nothing was changed." }
        require(frames * before.channels * 4 <= 0xffffffffL - 36) { "The converted file would be larger than a WAV file can be. Nothing was changed." }
        // A prepared name, not a created file: the conversion refuses to write over an existing file.
        val parent = output.absoluteFile.parentFile
        val prepared = File(parent, ".rate_" + java.util.UUID.randomUUID() + ".wav")
        val exact = File(parent, ".rate_exact_" + java.util.UUID.randomUUID() + ".wav")
        try {
            MonoPreparation.renderChannels(source, prepared, targetRate, true, cancelled)
            val converted = WavIO.read(prepared)
            require(converted.channels == before.channels) { "The rate conversion changed the number of channels. Nothing was kept." }
            require(converted.sampleRate == targetRate) { "The rate conversion did not reach " + targetRate + " hertz. Nothing was kept." }
            val have = converted.dataSize / converted.frameSize
            val frameBytes = converted.frameSize
            RandomAccessFile(prepared, "r").use { input -> RandomAccessFile(exact, "rw").use { out ->
                out.write(ByteArray(44))
                input.seek(converted.dataOffset)
                val block = ByteArray(64 * 1024 / frameBytes * frameBytes)
                val perBlock = block.size / frameBytes
                var copied = 0L
                val keep = minOf(have, frames)
                while (copied < keep) {
                    if (cancelled()) throw CancellationException("Rate conversion cancelled")
                    val n = minOf(perBlock.toLong(), keep - copied).toInt()
                    input.readFully(block, 0, n * frameBytes)
                    out.write(block, 0, n * frameBytes)
                    copied += n
                }
                var pad = frames - keep
                while (pad > 0) {
                    if (cancelled()) throw CancellationException("Rate conversion cancelled")
                    val n = minOf(perBlock.toLong(), pad).toInt()
                    java.util.Arrays.fill(block, 0, n * frameBytes, 0)
                    out.write(block, 0, n * frameBytes)
                    pad -= n
                }
                WavIO.header(out, frames * frameBytes, converted.sampleRate, converted.channels, converted.bits)
                out.fd.sync()
            } }
            Files.move(exact.toPath(), output.toPath())
        } finally { prepared.delete();exact.delete() }
    }

    /** The frame count that keeps a source's duration at another rate, rounded the way the conversion rounds. */
    fun framesAt(sourceFrames: Long, sourceRate: Int, targetRate: Int): Long =
        (sourceFrames * targetRate + sourceRate / 2) / sourceRate
}
