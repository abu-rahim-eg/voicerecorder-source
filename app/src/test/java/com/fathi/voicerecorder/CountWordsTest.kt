package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Counts spoken to the user used to say "1 clips copied", "1 filters left", "1 controls". A screen reader
 * reads that as a mistake, and on the track and clip commands it is the only confirmation the user gets.
 * The unit checks pin the words; the source checks fail if a call site goes back to gluing a number to a
 * plural. */
class CountWordsTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun aCountOfOneTakesTheSingularNoun() {
        assertEquals("1 clip", clipCount(1))
        assertEquals("2 clips", clipCount(2))
        assertEquals("0 clips", clipCount(0))
        assertEquals("1 filter", filterCount(1))
        assertEquals("3 filters", filterCount(3))
        assertEquals("1 control", counted(1, "control"))
        assertEquals("2 controls", counted(2, "control"))
        assertEquals("1 box", counted(1, "box", "boxes"))
    }

    @Test
    fun theTrackAndClipCommandsSayTheirCountsInWords() {
        val text = source("ui/MultitrackDialog.kt")
        assertTrue(text.contains("say(clipCount(n)+\" copied\")"))
        assertTrue(text.contains("say(clipCount(n)+\" pasted at the cursor\")"))
        assertTrue(text.contains("say(clipCount(s.clips.size)+\" selected\")"))
        assertTrue(text.contains("Text(clipCount(pendingUris.size)+\" picked\")"))
        assertTrue(text.contains("clipCount(uris.size)+\" added in place"))
        assertFalse(text.contains("\" clips copied\""))
        assertFalse(text.contains("\" clips picked\""))
        assertFalse(text.contains("\" clips selected\""))
    }

    @Test
    fun theFilterAndControlCountsSayTheirCountsInWords() {
        val editor = source("ui/OrderedEffectsEditor.kt")
        assertFalse(editor.contains("+chain.items.size+\" filters\""))
        assertTrue(editor.contains("filterCount(chain.items.size)"))
        val templates = source("ui/FilterTemplatesDialog.kt")
        assertFalse(templates.contains("+\" filters\""))
        assertTrue(templates.contains("filterCount("))
        val deesser = source("ui/DeesserControls.kt")
        assertTrue(deesser.contains("counted(items.size,\"control\")"))
        val split = source("ClipEditing.kt")
        assertTrue(split.contains("clipCount(r.split)"))
    }

    @Test
    fun theTrackAndSplitCountsSayTheirCountsInWords() {
        val multitrack = source("ui/MultitrackDialog.kt")
        assertTrue(multitrack.contains("counted(g.trackIds.size,\"track\")"))
        assertTrue(multitrack.contains("counted(loaded.tracks.size,\"track\")"))
        assertFalse(multitrack.contains("trackIds.size+\" tracks\""))
        val split = source("ui/PauseSplitDialog.kt")
        assertTrue(split.contains("counted(r.pieceIds.size,\"piece\")"))
        assertTrue(split.contains("counted(report.files.size,\"file\")"))
        assertTrue(split.contains("counted(pieceIds.size,\"piece\")"))
    }
}
