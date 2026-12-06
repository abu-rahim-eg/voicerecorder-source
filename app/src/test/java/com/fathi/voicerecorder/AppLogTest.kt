package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLogTest {
    @Test fun errorsComeBackNewestFirstAndBounded() {
        val source = listOf(
            "2026-12-05 10:00:00  Started",
            "2026-12-05 10:00:01  ERROR: first failure",
            "2026-12-05 10:00:02  Settings category: Audio",
            "2026-12-05 10:00:03  ERROR: second failure"
        )
        assertEquals(listOf(source[3], source[1]), AppLog.errorsOf(source, 2))
        assertEquals(listOf(source[3]), AppLog.errorsOf(source, 1))
        assertEquals(2, AppLog.errorsOf(source, 500).size)
        assertTrue(AppLog.errorsOf(emptyList(), 5).isEmpty())
        assertTrue(AppLog.errorsOf(listOf("only an action"), 5).isEmpty())
    }
}
