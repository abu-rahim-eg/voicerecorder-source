package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class TempoPitchJobTest {
    /** Keeps every second frame. */
    private class Fake : TempoPitchEngine {
        override val engineName = "fake"
        var seen: TempoPitchParams? = null
        override fun openStream(sampleRate: Int, channels: Int, params: TempoPitchParams): TempoPitchStream {
            seen = params
            var q = ShortArray(0); var n = 0
            return object : TempoPitchStream {
                override fun write(samples: ShortArray, frames: Int) {
                    for (f in 0 until frames) { if (n++ % 2 == 0) q += samples.copyOfRange(f * channels, f * channels + channels) }
                }
                override fun read(out: ShortArray): Int { val k = minOf(q.size, out.size) / channels * channels; q.copyInto(out, 0, 0, k); q = q.copyOfRange(k, q.size); return k / channels }
                override fun flush() {}
                override fun close() {}
            }
        }
    }
    private fun dir() = java.nio.file.Files.createTempDirectory("tp").toFile()
    private fun wav(d: File, ch: Int = 1): File {
        val f = File(d, "rec.wav"); TempoPitchJob.writeWav16(f, TempoPitchJob.Pcm(16000, ch, ShortArray(1000) { (it % 100).toShort() })); return f
    }

    @Test fun roundTripAndNewNumberedCopy() {
        val d = dir(); val src = wav(d); val before = src.readBytes()
        val fake = Fake(); val p = TempoPitchParams(1.25f, 3f)
        val out = TempoPitchJob.run(src, d, fake, p)!!
        assertEquals("rec_t125_p+3.wav", out.name); assertEquals(p, fake.seen)
        assertEquals(500, TempoPitchJob.readWav16(out).samples.size)
        assertArrayEquals(before, src.readBytes())
        assertEquals("rec_t125_p+3_2.wav", TempoPitchJob.run(src, d, fake, p)!!.name)
    }
    @Test fun cancelLeavesNothing() {
        val d = dir(); val src = wav(d)
        assertNull(TempoPitchJob.run(src, d, Fake(), TempoPitchParams(1.5f, 0f), isCancelled = { true }))
        assertEquals(listOf("rec.wav"), d.list()!!.toList())
    }
    @Test fun identityRefused() {
        val d = dir(); val src = wav(d)
        assertThrows(IllegalArgumentException::class.java) { TempoPitchJob.run(src, d, Fake(), TempoPitchParams(1f, 0f)) }
    }
    @Test fun stereoKeptAndNonPcmRejected() {
        val d = dir(); val src = wav(d, 2)
        assertEquals(2, TempoPitchJob.readWav16(src).channels)
        val bad = File(d, "bad.wav"); bad.writeText("not a wav at all")
        assertThrows(IllegalArgumentException::class.java) { TempoPitchJob.readWav16(bad) }
    }
}

class TempoPitchJobWideFormatTest {
    private fun wavBytes(fmt: Int, bits: Int, body: ByteArray): ByteArray {
        val b = java.nio.ByteBuffer.allocate(44 + body.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + body.size).put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(16)
        b.putShort(fmt.toShort()).putShort(1).putInt(8000).putInt(8000 * bits / 8).putShort((bits / 8).toShort()).putShort(bits.toShort())
        b.put("data".toByteArray()).putInt(body.size).put(body); return b.array()
    }
    private fun read(bytes: ByteArray) = File.createTempFile("wide", ".wav").also { it.writeBytes(bytes); it.deleteOnExit() }.let { TempoPitchJob.readWav16(it) }

    @Test fun float32ConvertsAndClamps() {
        val b = java.nio.ByteBuffer.allocate(12).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(0.5f).putFloat(-2f).putFloat(0f)
        val s = read(wavBytes(3, 32, b.array())).samples
        assertEquals(16384, s[0].toInt()); assertEquals(-32767, s[1].toInt()); assertEquals(0, s[2].toInt())
    }
    @Test fun pcm24KeepsTopBits() {
        val s = read(wavBytes(1, 24, byteArrayOf(0, 0, 0x40, 0, 0, 0xC0.toByte()))).samples
        assertEquals(16384, s[0].toInt()); assertEquals(-16384, s[1].toInt())
    }
    @Test fun pcm32KeepsTopBits() {
        val s = read(wavBytes(1, 32, byteArrayOf(0, 0, 0, 0x40))).samples
        assertEquals(16384, s[0].toInt())
    }
    @Test fun unsupportedBitsRejected() {
        assertThrows(IllegalArgumentException::class.java) { read(wavBytes(1, 8, byteArrayOf(1, 2))) }
    }
}

class TempoPitchPreviewTest {
    private fun pcm(ch: Int = 1, seconds: Int = 12) = TempoPitchJob.Pcm(1000, ch, ShortArray(1000 * seconds * ch) { (it / ch).toShort() })
    private val half = object : TempoPitchEngine {
        override val engineName = "half"
        override fun process(input: ShortArray, sampleRate: Int, channels: Int, params: TempoPitchParams, onProgress: (Float) -> Unit, isCancelled: () -> Boolean): ShortArray? =
            if (isCancelled()) null else input.copyOf(input.size / 2)
    }
    @Test fun sliceStartsAtPositionAndIsFiveSeconds() {
        val s = TempoPitchPreview.slice(pcm(), 2000)
        assertEquals(5000, s.size); assertEquals(2000, s[0].toInt())
    }
    @Test fun sliceClampsAtEndAndKeepsStereoAligned() {
        val p = pcm(2, 12); val s = TempoPitchPreview.slice(p, 10000)
        assertEquals(2000 * 2, s.size); assertEquals(0, s.size % 2)
        assertEquals(0, TempoPitchPreview.slice(p, 99999).size)
        assertEquals(5000 * 2, TempoPitchPreview.slice(p, -50).size)
    }
    @Test fun renderUsesEngineAndReportsEmptyAndCancel() {
        val r = TempoPitchPreview.render(pcm(), 0, half, TempoPitchParams(1.5f, 0f))!!
        assertEquals(2500, r.samples.size)
        assertThrows(IllegalArgumentException::class.java) { TempoPitchPreview.render(pcm(), 99999, half, TempoPitchParams(1.5f, 0f)) }
        assertNull(TempoPitchPreview.render(pcm(), 0, half, TempoPitchParams(1.5f, 0f), isCancelled = { true }))
    }
}


