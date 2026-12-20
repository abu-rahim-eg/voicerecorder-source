package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/** The reports that describe a clip or a track are read aloud, and so is the level command. None of them may format a
 * number with a decimal: a screen reader says the point and reads the minus as a dash. */
class ReportSpeechTest {
    private val files = listOf("ClipDetails.kt", "ClipEdges.kt", "TrackPanel.kt", "TrackSends.kt", "SpokenMeter.kt", "ClipMoves.kt")

    private fun read(name: String): String {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder"), File("app/src/main/java/com/fathi/voicerecorder"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("sources not found")
        return File(dir, name).readText()
    }

    @Test
    fun noReportSentenceHoldsADecimalFormat() {
        for (name in files) {
            val text = read(name)
            for (decimal in listOf("%.1f", "%.2f", "%.3f")) {
                assertFalse(name + " formats a number with a decimal: " + decimal, text.contains(decimal))
            }
        }
    }
}
