package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The primary capture window lists publication records and registry entries, and three other windows print a
 * count beside a plural noun. The publication step used to be read as its enum name ("PENDING"), and one entry
 * read as "1 entries", "1 filters" and "1 segments". */
class CaptureSpeechTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun thePublicationStepIsSaidInWords() {
        assertEquals("pending, nothing written yet", PrimaryPublicationJournal.spoken(PrimaryPublicationJournal.Phase.PENDING))
        assertEquals("created, not verified yet", PrimaryPublicationJournal.spoken(PrimaryPublicationJournal.Phase.CREATED))
        assertEquals("verified, not registered yet", PrimaryPublicationJournal.spoken(PrimaryPublicationJournal.Phase.VERIFIED))
        assertEquals("registered", PrimaryPublicationJournal.spoken(PrimaryPublicationJournal.Phase.REGISTERED))
        for (p in PrimaryPublicationJournal.Phase.values()) {
            assertFalse("A publication step must never be read as its enum name: " + p.name, PrimaryPublicationJournal.spoken(p).contains(p.name))
        }
        val control = source("ui/PrimaryCaptureControl.kt")
        assertFalse(control.contains("\${e.phase}"))
        assertTrue(control.contains("PrimaryPublicationJournal.spoken(e.phase)"))
        assertTrue(control.contains("counted(p.entries.size,\"capture\")"))
    }

    @Test
    fun theOtherCountsAreSingularWhenOne() {
        assertEquals("1 entry", counted(1, "entry", "entries"))
        assertEquals("2 entries", counted(2, "entry", "entries"))
        assertTrue(source("ui/CaptureHistoryControls.kt").contains("counted(entries.size,\"entry\",\"entries\")"))
        assertTrue(source("ui/OrderedFileEffectsDialog.kt").contains("counted(chain.items.size,\"filter\")"))
        assertTrue(source("ui/AudioEditListDialog.kt").contains("counted(saved.current.plan.segments.size,\"segment\")"))
        assertTrue(source("ui/AudioEditListDialog.kt").contains("counted(plan.segments.size,\"segment\")"))
    }
}
