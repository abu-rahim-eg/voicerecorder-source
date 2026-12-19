package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A failure is never only shown. A red line he cannot see is not a message: every failure state in the interface goes
 * through SpokenNotice, which is a live region and is announced when it changes. */
class SpokenFailureTest {
    private fun uiSources(): List<Pair<String, String>> {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder/ui"), File("app/src/main/java/com/fathi/voicerecorder/ui"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("ui sources not found")
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!.sortedBy { it.name }.map { it.name to it.readText() }
    }

    @Test
    fun noFailureIsRenderedAsPlainText() {
        val names = listOf("issue", "error", "failure", "problem", "destinationError", "refusal")
        val forms = listOf("{0}?.let{{Text(it)}}", "{0}?.let {{Text(it)}}", "{0}?.let {{ Text(it) }}", "{0}?.let{{ Text(it) }}")
        for ((file, text) in uiSources()) for (name in names) for (form in forms) {
            assertFalse("$file shows $name without speaking it", text.contains(form.format(name)))
        }
    }

    @Test
    fun theSharedNoticeSpeaksAndIsALiveRegion() {
        val notice = uiSources().toMap()["SpokenNotice.kt"] ?: error("SpokenNotice.kt missing")
        assertTrue("the notice must be announced", notice.contains("announceForAccessibility"))
        assertTrue("the notice must be a live region", notice.contains("liveRegion = LiveRegionMode.Polite"))
    }

    @Test
    fun aResultIsSpokenNotOnlyWritten() {
        val must = listOf(
            "EqPresetControl.kt" to "SpokenNotice(message)",
            "DraftRecoveryDialog.kt" to "SpokenNotice(message)",
            "CaptureRangeCalibration.kt" to "SpokenNotice(message)",
            "EnhancementDialog.kt" to "SpokenNotice(message)",
            "ModelsDialog.kt" to "SpokenNotice(results["
        )
        val all = uiSources().toMap()
        for ((file, phrase) in must) {
            val text = all[file] ?: error("$file missing")
            assertTrue("$file shows its result without speaking it", text.contains(phrase))
        }
    }

    @Test
    fun noClassNameOrErrorCodeReachesHim() {
        for ((file, text) in uiSources()) {
            assertFalse("$file speaks a Java class name", text.contains("javaClass.simpleName"))
            assertFalse("$file reads out a player error code", text.contains("+error.errorCodeName") || text.contains("+ error.errorCodeName"))
        }
    }

    @Test
    fun thePlayerNeverSpeaksAMachineCode() {
        val player = uiSources().toMap()["FilePreviewPlayer.kt"] ?: error("FilePreviewPlayer.kt missing")
        assertFalse("a machine error code reached him", player.contains("error=\"Source playback failed: \""))
        assertTrue("the player's refusal must be spoken", player.contains("SpokenNotice(error)"))
    }
}
