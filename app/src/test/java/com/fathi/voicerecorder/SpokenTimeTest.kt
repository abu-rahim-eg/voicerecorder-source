package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTimeTest {
    @Test fun speaksWholeMillisecondsAndNeverWholeSeconds() {
        assertEquals("1000 milliseconds", SpokenTime.milliseconds(48000L, 48000))
        assertEquals("1 millisecond", SpokenTime.milliseconds(48L, 48000))
        assertEquals("0 milliseconds", SpokenTime.milliseconds(0L, 48000))
        assertEquals("2999 milliseconds", SpokenTime.milliseconds(143952L, 48000))
        assertEquals("minus 1 millisecond", SpokenTime.milliseconds(-48L, 48000))
        assertEquals("10 milliseconds", SpokenTime.milliseconds(10L))
        assertEquals("1 millisecond", SpokenTime.milliseconds(1L))
        assertEquals("minus 250 milliseconds", SpokenTime.milliseconds(-250L))
    }

    @Test fun positionsReadInWholeMillisecondsAndNeverTruncate() {
        assertEquals("0 milliseconds", SpokenTime.position(0L, 48000))
        assertEquals("500 milliseconds", SpokenTime.position(24000L, 48000))
        assertEquals("2 seconds 999 milliseconds", SpokenTime.position(143952L, 48000))
        assertEquals("1 minute 1 second", SpokenTime.position(61000L, 1000))
        assertEquals("1 hour 1 minute 1 second", SpokenTime.position(3661000L, 1000))
        assertEquals("2 hours 0 minutes 5 seconds", SpokenTime.position(7205000L, 1000))
        assertEquals("3 minutes 20 seconds", SpokenTime.position(200000L, 1000))
        assertEquals("12 minutes 500 milliseconds", SpokenTime.position(720500L, 1000))
    }
}
