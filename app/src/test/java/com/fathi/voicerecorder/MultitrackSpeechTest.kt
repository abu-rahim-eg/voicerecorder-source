package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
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

    @Test
    fun aSourceStatusIsSaidInWords() {
        assertEquals("ready", MultitrackSources.spoken(MultitrackSources.Status.READY))
        assertEquals("not yet verified", MultitrackSources.spoken(MultitrackSources.Status.UNPINNED))
        assertEquals("missing", MultitrackSources.spoken(MultitrackSources.Status.MISSING))
        assertEquals("changed since it was added", MultitrackSources.spoken(MultitrackSources.Status.CHANGED))
        assertEquals("different rate, channels or length", MultitrackSources.spoken(MultitrackSources.Status.FORMAT_MISMATCH))
        assertEquals("cannot be opened", MultitrackSources.spoken(MultitrackSources.Status.UNAVAILABLE))
        for (status in MultitrackSources.Status.values()) {
            assertFalse("A status must never be read as its enum name: " + status.name, MultitrackSources.spoken(status).contains("_"))
        }
        val dialog = source("ui/MultitrackDialog.kt")
        assertTrue(dialog.contains("MultitrackSources.spoken(item.status)"))
        assertFalse(dialog.contains("item.status.name"))
    }

    @Test
    fun aFadeCurveIsSaidInWords() {
        assertEquals("linear", ClipFades.spoken(ClipFades.Curve.LINEAR))
        assertEquals("equal power", ClipFades.spoken(ClipFades.Curve.EQUAL_POWER))
        val dialog = source("ui/MultitrackDialog.kt")
        assertTrue(dialog.contains("ClipFades.spoken("))
        assertFalse(dialog.contains("curve.name.lowercase()"))
        assertFalse(dialog.contains("fadeCurve.name"))
    }
    @Test
    fun theRippleChoiceIsSaidInWordsNotAsItsEnumName() {
        assertEquals("off, nothing else moves", MultitrackEdits.spoken(MultitrackEdits.Ripple.OFF))
        assertEquals("this track only", MultitrackEdits.spoken(MultitrackEdits.Ripple.TRACK))
        assertEquals("every track", MultitrackEdits.spoken(MultitrackEdits.Ripple.ALL))
        for (ripple in MultitrackEdits.Ripple.values()) {
            assertFalse("A ripple must never be read as its enum name: " + ripple.name, MultitrackEdits.spoken(ripple).contains(ripple.name))
        }
        val bar = source("ui/TimelineMovementBar.kt")
        assertFalse(bar.contains("ripple.name"))
        assertTrue(bar.contains("MultitrackEdits.spoken(ripple)"))
        val dialog = source("ui/MultitrackDialog.kt")
        assertFalse(dialog.contains("ripple.name"))
        assertFalse(dialog.contains("movementRipple.name"))
        assertTrue(dialog.contains("MultitrackEdits.spoken(movementRipple)"))
    }

    @Test
    fun theSelectionLineCountsOneAsSingular() {
        assertEquals("1 track", counted(1, "track"))
        assertEquals("2 tracks", counted(2, "track"))
        assertEquals("1 clip", clipCount(1))
        assertEquals("0 clips", clipCount(0))
        val bar = source("ui/TimelineMovementBar.kt")
        assertFalse("The selection line must not print a bare count and a plural noun", bar.contains("\${selection.tracks.size} tracks"))
        assertTrue(bar.contains("counted(selection.tracks.size,\"track\")"))
        assertTrue(bar.contains("clipCount(selection.clips.size)"))
    }
}
