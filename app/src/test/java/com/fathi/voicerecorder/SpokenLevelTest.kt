package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A level is said in words: whole decibels, "minus" instead of a dash, and never three decimals. A screen reader reads
 * "-42.7 dBFS" as a dash and a point, and a tenth of a decibel never helps a person listening. */
class SpokenLevelTest {
    @Test
    fun aLevelIsWholeAndSaysMinus() {
        assertEquals("minus 43 decibels", SpokenLevel.db(-42.7))
        assertEquals("minus 1 decibels", SpokenLevel.db(-0.6))
        assertEquals("0 decibels", SpokenLevel.db(0.0))
        assertEquals("6 decibels", SpokenLevel.db(5.5))
        assertEquals("minus 14 LUFS", SpokenLevel.db(-14.023, "LUFS"))
        assertEquals("not known", SpokenLevel.db(Double.NaN))
    }

    @Test
    fun aSamplePeakIsWholeDecibelsAndSaysHowFarOver() {
        assertEquals("silent", SpokenLevel.peak(0.0))
        assertEquals("silent", SpokenLevel.peak(Double.NaN))
        assertEquals("0 decibels", SpokenLevel.peak(1.0))
        assertEquals("minus 6 decibels", SpokenLevel.peak(0.5))
        assertEquals("minus 12 decibels", SpokenLevel.peak(0.25))
        assertEquals("6 decibels above full scale", SpokenLevel.peak(1.995))
    }

    @Test
    fun noSpokenLineInterpolatesARawSamplePeak() {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder"), File("app/src/main/java/com/fathi/voicerecorder"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("sources not found")
        val raw = listOf("+report.samplePeak", "+ report.samplePeak", "\${report.samplePeak}",
            "+report.overrangeSamples", "+ report.overrangeSamples", "\${report.overrangeSamples}")
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!! +
            File(dir, "ui").listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!.toList()
        for (file in files) for (line in file.readLines()) for (pattern in raw) {
            if (!line.contains(pattern)) continue
            assertTrue(file.name + " puts a raw peak or overrange count into a sentence: " + line.trim(),
                line.contains("SpokenLevel.peak") || line.contains("SpokenFormat.overrange"))
        }
    }

    @Test
    fun aHalfStepLevelIsSaidWithoutADecimal() {
        assertEquals("3 and a half decibels", SpokenLevel.halfPhrase(3.5))
        assertEquals("half a decibel", SpokenLevel.halfPhrase(0.5))
        assertEquals("2 decibels", SpokenLevel.halfPhrase(2.0))
        assertEquals("0 decibels", SpokenLevel.halfPhrase(0.0))
        assertEquals("3 and a half", SpokenLevel.halfPhrase(3.4, ""))
        assertEquals("half", SpokenLevel.halfPhrase(0.5, ""))
        assertEquals("not known", SpokenLevel.halfPhrase(Double.NaN))
    }

    @Test
    fun aQuarterStepValueIsSaidWithoutADecimal() {
        assertEquals("2 and a half semitones", SpokenLevel.quarterPhrase(10))
        assertEquals("2 and a quarter semitones", SpokenLevel.quarterPhrase(9))
        assertEquals("2 and three quarters semitones", SpokenLevel.quarterPhrase(11))
        assertEquals("a quarter of a semitone", SpokenLevel.quarterPhrase(1))
        assertEquals("half a semitone", SpokenLevel.quarterPhrase(2))
        assertEquals("three quarters of a semitone", SpokenLevel.quarterPhrase(3))
        assertEquals("3 semitones", SpokenLevel.quarterPhrase(12))
        assertEquals("0 semitones", SpokenLevel.quarterPhrase(0))
        assertEquals("2 and a half", SpokenLevel.quarterPhrase(10, ""))
    }

    @Test
    fun noSpokenLineCarriesADecimalNumber() {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        val spoken = listOf("say(", "announceForAccessibility(", "issue=", "message=", "status=", "stateDescription=", "contentDescription=")
        for (file in dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!) {
            for ((index, line) in file.readLines().withIndex()) {
                if (spoken.none { line.contains(it) }) continue
                for (decimal in listOf("%.1f", "%.2f", "%.3f")) {
                    assertFalse("${file.name}:${index + 1} speaks a decimal number: " + line.trim(), line.contains(decimal))
                }
            }
        }
    }

    @Test
    fun noLevelIsFormattedWithDecimals() {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        val level = Regex("%\\.[0-9]f\\s*(dB|dBFS|LUFS|dBTP|percent)")
        for (file in dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!) {
            val found = level.find(file.readText())
            assertFalse("${file.name} formats a level with decimals: " + (found?.value ?: ""), found != null)
        }
    }
}
