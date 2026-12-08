package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The clip description is read out for every clip in the timeline pages, and the page header counts tracks.
 * The fade curve printed its enum name ("equal_power"), the header said "1 tracks", and the balance was printed
 * as a raw decimal ("Balance -0.35"). */
class TimelineSpeechTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun theFadeCurveInTheClipDescriptionIsSaidInWords() {
        assertEquals("equal power", ClipFades.spoken(ClipFades.Curve.EQUAL_POWER))
        assertEquals("linear", ClipFades.spoken(ClipFades.Curve.LINEAR))
        val moves = source("ClipMoves.kt")
        assertFalse(moves.contains("c.fadeCurve.name"))
        assertTrue(moves.contains("ClipFades.spoken(c.fadeCurve)"))
    }

    @Test
    fun thePageHeaderCountsAndTheBalanceIsWords() {
        val timeline = source("MultitrackTimeline.kt")
        assertFalse(timeline.contains("\${project.tracks.size} tracks"))
        assertTrue(timeline.contains("counted(project.tracks.size,\"track\")"))
        assertTrue(timeline.contains("clipCount(clips.size)"))
        assertFalse(timeline.contains("Balance \${track.pan}"))
        assertTrue(timeline.contains("BalanceAudio.describe("))
        assertEquals("center", BalanceAudio.describe(0))
        assertEquals("35 percent left", BalanceAudio.describe(-35))
        assertEquals("12 percent right", BalanceAudio.describe(12))
    }
}
