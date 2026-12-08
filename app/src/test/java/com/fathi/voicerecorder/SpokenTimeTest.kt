package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Test

/** His rule: the place after seconds is hundredths, 0 to 99, ten milliseconds a step, and a hundred of them make
 * one second. Nothing here reads 999 milliseconds or a decimal point. */
class SpokenTimeTest {
    @Test fun aLengthIsSpokenInSecondsAndHundredths() {
        assertEquals("1 second", SpokenTime.milliseconds(48000L, 48000))
        assertEquals("less than one hundredth", SpokenTime.milliseconds(48L, 48000))
        assertEquals("0 hundredths", SpokenTime.milliseconds(0L, 48000))
        assertEquals("2 seconds 99 hundredths", SpokenTime.milliseconds(143952L, 48000))
        assertEquals("minus less than one hundredth", SpokenTime.milliseconds(-48L, 48000))
        assertEquals("1 hundredth", SpokenTime.milliseconds(10L))
        assertEquals("less than one hundredth", SpokenTime.milliseconds(1L))
        assertEquals("minus 25 hundredths", SpokenTime.milliseconds(-250L))
    }

    @Test fun aPositionRoundsDownAndNeverReadsMilliseconds() {
        assertEquals("0 hundredths", SpokenTime.position(0L, 48000))
        assertEquals("50 hundredths", SpokenTime.position(24000L, 48000))
        assertEquals("2 seconds 99 hundredths", SpokenTime.position(143952L, 48000))
        assertEquals("1 minute 1 second", SpokenTime.position(61000L, 1000))
        assertEquals("1 hour 1 minute 1 second", SpokenTime.position(3661000L, 1000))
        assertEquals("2 hours 0 minutes 5 seconds", SpokenTime.position(7205000L, 1000))
        assertEquals("3 minutes 20 seconds", SpokenTime.position(200000L, 1000))
        assertEquals("12 minutes 0 seconds 50 hundredths", SpokenTime.position(720500L, 1000))
    }

    @Test fun aMovementRoundsToTheNearestHundredth() {
        assertEquals("2 hundredths", SpokenTime.count(20L))
        assertEquals("1 hundredth", SpokenTime.count(10L))
        assertEquals("less than one hundredth", SpokenTime.count(4L))
        assertEquals("1 second", SpokenTime.count(1000L))
        assertEquals("3 seconds", SpokenTime.count(2999L))
        assertEquals("minus 25 hundredths", SpokenTime.count(-250L))
    }

    @Test fun thePlaceCarriesAtOneHundred() {
        assertEquals(100, ClockFields.CARRY)
        val below = SpokenTime.positionFromMilliseconds(999L)
        val above = SpokenTime.positionFromMilliseconds(1000L)
        assertEquals("99 hundredths", below)
        assertEquals("1 second", above)
    }

    @Test fun aLengthSaysOffAtZeroAndNeverReadsAThousandMilliseconds() {
        assertEquals("off", SpokenTime.length(0L))
        assertEquals("less than one hundredth", SpokenTime.length(9L))
        assertEquals("1 hundredth", SpokenTime.length(10L))
        assertEquals("6 hundredths", SpokenTime.length(60L))
        assertEquals("99 hundredths", SpokenTime.length(990L))
        assertEquals("1 second", SpokenTime.length(1000L))
        assertEquals("1 second 20 hundredths", SpokenTime.length(1020L))
        assertEquals("2 seconds", SpokenTime.length(2000L))
    }
}
