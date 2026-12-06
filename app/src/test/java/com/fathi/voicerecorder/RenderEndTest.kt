package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.DataOutputStream
import java.io.File

/** The end he sets in the preview stops a render of that file there, the same way it stops playback. */
class RenderEndTest {
    private fun dir(): File = java.nio.file.Files.createTempDirectory("renderend").toFile()

    /** One second of silence at 48 kilohertz, sixteen bit mono, written by hand so the test owns its own source. */
    private fun wav(file: File, frames: Int, rate: Int = 48000) {
        DataOutputStream(file.outputStream()).use { o ->
            fun le16(n: Int) { o.write(n and 0xff); o.write((n ushr 8) and 0xff) }
            fun le32(n: Long) { le16((n and 0xffff).toInt()); le16(((n ushr 16) and 0xffff).toInt()) }
            val data = frames * 2L
            o.writeBytes("RIFF"); le32(36 + data); o.writeBytes("WAVEfmt ")
            le32(16); le16(1); le16(1); le32(rate.toLong()); le32(rate.toLong() * 2L); le16(2); le16(16)
            o.writeBytes("data"); le32(data)
            o.write(ByteArray(data.toInt()))
        }
    }

    @Test fun theEndForOneFileIsNotUsedForAnother() {
        val d = dir(); val a = File(d, "a.wav"); val b = File(d, "b.wav"); wav(a, 48000); wav(b, 48000)
        RenderEnd.setPath(a.absolutePath, 250L)
        try {
            assertEquals(250L, RenderEnd.endFor(a))
            assertEquals(0L, RenderEnd.endFor(b))
            assertEquals(12000L, RenderEnd.framesFor(a, 48000, 48000L))
            assertEquals(48000L, RenderEnd.framesFor(b, 48000, 48000L))
        } finally { RenderEnd.clear(a.absolutePath) }
        assertEquals(0L, RenderEnd.endFor(a))
    }

    @Test fun aSetEndStopsTheRenderThere() {
        val d = dir(); val source = File(d, "in.wav"); wav(source, 48000); val output = File(d, "out.wav")
        RenderEnd.setPath(source.absolutePath, 250L)
        try {
            val result = EqWavRender.renderForPreview(source, output, EqSnapshot.capture(EqEngine()))
            assertEquals(12000L, result.frames)
            val info = WavIO.read(output)
            assertEquals(12000L * 4L, info.dataSize)
            assertEquals(48000, info.sampleRate)
        } finally { RenderEnd.clear(source.absolutePath) }
    }

    @Test fun noEndRendersTheWholeFile() {
        val d = dir(); val source = File(d, "in.wav"); wav(source, 48000); val output = File(d, "out.wav")
        val result = EqWavRender.renderForPreview(source, output, EqSnapshot.capture(EqEngine()))
        assertEquals(48000L, result.frames)
        assertEquals(48000L * 4L, WavIO.read(output).dataSize)
    }

    @Test fun anEndPastTheFileRendersTheWholeFile() {
        val d = dir(); val source = File(d, "in.wav"); wav(source, 48000); val output = File(d, "out.wav")
        val result = EqWavRender.render(source, output, EqSnapshot.capture(EqEngine()), endMs = 60_000L)
        assertEquals(48000L, result.frames)
    }

    @Test fun closingTheWindowForgetsTheEnd() {
        val d = dir(); val source = File(d, "in.wav"); wav(source, 48000)
        RenderEnd.setPath(source.absolutePath, 500L)
        RenderEnd.clear(source.absolutePath)
        assertEquals(0L, RenderEnd.endFor(source))
        val output = File(d, "out.wav")
        assertEquals(48000L, EqWavRender.renderForPreview(source, output, EqSnapshot.capture(EqEngine())).frames)
    }
}
