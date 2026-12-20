package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The line at the bottom of the project window is not a live region, so anything written there alone is silent. Every
 * finished outcome in that window goes through the spoken status instead. */
class ProjectWindowSpeechTest {
    private fun source(): String {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        return File(dir, "MultitrackDialog.kt").readText()
    }

    @Test
    fun theProjectWindowHasASpokenStatus() {
        val text = source()
        assertTrue("the project window has no spoken status", text.contains("fun sayStatus("))
        assertTrue("the spoken status must be announced", text.contains("status=text;accessibilityView.announceForAccessibility(text)"))
    }

    @Test
    fun everyOutcomeGoesThroughIt() {
        // Three lines stay silent on purpose: the routine "Project changed" line, the move line whose callers speak the
        // result, and the auto-save line that announces a short "Auto-saved".
        assertEquals("a new outcome was written to the silent status line", 3, Regex("status=\"").findAll(source()).count())
    }
}
