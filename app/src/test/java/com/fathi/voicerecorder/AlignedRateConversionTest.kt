package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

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

    private fun frameAt(file: File, info: WavIO.Info, index: Long): FloatArray {
        val buffer = ByteBuffer.allocate(info.channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        RandomAccessFile(file, "r").use { handle ->
            handle.seek(info.dataOffset + index * info.channels * 4)
            handle.readFully(buffer.array())
        }
        return FloatArray(info.channels) { buffer.getFloat(it * 4) }
    }

    private fun lastFrame(file: File, info: WavIO.Info): FloatArray =
        frameAt(file, info, info.dataSize / info.frameSize - 1)

    @Test fun theLengthHelperKeepsTheDurationAtAnotherRate() {
        assertEquals(16000L, AlignedRateConversion.framesAt(44100, 44100, 16000))
        assertEquals(334L, AlignedRateConversion.framesAt(1001, 48000, 16000))
        assertEquals(36L, AlignedRateConversion.framesAt(100, 44100, 16000))
    }

    @Test fun aStereoRoundTripKeepsTheFrameCountAndBothChannels() {
        val root = Files.createTempDirectory("rate-stereo").toFile()
        try {
            val input = source(root, 44100, 44100, 2)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000, 16000L)
            assertEquals(16000, WavIO.read(there).sampleRate)
            assertEquals(2, WavIO.read(there).channels)
            assertEquals(16000L, WavIO.read(there).dataSize / WavIO.read(there).frameSize)
            AlignedRateConversion.render(there, back, 44100, 44100L)
            val info = WavIO.read(back)
            assertEquals(44100, info.sampleRate)
            assertEquals(2, info.channels)
            assertEquals(44100L, info.dataSize / info.frameSize)
            // The two channels must come back on their own sides: no averaging, no swap.
            val frame = frameAt(back, info, 0)
            assertEquals(0.5f, frame[0], 0.02f)
            assertEquals(-0.5f, frame[1], 0.02f)
        } finally { root.deleteRecursively() }
    }

    @Test fun aMonoFileStaysMonoAndComesBackAtTheLengthItWasAsked() {
        val root = Files.createTempDirectory("rate-mono").toFile()
        try {
            val input = source(root, 1001, 48000, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000, 334L)
            assertEquals(1, WavIO.read(there).channels)
            AlignedRateConversion.render(there, back, 48000, 1001L)
            val info = WavIO.read(back)
            assertEquals(1, info.channels)
            assertEquals(48000, info.sampleRate)
            assertEquals(1001L, info.dataSize / info.frameSize)
        } finally { root.deleteRecursively() }
    }

    @Test fun aRoundTripThatLandsShortEndsInSilenceNotInGarbage() {
        // 100 frames at 44100 become 36 at 16000, and 36 at 16000 become 99 back at 44100: one frame of silence.
        val root = Files.createTempDirectory("rate-pad").toFile()
        try {
            val input = source(root, 100, 44100, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000, 36L)
            assertEquals(36L, WavIO.read(there).dataSize / WavIO.read(there).frameSize)
            AlignedRateConversion.render(there, back, 44100, 100L)
            val info = WavIO.read(back)
            assertEquals(100L, info.dataSize / info.frameSize)
            assertEquals(0f, lastFrame(back, info).single(), 0.0001f)
            assertEquals(0.5f, frameAt(back, info, 0).single(), 0.02f)
        } finally { root.deleteRecursively() }
    }

    @Test fun aRoundTripThatLandsLongIsTrimmedAndKeepsItsAudio() {
        // 101 frames at 44100 become 37 at 16000, and 37 at 16000 become 102 back at 44100: the extra frame goes.
        val root = Files.createTempDirectory("rate-trim").toFile()
        try {
            val input = source(root, 101, 44100, 1)
            val there = File(root, "there.wav")
            val back = File(root, "back.wav")
            AlignedRateConversion.render(input, there, 16000, 37L)
            assertEquals(37L, WavIO.read(there).dataSize / WavIO.read(there).frameSize)
            AlignedRateConversion.render(there, back, 44100, 101L)
            val info = WavIO.read(back)
            assertEquals(101L, info.dataSize / info.frameSize)
            assertEquals(0.5f, lastFrame(back, info).single(), 0.02f)
        } finally { root.deleteRecursively() }
    }

    @Test fun aFileAlreadyAtTheRateIsRefusedRatherThanConvertedToItself() {
        val root = Files.createTempDirectory("rate-same").toFile()
        try {
            val input = source(root, 100, 16000, 1)
            assertThrows(IllegalArgumentException::class.java) {
                AlignedRateConversion.render(input, File(root, "out.wav"), 16000, 100L)
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun aFinishedConversionLeavesOnlyItsResult() {
        val root = Files.createTempDirectory("rate-clean").toFile()
        try {
            val input = source(root, 1000, 44100, 1)
            AlignedRateConversion.render(input, File(root, "out.wav"), 16000, 363L)
            assertEquals(listOf("out.wav", "source.wav"), root.list()!!.sorted())
        } finally { root.deleteRecursively() }
    }

    @Test fun aCancelledConversionLeavesNoOutputAndNoTemporaryFiles() {
        val root = Files.createTempDirectory("rate-cancel").toFile()
        try {
            val input = source(root, 2000, 44100, 1)
            val output = File(root, "out.wav")
            assertThrows(CancellationException::class.java) {
                AlignedRateConversion.render(input, output, 16000, 726L) { true }
            }
            assertFalse(output.exists())
            assertEquals(listOf("source.wav"), root.list()!!.sorted())
        } finally { root.deleteRecursively() }
    }

    @Test fun aRateNoFilterCanRunAtIsRefused() {
        val root = Files.createTempDirectory("rate-odd").toFile()
        try {
            val input = source(root, 100, 44100, 1)
            assertThrows(IllegalArgumentException::class.java) {
                AlignedRateConversion.render(input, File(root, "out.wav"), 22050, 50L)
            }
        } finally { root.deleteRecursively() }
    }
}
