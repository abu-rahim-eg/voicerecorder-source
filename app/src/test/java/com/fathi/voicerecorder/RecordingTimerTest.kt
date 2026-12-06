package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class RecordingTimerTest {
 @Test fun basisIsExplicitAndPausesHaveDifferentMeaning() {
  val active=RecordingTimer(300000,RecordingTimer.Basis.ACTIVE)
  val wall=RecordingTimer(300000,RecordingTimer.Basis.WALL)
  assertFalse(active.reached(200000,310000));assertTrue(wall.reached(200000,310000))
  assertEquals(100000L,active.remaining(200000,310000));assertEquals(0L,wall.remaining(200000,310000))
 }
 @Test fun exactDeadlineAndNoNegativeRemaining() {
  for(basis in RecordingTimer.Basis.values()) {
   val timer=RecordingTimer(1000,basis)
   assertFalse(timer.reached(999,999));assertTrue(timer.reached(1000,1000));assertEquals(0L,timer.remaining(Long.MAX_VALUE,Long.MAX_VALUE));assertEquals(1000L,timer.remaining(-1,-1))
  }
 }
 @Test fun sessionPauseResumeMatchesActiveClockButNotWallClock() {
  var now=0L;val session=RecordingSession { now };session.start();now=1000;session.togglePause();now=5000
  val timer=RecordingTimer(2000,RecordingTimer.Basis.ACTIVE)
  assertEquals(1000L,timer.remaining(session.elapsedMs(),now));session.togglePause();now=5999;assertFalse(timer.reached(session.elapsedMs(),now));now=6000;assertTrue(timer.reached(session.elapsedMs(),now))
 }
 @Test(expected=IllegalArgumentException::class) fun zeroCannotEnableTimer() { RecordingTimer(0,RecordingTimer.Basis.ACTIVE) }
}
