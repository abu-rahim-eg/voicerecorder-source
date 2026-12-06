package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class CaptureStartupTest {
 @Test fun successfulHandoffDoesNotRollBack(){var rolled=false;var started=false;CaptureStartup.run({started=true},{rolled=true});assertTrue(started);assertFalse(rolled)}
 @Test fun setupFailureResetsClaimedSessionAndUiState(){
  val session=RecordingSession{0L};assertTrue(session.start());var recording=true;var foreground=true;val original=java.io.IOException("notification failed")
  try{CaptureStartup.run({throw original},{ResourceCleanup.all({recording=false},{session.complete()},{foreground=false})});fail()}catch(e:java.io.IOException){assertSame(original,e)}
  assertFalse(recording);assertFalse(foreground);assertEquals(RecordingSession.State.IDLE,session.state);assertTrue(session.start())
 }
 @Test fun cleanupFailureCannotReplaceSetupFailureOrSkipOtherCleanup(){
  val original=OutOfMemoryError("thread allocation");val cleanup=IllegalStateException("timer interruption");var stateReset=false;var foregroundLeft=false
  try{CaptureStartup.run({throw original},{ResourceCleanup.all({throw cleanup},{stateReset=true},{foregroundLeft=true})});fail()}catch(e:OutOfMemoryError){assertSame(original,e);assertEquals(listOf(cleanup),e.suppressed.toList())}
  assertTrue(stateReset);assertTrue(foregroundLeft)
 }
 @Test fun throwableDuringWorkerLaunchStillRollsBackExactlyOnce(){
  var cleanups=0;val original=AssertionError("worker failed to launch")
  try{CaptureStartup.run({throw original},{cleanups++});fail()}catch(e:AssertionError){assertSame(original,e)}
  assertEquals(1,cleanups)
 }
}
