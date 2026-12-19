package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every window in the ui package opens by saying what it is, and every dialog goes through the shared wrapper that
 * makes its title a heading, gives it a Cancel action and lets the title take focus. These read the source because the
 * thing being guarded is the shape of the code: a new dialog that skips the wrapper, or one with no title, is exactly
 * how the clock boxes and the EQ windows lost their spoken title in the first place. */
class AccessibleDialogTest {
    private fun uiDir(): File =
        listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
            .firstOrNull { it.isDirectory } ?: error("ui package not found")

    private fun files(): List<File> = uiDir().listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!.sortedBy { it.name }

    @Test
    fun noFileBypassesTheSharedDialog() {
        val offenders = files().filter { it.readText().contains("import androidx.compose.material3.AlertDialog") }.map { it.name }
        assertTrue("These files import the Material dialog directly, so the shared wrapper never applies: $offenders", offenders.isEmpty())
    }

    @Test
    fun everyAlertDialogHasATitle() {
        val offenders = mutableListOf<String>()
        for (file in files()) {
            if (file.name == "AccessibleDialog.kt") continue
            val text = file.readText()
            var from = 0
            while (true) {
                val at = text.indexOf("AlertDialog(", from)
                if (at < 0) break
                from = at + 1
                val head = text.substring(at, minOf(text.length, at + 600))
                if (!head.contains("title = ") && !head.contains("title={" ) && !head.contains("title ={")) {
                    offenders += file.name
                    break
                }
            }
        }
        assertTrue("These dialogs have no title, so nothing is heard before the body: $offenders", offenders.isEmpty())
    }

    @Test
    fun everyFullScreenDialogHasAHeading() {
        val offenders = mutableListOf<String>()
        for (file in files()) {
            val text = file.readText()
            var from = 0
            while (true) {
                val at = text.indexOf("window.Dialog(", from)
                if (at < 0) break
                from = at + 1
                val head = text.substring(at, minOf(text.length, at + 800))
                // A window that only calls another composable is titled inside that composable, which the
                // heading check below cannot see, so those are judged by the file that draws them.
                val delegates = !head.contains("Text(")
                if (!delegates && !head.contains("heading()")) {
                    offenders += file.name
                    break
                }
            }
        }
        assertTrue("These full-screen windows never say what they are: $offenders", offenders.isEmpty())
    }
}
