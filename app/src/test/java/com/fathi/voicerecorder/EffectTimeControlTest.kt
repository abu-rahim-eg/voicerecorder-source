package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** In the effects editor a position or a length is a time, so it is shown, spoken and typed in hours, minutes, seconds
 * and hundredths, and one tap moves one hundredth. A filter setting such as a click window stays in milliseconds. */
class EffectTimeControlTest {
    private fun source(path: String): String {
        val candidates = listOf(File("src/main/java/com/fathi/voicerecorder/$path"), File("app/src/main/java/com/fathi/voicerecorder/$path"))
        return candidates.firstOrNull { it.isFile }?.readText() ?: error("Source not found for $path")
    }

    @Test
    fun theEditorAsksForTimeFormOnEveryTimeItTakes() {
        val editor = source("ui/OrderedEffectsEditor.kt")
        for (label in listOf("Cut from start", "Cut from end", "Point", "Length", "Selection start", "Selection end")) {
            val line = editor.lines().firstOrNull { it.contains("EffectValueControl(\"$label\"") }
            assertTrue("$label is missing from the editor", line != null)
            assertTrue("$label is still typed and spoken as milliseconds", line!!.contains("asTime = true"))
        }
    }

    @Test
    fun theControlSpeaksAndTypesATimeWhenAsked() {
        val control = source("ui/EffectValueControl.kt")
        assertTrue("the time form lost its spoken value", control.contains("SpokenTime.length(v.toLong())"))
        assertTrue("the time form lost the four-part entry", control.contains("HundredthsField(label, value.toLong()"))
        assertTrue("a tap must move one hundredth", control.contains("val stepMs = if (asTime) 10 else 1"))
    }
}
