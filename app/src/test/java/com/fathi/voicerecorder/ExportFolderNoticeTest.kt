package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the Exports folder cannot be used, the result lands somewhere else. He has to hear where, or he looks in the
 * folder the window names and finds nothing. */
class ExportFolderNoticeTest {
    private fun source(): String {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        return File(dir, "OrderedFileEffectsDialog.kt").readText()
    }

    @Test
    fun aFolderThatWasNotUsedIsSaid() {
        val text = source()
        assertTrue("the fallback reason is not kept", text.contains("exportsNote=exportsPlace.reason"))
        assertTrue("the saved line does not say where it went", text.contains("else exportsNote+"))
        assertTrue("the queued line does not say where it went", text.contains("else \" \"+exportsNote"))
    }
}
