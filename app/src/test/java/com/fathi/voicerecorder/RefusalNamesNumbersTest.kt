package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A refusal he hears must say what is wrong and which numbers are allowed. "Not in the shown range" points at
 * something on a screen he cannot see, and "check the example above" asks him to look. Every typed-value refusal in
 * the interface now carries its own range in words. */
class RefusalNamesNumbersTest {
    private fun uiSources(): List<Pair<String, String>> {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!.sortedBy { it.name }.map { it.name to it.readText() }
    }

    @Test
    fun noRefusalPointsAtSomethingOnTheScreen() {
        val vague = listOf("shown range", "Check the example above", "see above", "as shown")
        for ((name, text) in uiSources()) for (phrase in vague) {
            assertFalse("$name refuses with a pointer to the screen: $phrase", text.contains(phrase))
        }
    }

    @Test
    fun everyTypedValueRefusalNamesItsRange() {
        val named = listOf(
            "ValueActions.kt" to "from \" + spec.format(spec.min) + \" to \" + spec.format(spec.max)",
            "SpecControlViews.kt" to "from \"+def.spoken(def.min)+\" to \"+def.spoken(def.max)",
            "EffectValueControl.kt" to "Enter a whole number from ",
            "PitchQuarterControl.kt" to "Enter a number from -12 to 12 in steps of 0.25"
        )
        val all = uiSources().toMap()
        for ((file, phrase) in named) {
            val text = all[file] ?: error("$file missing")
            assertTrue("$file no longer names the range in its refusal", text.contains(phrase))
        }
    }

    @Test
    fun noRefusalSendsHimToDiagnostics() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.isDirectory }
            ?: error("sources not found")
        val spoken = listOf("say(", "announceForAccessibility(", "issue=", "message=", "status=", "lastCaptureMessage=", "operationError =", "stateDescription=", "contentDescription=")
        root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { file ->
            for ((index, line) in file.readLines().withIndex()) {
                assertFalse("${file.name} sends him to diagnostics", line.contains("See diagnostics") || line.contains("see diagnostics"))
                if (spoken.any { line.contains(it) }) {
                    assertFalse("${file.name}:${index + 1} sends him to the diagnostics", line.contains("diagnostic"))
                }
            }
        }
    }

    @Test
    fun aRefusedTimeNamesItsLimitsAsTimes() {
        val core = listOf(
            "PauseSplit.kt" to "SpokenTime.length(100)",
            "PauseSplit.kt" to "SpokenTime.length(60000)",
            "FileFade.kt" to "SpokenTime.length(MAX_MS.toLong())",
            "SilenceTrim.kt" to "SpokenTime.length(5000)",
            "OrderedAudioEffects.kt" to "SpokenTime.length(MAX_TRIM_MS)"
        )
        for ((file, phrase) in core) {
            val text = File("src/main/java/com/fathi/voicerecorder/$file").takeIf { it.isFile }
                ?: File("app/src/main/java/com/fathi/voicerecorder/$file")
            assertTrue("$file must name its limit as a time", text.readText().contains(phrase))
        }
    }

    @Test
    fun aRefusedRenameIsHeardNotJustShown() {
        val text = uiSources().toMap()["FilesScreen.kt"] ?: error("FilesScreen.kt missing")
        assertTrue("the rename refusal must be announced", text.contains("renameView.announceForAccessibility(sentence)"))
        assertTrue("the rename refusal must be a live region", text.contains("liveRegion"))
    }
}
