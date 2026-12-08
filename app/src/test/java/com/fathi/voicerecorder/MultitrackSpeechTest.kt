package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The project window is the only place these edits happen, and for a blind user the spoken line after an
 * edit is the whole confirmation. A removal used to say nothing at all when it removed a track, because only
 * the clip path spoke. This check fails if that comes back. */
class MultitrackSpeechTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun removingATrackIsSpokenToo() {
        val text = source("ui/MultitrackDialog.kt")
        assertTrue(text.contains("Track removed from this project. Original audio and its permission are unchanged. Undo is available."))
        assertFalse(text.contains("if(kind!=\"track\")accessibilityView.announceForAccessibility"))
    }
}
