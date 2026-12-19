package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The promises the app makes by ear, guarded against a later change undoing them quietly. Each one was a real fault
 * found by the review and fixed; these read the source so the fix cannot be lost without a red build. */
class SpokenPromiseTest {
    private fun mainFiles(): List<File> {
        val roots = listOf(File("src/main/java/com/fathi/voicerecorder"), File("app/src/main/java/com/fathi/voicerecorder"))
        val root = roots.firstOrNull { it.isDirectory } ?: error("main source not found")
        return root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
    }

    /** A toast is a visual popup and may never be spoken, so a refusal that is only a toast can pass in silence. */
    @Test
    fun aToastIsNeverTheOnlyWayARefusalIsShown() {
        val offenders = mainFiles().filter { it.readText().contains("Toast.makeText") }.map { it.name }
        assertTrue("Only MainActivity may show a toast, and only through its sayShort helper: $offenders",
            offenders.all { it == "MainActivity.kt" })
    }

    /** "exceeds true" and "failed false" were real; a Boolean must never be joined into a line a person reads or hears. */
    @Test
    fun noLineJoinsABoolean() {
        val pattern = Regex("""(Text\(|say\()[^)]*\+\s*(is[A-Z][A-Za-z]*|has[A-Z][A-Za-z]*|can[A-Z][A-Za-z]*)\b""")
        val offenders = mainFiles().flatMap { file ->
            file.readText().split("\n").withIndex().filter { (_, line) -> pattern.containsMatchIn(line) }
                .map { (index, line) -> file.name + ":" + (index + 1) + " " + line.trim().take(80) }
        }
        assertTrue("A Boolean is being joined into a spoken or written line: $offenders", offenders.isEmpty())
    }

    /** Every time a person types or hears is hours, minutes, seconds and hundredths. Decimal seconds came back once. */
    @Test
    fun noSpokenTimeUsesADecimal() {
        val offenders = mainFiles().flatMap { file ->
            file.readText().split("\n").withIndex().filter { (_, line) ->
                (line.contains("say(") || line.contains("Text(")) &&
                    (line.contains("%.3f") || line.contains("%.2f seconds") || line.contains("%.1f seconds"))
            }.map { (index, line) -> file.name + ":" + (index + 1) + " " + line.trim().take(80) }
        }
        assertTrue("A spoken time is being formatted with decimals instead of the four places: $offenders", offenders.isEmpty())
    }
}
