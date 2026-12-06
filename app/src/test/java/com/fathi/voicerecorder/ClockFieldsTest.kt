package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class ClockFieldsTest {
    @Test fun theCarryIsOneHundredAndThePlaceRunsToNinetyNine() {
        assertEquals(100, ClockFields.CARRY)
        assertEquals(ClockFields.Result.Ok(1000L), ClockFields.parse("0", "0", "0", "99").let { ClockFields.parse("0", "0", "1", "0") })
        assertEquals(ClockFields.Result.Ok(990L), ClockFields.parse("0", "0", "0", "99"))
        assertTrue(ClockFields.parse("0", "0", "0", "100") is ClockFields.Result.Refused)
    }

    @Test fun aTenthOfASecondIsTenInThePlaceNotADecimal() {
        assertEquals(ClockFields.Result.Ok(100L), ClockFields.parse("", "", "", "10"))
        assertEquals(ClockFields.Parts(0, 0, 0, 10), ClockFields.fromMilliseconds(100L))
        assertEquals(ClockFields.Parts(1, 2, 3, 30), ClockFields.fromMilliseconds(3_723_300L))
    }

    @Test fun roundTripAndRoundingDown() {
        for (ms in listOf(0L, 10L, 990L, 1000L, 61_230L, 3_723_300L)) {
            assertEquals(ms, ClockFields.toMilliseconds(ClockFields.fromMilliseconds(ms)))
        }
        // 1239 milliseconds shows as 1 second and 23 steps: never later than the real time.
        assertEquals(ClockFields.Parts(0, 0, 1, 23), ClockFields.fromMilliseconds(1239L))
    }

    @Test fun spokenFormNamesEveryPart() {
        assertEquals("1 hour, 2 minutes, 3 seconds, 30 hundredths", ClockFields.speak(3_723_300L))
        assertEquals("0 hours, 0 minutes, 0 seconds, 0 hundredths", ClockFields.speak(0L))
        assertEquals("0 hours, 0 minutes, 1 second, 1 hundredths", ClockFields.speak(1010L))
    }

    @Test fun badPartsAreRefusedNeverClamped() {
        assertTrue(ClockFields.parse("0", "60", "0", "0") is ClockFields.Result.Refused)
        assertTrue(ClockFields.parse("0", "0", "60", "0") is ClockFields.Result.Refused)
        assertTrue(ClockFields.parse("0", "0", "0", "-1") is ClockFields.Result.Refused)
        assertTrue(ClockFields.parse("0", "0", "0", "1.5") is ClockFields.Result.Refused)
        assertTrue(ClockFields.parse("x", "0", "0", "0") is ClockFields.Result.Refused)
        val r = ClockFields.parse("0", "0", "0", "100") as ClockFields.Result.Refused
        assertTrue(r.sentence, r.sentence.contains("0 to 99") && r.sentence.contains("100 is one second"))
    }

    @Test fun startAndEndAreChecked() {
        assertNull(ClockFields.checkStart(1000L, 5000L, 9000L))
        assertNotNull(ClockFields.checkStart(5000L, 5000L, 9000L))
        assertNull(ClockFields.checkEnd(5000L, 1000L, 9000L))
        assertNotNull(ClockFields.checkEnd(1000L, 1000L, 9000L))
        assertNotNull(ClockFields.checkEnd(9010L, 1000L, 9000L))
        assertEquals(4000L, ClockFields.inside(9000L, 1000L, 4000L)); assertEquals(1000L, ClockFields.inside(0L, 1000L, 4000L))
    }
    @Test fun fourPartsAreTypedWithSpacesCommasOrColons() {
        assertEquals(ClockFields.Result.Ok(63_300L), ClockFields.parseTyped("0 1 3 30"))
        assertEquals(ClockFields.Result.Ok(63_300L), ClockFields.parseTyped("0:1:3:30"))
        assertEquals(ClockFields.Result.Ok(63_300L), ClockFields.parseTyped(" 0, 1, 3, 30 "))
        assertNull(ClockFields.parseTyped("1 2"))
        assertNull(ClockFields.parseTyped(""))
        assertTrue(ClockFields.parseTyped("0 0 0 100") is ClockFields.Result.Refused)
    }
    @Test fun theWrittenFormIsHoursDotMinutesCommaSecondsCommaHundredths() {
        // His own example: one hour thirty minutes fifteen seconds fifty hundredths.
        assertEquals("01.30,15,50", ClockFields.written(5_415_500L))
        assertEquals(ClockFields.Result.Ok(5_415_500L), ClockFields.parseTyped("01.30,15,50"))
        assertEquals("01.02,03,04", ClockFields.written("1", "2", "3", "4"))
        assertEquals("00.00,00,00", ClockFields.written(0L))
        for (ms in listOf(0L, 100L, 990L, 63_300L, 5_415_500L)) {
            assertEquals(ClockFields.Result.Ok(ms), ClockFields.parseTyped(ClockFields.written(ms)))
        }
    }
}
