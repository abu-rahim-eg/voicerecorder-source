package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A trim position is typed the way he types every time: hours, minutes, seconds, hundredths. One box per edge, and
 * the label is the only thing that teaches him that form. A second box in milliseconds for the same position made him
 * tab through the same value twice, in a unit his rule does not use for a time, and its refusal was silent. It is gone,
 * and this test keeps it gone. */
class TrimPanelFieldTest {
    private fun panel(): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/ui/FileTrimPanel.kt"),
            File("app/src/main/java/com/fathi/voicerecorder/ui/FileTrimPanel.kt")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for FileTrimPanel.kt")
        return file.readText()
    }

    private fun sharedField(): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/ui/ClockBoundField.kt"),
            File("app/src/main/java/com/fathi/voicerecorder/ui/ClockBoundField.kt")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for ClockBoundField.kt")
        return file.readText()
    }

    @Test
    fun oneTimeBoxPerEdgeInTheFourPlaces() {
        val source = panel()
        assertTrue("the trim box must be the shared four-part field", source.contains("ClockBoundField("))
        assertTrue("the shared field must teach hours, minutes, seconds and hundredths", sharedField().contains("ClockFields.PLACE_WORD"))
        assertFalse("a raw millisecond position box came back", source.contains("liveMs"))
        assertFalse("a raw millisecond position box came back", source.contains("snapMs"))
        assertFalse("the panel sets a position from milliseconds again", source.contains("setCutStartMs") || source.contains("setCutEndMs"))
    }

    @Test
    fun theTimeBoxIsTheOneThatSpeaksItsRefusal() {
        val source = panel()
        assertTrue("the trim box must be the shared four-part field with a spoken refusal", source.contains("ClockBoundField(label, here"))
        assertTrue("the four boxes must be reachable from the trim box", source.contains("ClockBoxesDialog(name = label"))
    }

    @Test
    fun theStepIsSaidInWordsWhereHeHearsIt() {
        val source = panel()
        assertTrue("the step line must say milliseconds, not ms", source.contains("Step \" + step + \" milliseconds"))
        assertFalse("the step line went back to the abbreviation", source.contains("Step \" + step + \" ms"))
    }
}
