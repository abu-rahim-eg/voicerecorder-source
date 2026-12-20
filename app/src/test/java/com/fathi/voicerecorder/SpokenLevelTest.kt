package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A level is said in words: whole decibels, "minus" instead of a dash, and never three decimals. A screen reader reads
 * "-42.7 dBFS" as a dash and a point, and a tenth of a decibel never helps a person listening. */
class SpokenLevelTest {
    @Test
    fun aLevelIsWholeAndSaysMinus() {
        assertEquals("minus 43 dBFS", SpokenLevel.db(-42.7))
        assertEquals("minus 1 dBFS", SpokenLevel.db(-0.6))
        assertEquals("0 dBFS", SpokenLevel.db(0.0))
        assertEquals("6 dBFS", SpokenLevel.db(5.5))
        assertEquals("minus 14 LUFS", SpokenLevel.db(-14.023, "LUFS"))
        assertEquals("not known", SpokenLevel.db(Double.NaN))
    }

    @Test
    fun noLevelIsFormattedWithDecimals() {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        for (file in dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!) {
            val text = file.readText()
            for (pattern in listOf("%.1f dBFS", "%.2f dBFS", "%.3f LUFS", "%.3f dBTP")) {
                assertFalse("${file.name} formats a level with decimals: $pattern", text.contains(pattern))
            }
        }
    }
}
