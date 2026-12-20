package com.fathi.voicerecorder

import com.fathi.voicerecorder.ui.normalizeModeLabel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ordered filter editor had three faults found in the line-by-line review: the Normalize mode
 * buttons read the raw enum name out loud ("LUFS LIMITER"), the noise gate notice glued words to its
 * punctuation, and a typed selection start or end that crossed the other end was dropped without a
 * word. Each check fails if its fault comes back. */
class OrderedEffectsCopyTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun everyNormalizeModeIsNamedTheWayItIsHeard() {
        assertEquals("Peak", normalizeModeLabel(Normalization.Mode.PEAK))
        assertEquals("Loudness units", normalizeModeLabel(Normalization.Mode.LUFS))
        assertEquals("Loudness units plus limiter", normalizeModeLabel(Normalization.Mode.LUFS_LIMITER))
        val text = source("ui/OrderedEffectsEditor.kt")
        assertTrue("The ordered editor should name the mode through normalizeModeLabel", text.contains("normalizeModeLabel(mode)"))
        assertFalse("The raw enum name must not be read out", text.contains("mode.name.replace"))
    }

    @Test
    fun theNoiseGateNoticeKeepsItsSpaces() {
        val text = source("ui/OrderedEffectsEditor.kt")
        assertTrue(text.contains("Linked-channel noise gate, not speech detection"))
        assertTrue(text.contains("Opens at threshold, closes below threshold"))
        assertFalse(text.contains("gate,not"))
        assertFalse(text.contains("threshold;closes"))
    }

    @Test
    fun aSelectionEndThatCrossesTheStartSaysWhyItWasNotKept() {
        val text = source("ui/OrderedEffectsEditor.kt")
        assertTrue(text.contains("The start must come before the end at "))
        assertTrue(text.contains("The end must come after the start at "))
        assertTrue(text.contains("Nothing changed."))
    }
}
