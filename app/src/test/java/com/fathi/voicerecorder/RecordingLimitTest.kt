package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class RecordingLimitTest {
    @Test fun exactHoursAndFractionsConvertWithoutFloatOverflow() {
        assertEquals(3600000L,RecordingLimit.hours("1"))
        assertEquals(5400000L,RecordingLimit.hours("1.5"))
        assertEquals(900000L,RecordingLimit.hours(" 0.25 "))
    }
    @Test fun invalidOrSubmillisecondInputNeverStartsTimer() {
        for (value in listOf("", "0", "-1", "NaN", "Infinity", "one", "1.2.3", "1e100", "0.00000001"))
            assertNull(RecordingLimit.hours(value))
    }
    @Test fun exactBoundaryStopsAndFreeRecordingDoesNot() {
        assertFalse(RecordingLimit.reached(0,Long.MAX_VALUE))
        assertFalse(RecordingLimit.reached(100,99))
        assertTrue(RecordingLimit.reached(100,100));assertTrue(RecordingLimit.reached(100,101))
        assertEquals(listOf(5,10,15,20,30,40,50,60),RecordingLimit.minuteChoices)
    }
}
