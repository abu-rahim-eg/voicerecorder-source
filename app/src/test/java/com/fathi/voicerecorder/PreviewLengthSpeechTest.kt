package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Preview lengths and the recording timer are read out. The preview lengths come from settings and can be
 * one second, which used to read "Play first 1 seconds", and the timer said its length in bare seconds
 * ("5400 seconds") instead of hours and minutes. */
class PreviewLengthSpeechTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun oneSecondIsOneSecondInTheFadeAndCrossfadePreviews() {
        val fade = source("ui/FileFadePanel.kt")
        assertFalse(fade.contains("FileFade.PREVIEW_SECONDS+\" seconds\""))
        assertTrue(fade.contains("counted(FileFade.PREVIEW_SECONDS,\"second\")"))
        val cross = source("ui/FileCrossfadePanel.kt")
        assertFalse(cross.contains("CrossfadePlan.PREVIEW_SECONDS + \" seconds"))
        assertTrue(cross.contains("counted(CrossfadePlan.PREVIEW_SECONDS,\"second\")"))
        assertEquals("1 second", counted(1, "second"))
        assertEquals("3 seconds", counted(3, "second"))
    }

    @Test
    fun theRecordingTimerSaysHoursAndMinutes() {
        val timer = source("ui/RecordingTimerDialog.kt")
        assertFalse(timer.contains("(it/1000).toString()+\" seconds\""))
        assertTrue(timer.contains("SpokenTime.positionFromMilliseconds(it)"))
        assertEquals("1 hour 30 minutes", SpokenTime.positionFromMilliseconds(5_400_000L))
        assertEquals("1 second", SpokenTime.positionFromMilliseconds(1_000L))
        assertEquals("45 minutes", SpokenTime.positionFromMilliseconds(2_700_000L))
    }
}
