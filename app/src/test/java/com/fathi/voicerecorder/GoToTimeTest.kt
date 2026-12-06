package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class GoToTimeTest {
 @Test fun formatsAlwaysHaveHoursAndUnboundedHourDigits(){assertEquals("00:00:05",GoToTime.format(5000));assertEquals("01:02:03",GoToTime.format(3723000));assertEquals("100:00:00",GoToTime.format(360000000))}
 @Test fun carryBorrowAndClampUseTotalTime(){assertEquals(60000L,GoToTime.shift(59000,100000,GoToTime.Unit.SECONDS,true));assertEquals(59000L,GoToTime.shift(60000,100000,GoToTime.Unit.SECONDS,false));assertEquals(0L,GoToTime.shift(100,100000,GoToTime.Unit.HOURS,false));assertEquals(100000L,GoToTime.shift(100,100000,GoToTime.Unit.HOURS,true))}
 @Test fun radioUnitReadoutUsesTwoDigits(){assertEquals("00",GoToTime.value(5000,GoToTime.Unit.HOURS));assertEquals("05",GoToTime.value(5000,GoToTime.Unit.SECONDS));assertEquals("100",GoToTime.value(360000000,GoToTime.Unit.HOURS))}
 @Test fun extremeShiftDoesNotOverflow(){assertEquals(Long.MAX_VALUE,GoToTime.shift(Long.MAX_VALUE-100,Long.MAX_VALUE,GoToTime.Unit.HOURS,true));assertEquals(0L,GoToTime.shift(-1,100,GoToTime.Unit.SECONDS,false))}
}
