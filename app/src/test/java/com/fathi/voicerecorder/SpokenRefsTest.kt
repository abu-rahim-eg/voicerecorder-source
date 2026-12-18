package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A clip is named by where it is, not by its internal id. He hears "clip 2 on track 1"; "c1a2b3" never reaches
 * him. The order is left to right on the timeline, so the same project always gives the same numbers. */
class SpokenRefsTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    private fun clip(id: String, position: Long) =
        MultitrackProject.Clip(id = id, sourceId = "s", sourceStart = 0L, frames = 1000L, position = position)

    @Test
    fun aClipIsNamedByItsPlaceOnTheTrack() {
        val track = MultitrackProject.Track(id = "t1", name = "Track one", clips = listOf(clip("zzz", 5000L), clip("aaa", 0L), clip("mmm", 2000L)))
        assertEquals("clip 1", SpokenRefs.clipOn(track, "aaa"))
        assertEquals("clip 2", SpokenRefs.clipOn(track, "mmm"))
        assertEquals("clip 3", SpokenRefs.clipOn(track, "zzz"))
    }

    @Test
    fun aClipThatIsGoneSaysSoInsteadOfAnId() {
        val track = MultitrackProject.Track(id = "t1", name = "Track one", clips = listOf(clip("aaa", 0L)))
        assertEquals("clip 2", SpokenRefs.clipOn(track, "not-there"))
    }

    @Test
    fun aRegionIsNamedByItsPlace() {
        assertEquals("region 1", SpokenRefs.region(0))
        assertEquals("region 4", SpokenRefs.region(3))
    }

    @Test
    fun noWindowReadsAClipIdOut() {
        val dialog = source("ui/MultitrackDialog.kt")
        assertFalse(dialog.contains("\"Clip panel: \"+clip.id"))
        assertFalse(dialog.contains("\"Edit clip edges: \"+clip.id"))
        assertFalse(dialog.contains("\"Remove clip decisions: \"+clip.id"))
        assertTrue(dialog.contains("SpokenRefs.clipOn(track,clip.id)"))
        assertFalse(source("ui/ClipPanelDialog.kt").contains("\"Clip panel: \" + clipId"))
        assertTrue(source("ui/ClipPanelDialog.kt").contains("SpokenRefs.clip(project, clipId)"))
        assertFalse(source("ui/ClipEdgesDialog.kt").contains("\"Clip \" + clipId"))
        assertFalse(source("ui/SelectedTargetCommands.kt").contains("\"Clip: \"+c.id"))
        assertFalse(source("MultitrackTimeline.kt").contains("\${clip.id}"))
        // The same rule for every other place that says a clip out loud, added on 18 December after the review found them.
        assertFalse(source("ClipJoints.kt").contains("+c.id+"))
        assertFalse(source("ClipJoints.kt").contains("+a.id+"))
        assertFalse(source("ClipJoints.kt").contains("+b.id+"))
        assertTrue(source("ClipJoints.kt").contains("SpokenRefs.clip"))
        assertFalse(source("ClipMoves.kt").contains("\"Clip \"+clipId"))
        assertTrue(source("ClipMoves.kt").contains("SpokenRefs.clip(p,clipId)"))
        assertFalse(source("MultitrackStatus.kt").contains("\"Clip \"+c.id"))
        assertFalse(source("ClipDetails.kt").contains("\"Clip: \"+c.id"))
        assertFalse(source("ui/ClipEdgesDialog.kt").contains("clip \$clipId"))
        assertTrue(source("ui/ClipEdgesDialog.kt").contains("SpokenRefs.clip(project, clipId)"))
    }
}
