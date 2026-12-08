package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FileFadeTest {
    private fun dir() = java.nio.file.Files.createTempDirectory("ff").toFile()
    private fun wav(d: File, frames: Int = 16000, ch: Int = 1, rate: Int = 16000): File {
        val f = File(d, "rec.wav"); TempoPitchJob.writeWav16(f, TempoPitchJob.Pcm(rate, ch, ShortArray(frames * ch) { 10000 })); return f
    }
    @Test fun defaultsAreTwentyMsLinear() {
        val p = FileFade.Params(); assertEquals(20, p.inMs); assertEquals(20, p.outMs); assertEquals(FileFade.Curve.LINEAR, p.curve)
        assertEquals(listOf(5, 10, 15, 20, 30, 40, 50, 60), FileFade.CHOICES)
        assertEquals("_fade_in20_out20", p.suffix()); assertEquals("_fade_in5_out0_eq", FileFade.Params(5, 0, FileFade.Curve.EQUAL_POWER).suffix())
    }
    @Test fun gainShapeMatchesClipFades() {
        val total = 1000L; val fi = 100L; val fo = 50L
        assertEquals(0.0, FileFade.gain(0, total, fi, fo, FileFade.Curve.LINEAR), 1e-9)
        assertEquals(1.0, FileFade.gain(99, total, fi, fo, FileFade.Curve.LINEAR), 1e-9)
        assertEquals(1.0, FileFade.gain(500, total, fi, fo, FileFade.Curve.LINEAR), 1e-9)
        assertEquals(0.0, FileFade.gain(999, total, fi, fo, FileFade.Curve.LINEAR), 1e-9)
        assertEquals(Math.sin(Math.PI / 4), FileFade.gain(0, 1000, 3, 0, FileFade.Curve.EQUAL_POWER) + Math.sin(Math.PI / 4), 1e-9)
        assertEquals(1.0, FileFade.gain(2, 1000, 3, 0, FileFade.Curve.EQUAL_POWER), 1e-9)
        for (i in 0L until 1000L) { val g = FileFade.gain(i, total, fi, fo, FileFade.Curve.EQUAL_POWER); assertTrue(g in 0.0..1.0) }
    }
    @Test fun fileCopyHasFadedEdgesAndOriginalUntouched() {
        val d = dir(); val src = wav(d); val before = src.readBytes()
        val out = FileFade.run(src, d, FileFade.Params(20, 20))!!
        assertEquals("rec_fade_in20_out20.wav", out.name)
        val s = TempoPitchJob.readWav16(out).samples
        assertEquals(16000, s.size); assertEquals(0, s[0].toInt()); assertEquals(0, s[s.size - 1].toInt())
        assertEquals(10000, s[8000].toInt()); assertTrue(s[160].toInt() in 1..9999)
        assertEquals(10000, s[320].toInt())   // 20 ms at 16 kHz is 320 frames, first full-gain frame
        assertArrayEquals(before, src.readBytes())
        assertEquals("rec_fade_in20_out20_2.wav", FileFade.run(src, d, FileFade.Params(20, 20))!!.name)
    }
    @Test fun stereoChannelsFadeTogether() {
        val d = dir(); val src = wav(d, 1000, 2); val out = FileFade.run(src, d, FileFade.Params(5, 0))!!
        val s = TempoPitchJob.readWav16(out)
        assertEquals(2, s.channels)
        for (f in 0 until 200) assertEquals(s.samples[f * 2].toInt(), s.samples[f * 2 + 1].toInt())
    }
    @Test fun offSideIsUntouchedAndBothOffRefused() {
        val d = dir(); val src = wav(d); val out = FileFade.run(src, d, FileFade.Params(0, 20))!!
        val s = TempoPitchJob.readWav16(out).samples; assertEquals(10000, s[0].toInt()); assertEquals(0, s[s.size - 1].toInt())
        assertThrows(IllegalArgumentException::class.java) { FileFade.run(src, d, FileFade.Params(0, 0)) }
    }
    @Test fun tooLongAndOutOfRangeRefusedNothingLeft() {
        val d = dir(); val src = wav(d, 1600)   // 100 ms
        assertThrows(IllegalArgumentException::class.java) { FileFade.run(src, d, FileFade.Params(60, 60)) }
        assertThrows(IllegalArgumentException::class.java) { FileFade.run(src, d, FileFade.Params(20000, 0)) }
        assertEquals(listOf("rec.wav"), d.list()!!.toList())
    }
    @Test fun cancelLeavesNothing() {
        val d = dir(); val src = wav(d)
        assertNull(FileFade.run(src, d, FileFade.Params(), isCancelled = { true }))
        assertEquals(listOf("rec.wav"), d.list()!!.toList())
    }
    @Test fun previewFirstAndLastFiveSecondsMatchFileAndCheckboxPicksOriginal() {
        val d = dir(); val src = wav(d, 16000 * 8)
        val first = FileFade.readPart(src, false); val last = FileFade.readPart(src, true)
        assertEquals(16000 * 5, first.pcm.samples.size); assertEquals(0L, first.startFrame)
        assertEquals(16000L * 3, last.startFrame); assertEquals(16000L * 8, last.totalFrames)
        val p = FileFade.Params(20, 20)
        assertEquals(0, FileFade.render(first, p, true).samples[0].toInt()); assertEquals(10000, FileFade.render(first, p, true).samples[16000 * 5 - 1].toInt())
        assertEquals(0, FileFade.render(last, p, true).samples.last().toInt()); assertEquals(10000, FileFade.render(last, p, true).samples[0].toInt())
        assertEquals(10000, FileFade.render(first, p, false).samples[0].toInt())   // unchecked: original
        assertEquals(10000, first.pcm.samples[0].toInt())                           // render never changes the source slice
    }
    @Test fun shortFileWholeFileIsPreview() {
        val d = dir(); val src = wav(d, 8000)
        val part = FileFade.readPart(src, true); assertEquals(8000, part.pcm.samples.size); assertEquals(0L, part.startFrame)
        val r = FileFade.render(part, FileFade.Params(20, 20), true).samples; assertEquals(0, r[0].toInt()); assertEquals(0, r.last().toInt())
    }
    private class Mem : FileFadeSettings.Store {
        val m = mutableMapOf<String, Any?>()
        override fun getInt(key: String, default: Int) = (m[key] as? Int) ?: default
        override fun getString(key: String) = m[key] as? String
        override fun put(ints: Map<String, Int>, strings: Map<String, String?>) { m.putAll(ints); strings.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v } }
        override fun clear() = m.clear()
    }
    @Test fun settingsDefaultsRoundTripClampForget() {
        val s = Mem(); assertEquals(FileFadeSettings.Values(), FileFadeSettings.load(s))
        FileFadeSettings.save(s, FileFadeSettings.Values(45, 0, FileFade.Curve.EQUAL_POWER, false, TempoPitchFormat.MP3))
        assertEquals(FileFadeSettings.Values(45, 0, FileFade.Curve.EQUAL_POWER, false, TempoPitchFormat.MP3), FileFadeSettings.load(s))
        s.m["in_ms"] = 99999; assertEquals(10000, FileFadeSettings.load(s).inMs)
        FileFadeSettings.forget(s); assertEquals(FileFadeSettings.Values(), FileFadeSettings.load(s))
    }

    @Test fun onlyHundredthsChoicesAreOffered() {
        assertEquals(listOf(10, 20, 30, 40, 50, 60), FileFade.CHOICES_HUNDREDTHS)
        assertTrue(FileFade.CHOICES_HUNDREDTHS.all { it % 10 == 0 })
    }
}
