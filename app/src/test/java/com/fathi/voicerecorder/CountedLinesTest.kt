package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Counts are spoken as sentences, so one is never read as "1 files". These lines printed a bare number and a
 * plural noun: the batch window, the landmark split, the multi-file import, pasting settings and the track summary. */
class CountedLinesTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun theBatchWindowCountsFilesAndFilters() {
        val text = source("ui/AudioBatchDialog.kt")
        assertFalse(text.contains("\"Selected: \"+selected.size"))
        assertTrue(text.contains("counted(selected.size,\"file\")"))
        assertTrue(text.contains("counted(chain.items.size,\"filter\")"))
    }

    @Test
    fun theLandmarkSplitCountsFiles() {
        val text = source("ui/LandmarkPanel.kt")
        assertFalse(text.contains("\"Wrote \"+r.size+\" numbered files"))
        assertTrue(text.contains("counted(r.size,\"numbered file\")"))
    }

    @Test
    fun theOtherCountLinesUseTheCounter() {
        assertTrue(source("ui/MultiImportDialog.kt").contains("counted(uris.size,\"file\")"))
        assertTrue(source("ui/TrackPanelDialog.kt").contains("counted(otherSelectedTracks.size,\"track\")"))
        assertTrue(source("TrackPanel.kt").contains("counted(duckTrig,\"rule\")"))
        assertTrue(source("TrackPanel.kt").contains("counted(duckTarget,\"rule\")"))
    }

    @Test
    fun theCounterSaysOneAsSingular() {
        assertTrue(counted(1, "file") == "1 file")
        assertTrue(counted(0, "file") == "0 files")
        assertTrue(counted(1, "numbered file") == "1 numbered file")
        assertTrue(counted(3, "numbered file") == "3 numbered files")
    }
}
