package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class SpokenProgressTest {
 @Test fun timeText(){assertEquals("1 minute 1 second recorded",SpokenProgress.timeText(61));assertEquals("2 minutes 30 seconds recorded",SpokenProgress.timeText(150));assertEquals("0 minutes 0 seconds recorded",SpokenProgress.timeText(-5))}
 @Test fun nothingSpokenAtStart(){assertNull(SpokenProgress.dueBucket(-1,0));assertEquals(0L,SpokenProgress.startBucket(3))}
 @Test fun speaksOncePerInterval(){assertNull(SpokenProgress.dueBucket(0,29));assertEquals(1L,SpokenProgress.dueBucket(0,30));assertNull(SpokenProgress.dueBucket(1,59));assertEquals(2L,SpokenProgress.dueBucket(1,60))}
 @Test fun lateCheckSpeaksCurrentBucketOnce(){assertEquals(4L,SpokenProgress.dueBucket(1,125))}
 @Test fun pressingRecordPauseAndStopIsAnsweredAtOnce(){
  assertEquals("Recording started",SpokenProgress.stateNotice("idle","recording"))
  assertEquals("Recording paused",SpokenProgress.stateNotice("recording","paused"))
  assertEquals("Recording resumed",SpokenProgress.stateNotice("paused","recording"))
  assertEquals("Recording stopped. Saving it now.",SpokenProgress.stateNotice("recording","encoding"))
  assertEquals("Automatic capture is waiting for sound",SpokenProgress.stateNotice("recording","waiting"))
  assertNull(SpokenProgress.stateNotice("recording","recording"))
  assertNull(SpokenProgress.stateNotice("encoding","idle"))
 }
 @Test fun aSavedOrFailedRecordingIsSaidOnce(){
  assertNull(SpokenProgress.captureNoticeDue("Saved a", "Saved a"))
  assertEquals("Saved b",SpokenProgress.captureNoticeDue("Saved a","Saved b"))
  assertNull(SpokenProgress.captureNoticeDue("Saved a",null))
  assertEquals("Recording failed. The details are in the log.",SpokenProgress.captureNoticeDue(null,"Recording failed. The details are in the log."))
 }
 @Test fun startFailureUsesReason(){assertEquals("Recording could not start. Noise gate needs WAV. The details are in the log.",SpokenProgress.startFailure(IllegalStateException("Noise gate needs WAV.")))}
 @Test fun startFailureWithoutReason(){assertEquals("Recording could not start. No reason was reported. The details are in the log.",SpokenProgress.startFailure(RuntimeException()))}
 @Test fun startFailureTrimsLongReason(){val m=SpokenProgress.startFailure(RuntimeException("x".repeat(500)));assertTrue(m.length<260)}
 @Test fun rangeNoteOn(){assertEquals("Capture range on. Sound quieter than minus 60 decibels is skipped.",SpokenProgress.rangeNote(true,-60,0))}
 @Test fun rangeNoteWithUpperLimit(){assertEquals("Capture range on. Sound quieter than minus 60 decibels, and louder than minus 6 decibels is skipped.",SpokenProgress.rangeNote(true,-60,-6))}
 @Test fun rangeNoteOff(){assertEquals("Capture range off. All sound is recorded.",SpokenProgress.rangeNote(false,-60,0))}
}
