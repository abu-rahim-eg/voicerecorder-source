package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Several skipped files are one message with the count and every name, never one message per file. */
class MultiImportSummaryTest {
    @Test fun everythingCopiedIsOneShortLine() {
        assertEquals("Copied 3 of 3 files into the recordings folder.", MultiImportSummary.text(3, 3, emptyList()))
    }
    @Test fun oneSkippedFileIsNamedWithItsReason() {
        val text = MultiImportSummary.text(2, 3, listOf("take two.amr: this format is not supported"))
        assertTrue(text, text.contains("One file was not copied"))
        assertTrue(text, text.contains("take two.amr"))
        assertTrue(text, text.contains("not supported"))
    }
    @Test fun threeSkippedFilesAreOneMessageWithTheCountAndEveryName() {
        val text = MultiImportSummary.text(1, 4, listOf("a.wav: empty", "b.wav: unreadable", "c.wav: unsupported"))
        assertTrue(text, text.startsWith("Copied 1 of 4 files into the recordings folder."))
        assertTrue(text, text.contains("3 files were not copied"))
        listOf("a.wav", "b.wav", "c.wav").forEach { assertTrue(text, text.contains(it)) }
        assertEquals(0, text.split("files were not copied").size - 1)
    }
}
