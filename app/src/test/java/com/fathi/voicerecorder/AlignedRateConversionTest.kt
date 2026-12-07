package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

/** A filter that runs at another rate gets the audio there and back. What comes back must line up with the file
 * frame for frame, or every later stage and the aligned preview would refuse it. */
class AlignedRateConversionTest {
    private fun source(root: File, frames: Int, rate: Int, channels: Int): File {
        val file = File(root, "source.wav")
        RandomAccessFile(file, "rw").use { out ->
            out.write(ByteArray(44))
            val buffer = ByteBuffer.allocate(frames * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
            repeat(frames) { repeat(channels) { channel -> buffer.putFloat(if (channel == 0) 0.5f else -0.5f) } }
            out.write(buffer.array())
            WavIO.header(out, (frames * channels * 4).toLong(), rate, channels, 32)
        }
        return file
    }

    @Test fun aStereoRoundTripKeepsTheFrameCountAndBothChannels() {
        val root = Files.createTempDirectory("rate-stereo").toFile()
        try {
            val input = source(root, 44100, 44100, 2)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000)
            assertEquals(16000, WavIO.read(there).sampleRate)
            assertEquals(2, WavIO.read(there).channels)
            AlignedRateConversion.render(there, back, 44100)
            val info = WavIO.read(back)
            assertEquals(44100, info.sampleRate)
            assertEquals(2, info.channels)
            assertEquals(44100L, info.dataSize / info.frameSize)
            // The two channels must come back on their own sides: no averaging, no swap.
            val frame = firstFrame(back, info)
            assertEquals(0.5f, frame[0], 0.02f)
            assertEquals(-0.5f, frame[1], 0.02f)
        } finally { root.deleteRecursively() }
    }

    @Test fun aMonoFileStaysMonoAndComesBackAtTheSameLength() {
        val root = Files.createTempDirectory("rate-mono").toFile()
        try {
            val input = source(root, 1001, 48000, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000)
            assertEquals(1, WavIO.read(there).channels)
            AlignedRateConversion.render(there, back, 48000)
            val info = WavIO.read(back)
            assertEquals(1, info.channels)
            assertEquals(48000, info.sampleRate)
            assertEquals(1001L, info.dataSize / info.frameSize)
        } finally { root.deleteRecursively() }
    }

    @Test fun aRoundTripThatLandsShortEndsInSilenceNotInGarbage() {
        // 100 frames at 44100 come back as 99, so one frame at the end has to be silence.
        val root = Files.createTempDirectory("rate-pad").toFile()
        try {
            val input = source(root, 100, 44100, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000)
            AlignedRateConversion.render(there, back, 44100)
            val info = WavIO.read(back)
            assertEquals(100L, info.dataSize / info.frameSize)
            assertEquals(0f, lastFrame(back, info).single(), 0.0001f)
            assertEquals(0.5f, firstFrame(back, info).single(), 0.02f)
        } finally { root.deleteRecursively() }
    }

    @Test fun aRoundTripThatLandsLongIsTrimmedAndKeepsItsAudio() {
        // 101 frames at 44100 come back as 102, so the extra frame is dropped and the audio stays as it was.
        val root = Files.createTempDirectory("rate-trim").toFile()
        try {
            val input = source(root, 101, 44100, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000)
            AlignedRateConversion.render(there, back, 44100)
            val info = WavIO.read(back)
            assertEquals(101L, info.dataSize / info.frameSize)
            assertEquals(0.5f, lastFrame(back, info).single(), 0.02f)
        } finally { root.deleteRecursively() }
    }

    private fun lastFrame(file: File, info: WavIO.Info): FloatArray {
        val buffer = ByteBuffer.allocate(info.channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        RandomAccessFile(file, "r").use { handle ->
            handle.seek(info.dataOffset + info.dataSize - info.channels * 4)
            handle.readFully(buffer.array())
        }
        return FloatArray(info.channels) { buffer.getFloat(it * 4) }
    }

    private fun firstFrame(file: File, info: WavIO.Info): FloatArray {
        val buffer = ByteBuffer.allocate(info.channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        RandomAccessFile(file, "r").use { handle ->
            handle.seek(info.dataOffset)
            handle.readFully(buffer.array())
        }
        return FloatArray(info.channels) { buffer.getFloat(it * 4) }
    }

    @Test fun aFileAlreadyAtTheRateIsRefusedRatherThanConvertedToItself() {
        val root = Files.createTempDirectory("rate-same").toFile()
        try {
            val input = source(root, 100, 16000, 1)
            assertThrows(IllegalArgumentException::class.java) {
                AlignedRateConversion.render(input, File(root, "out.wav"), 16000)
            }
        } finally { root.deleteRecursively() }
    }
}
