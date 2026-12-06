package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class CaptureDestructionTest {
 @Test fun everyStageRunsEvenWhenTimerOrPowerOrDiagnosticsFail(){
  for(failed in 1..4){
   val seen=mutableListOf<Int>();var reports=0
   fun step(n:Int){seen+=n;if(n==failed)error("failure")}
   CaptureDestruction.finish({step(1)},{step(2)},{step(3)},{step(4)}){_,_->reports++;error("diagnostic failed")}
   assertEquals(listOf(1,2,3,4),seen);assertEquals(1,reports)
  }
 }
 @Test fun destructionFinishesButDoesNotPrematurelyCompleteWorkerSession(){
  val session=RecordingSession{0L};assertTrue(session.start());var destroyed=false
  CaptureDestruction.finish({error("timer failed")},{session.finish()},{error("power failed")},{destroyed=true}){_,_->}
  assertTrue(destroyed);assertEquals(RecordingSession.State.FINISHING,session.state);assertFalse(session.start())
  session.complete();assertTrue(session.start())
 }
 @Test fun powerShutdownFailureDoesNotSkipWakeLockRelease(){
  var released=false;val original=SecurityException("executor shutdown")
  try{ResourceCleanup.all({throw original},{released=true});fail()}catch(e:SecurityException){assertSame(original,e)}
  assertTrue(released)
 }
}