class TempoPitchStreamingTest {
    private class Keep : TempoPitchEngine {
        override val engineName = "keep"
        override fun openStream(sampleRate: Int, channels: Int, params: TempoPitchParams): TempoPitchStream {
            var q = ShortArray(0)
            return object : TempoPitchStream {
                override fun write(samples: ShortArray, frames: Int) { q += samples.copyOf(frames * channels) }
                override fun read(out: ShortArray): Int { val k = minOf(q.size, out.size) / channels * channels; q.copyInto(out, 0, 0, k); q = q.copyOfRange(k, q.size); return k / channels }
                override fun flush() {}
                override fun close() {}
            }
        }
    }
    private fun dir() = java.nio.file.Files.createTempDirectory("tps").toFile()

    @Test fun longFileStreamsInChunksAndKeepsEverySample() {
        val d = dir(); val src = File(d, "long.wav")
        TempoPitchJob.writeWav16(src, TempoPitchJob.Pcm(8000, 2, ShortArray(8000 * 2 * 10) { (it % 30000).toShort() }))
        val chunks = ArrayList<Float>()
        val out = TempoPitchJob.run(src, d, Keep(), TempoPitchParams(1.5f, 0f), { chunks.add(it) })!!
        assertTrue(chunks.size > 5)
        val a = TempoPitchJob.readWav16(src).samples; val b = TempoPitchJob.readWav16(out).samples
        assertArrayEquals(a, b)
    }
    @Test fun otherFormatGoesThroughEncoderAndLeavesNoTempFiles() {
        val d = dir(); val src = File(d, "talk.flac.wav")
        TempoPitchJob.writeWav16(src, TempoPitchJob.Pcm(8000, 1, ShortArray(4000) { 5 }))
        var seen: TempoPitchFormat? = null
        val enc = TempoPitchEncoder { wav, dest, fmt, _ -> seen = fmt; dest.writeBytes(wav.readBytes()) }
        val out = TempoPitchJob.run(src, d, Keep(), TempoPitchParams(1f, 2f), format = TempoPitchFormat.FLAC, encoder = enc)!!
        assertEquals(TempoPitchFormat.FLAC, seen); assertTrue(out.name.endsWith("_t100_p+2.flac"))
        assertEquals(setOf("talk.flac.wav", out.name), d.list()!!.toSet())
    }
    @Test fun encoderFailureLeavesNoOutput() {
        val d = dir(); val src = File(d, "a.wav")
        TempoPitchJob.writeWav16(src, TempoPitchJob.Pcm(8000, 1, ShortArray(4000) { 5 }))
        val enc = TempoPitchEncoder { _, _, _, _ -> error("MP3 needs a 16, 44.1 or 48 kHz file") }
        assertThrows(IllegalStateException::class.java) { TempoPitchJob.run(src, d, Keep(), TempoPitchParams(2f, 0f), format = TempoPitchFormat.MP3, encoder = enc) }
        assertEquals(listOf("a.wav"), d.list()!!.toList())
    }
    @Test fun formatFollowsSourceExtension() {
        assertEquals(TempoPitchFormat.FLAC, TempoPitchFormat.forSource(File("x.FLAC")))
        assertEquals(TempoPitchFormat.MP3, TempoPitchFormat.forSource(File("x.mp3")))
        assertEquals(TempoPitchFormat.WAV, TempoPitchFormat.forSource(File("x.m4a")))
    }
    @Test fun previewReadsOnlyTheSegment() {
        val d = dir(); val src = File(d, "p.wav")
        TempoPitchJob.writeWav16(src, TempoPitchJob.Pcm(1000, 1, ShortArray(20000) { (it / 10).toShort() }))
        val seg = TempoPitchPreview.readSegment(src, 3000)
        assertEquals(5000, seg.samples.size); assertEquals(300, seg.samples[0].toInt())
        assertEquals(0, TempoPitchPreview.readSegment(src, 99000).samples.size)
    }
    @Test fun sonicJavaPortSpeedsUpAndPreservesStereo() {
        val rate = 16000
        val input = ShortArray(rate * 2 * 2) { (8000 * Math.sin(2 * Math.PI * 220 * (it / 2) / rate)).toInt().toShort() }
        val out = SonicEngine().process(input, rate, 2, TempoPitchParams(2f, 0f))!!
        assertEquals(0, out.size % 2)
        val ratio = out.size.toDouble() / input.size
        assertTrue("ratio $ratio", ratio in 0.4..0.6)
    }
    @Test fun sonicJavaPitchShiftKeepsLengthRoughly() {
        val rate = 16000
        val input = ShortArray(rate * 2) { (8000 * Math.sin(2 * Math.PI * 220 * it / rate)).toInt().toShort() }
        val out = SonicEngine().process(input, rate, 1, TempoPitchParams(1f, 5f))!!
        val ratio = out.size.toDouble() / input.size
        assertTrue("ratio $ratio", ratio in 0.9..1.1)
        assertTrue(out.any { it.toInt() != 0 })
    }
}
