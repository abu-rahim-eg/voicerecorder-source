package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class GoToTimeLiveTest {
 @Test fun changingTimeReturnsImmediateSeek(){val s=GoToTime.Session(1000,10000);assertEquals(2000L,s.change(2000));assertEquals(2000L,s.current)}
 @Test fun unchangedValueDoesNotSeek(){val s=GoToTime.Session(1000,10000);assertNull(s.change(1000))}
 @Test fun cancelRestoresOpeningOnce(){val s=GoToTime.Session(1000,10000);s.change(9000);assertEquals(1000L,s.cancel());assertNull(s.cancel())}
 @Test fun commitDoesNotRestoreOnDisposal(){val s=GoToTime.Session(1000,10000);s.change(9000);assertEquals(9000L,s.commit());assertNull(s.cancel())}
 @Test fun holdAndSliderValuesClamp(){val s=GoToTime.Session(1000,10000);assertEquals(10000L,s.change(Long.MAX_VALUE));assertEquals(0L,s.change(-1));assertEquals(1000L,s.cancel())}
 @Test fun resolvedSessionRefusesLaterSeek(){val s=GoToTime.Session(1000,10000);s.cancel();try{s.change(4000);fail()}catch(_:IllegalStateException){}}
}
