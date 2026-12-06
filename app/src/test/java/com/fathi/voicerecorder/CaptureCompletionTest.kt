package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class CaptureCompletionTest {
 @Test fun cleanupOrderIsStableAndEachStepRunsOnce(){
  val seen=mutableListOf<Int>()
  CaptureCompletion.finish({seen+=1},{seen+=2},{seen+=3},{seen+=4},{seen+=5}){_,_->fail()}
  assertEquals(listOf(1,2,3,4,5),seen)
 }
 @Test fun eachFailureStillRunsAllIndependentSteps(){
  for(failed in 1..5){
   val seen=mutableListOf<Int>();val errors=mutableListOf<Throwable>();val problem=IllegalStateException("failure")
   fun step(n:Int){seen+=n;if(n==failed)throw problem}
   CaptureCompletion.finish({step(1)},{step(2)},{step(3)},{step(4)},{step(5)}){_,error->errors+=error}
   assertEquals(listOf(1,2,3,4,5),seen);assertSame(problem,errors.single())
  }
 }
 @Test fun diagnosticFailureCannotSkipFinalStateAndForeground(){
  val seen=mutableListOf<Int>()
  fun step(n:Int){seen+=n;throw IllegalStateException("failure")}
  CaptureCompletion.finish({step(1)},{step(2)},{step(3)},{step(4)},{step(5)}){_,_->throw IllegalStateException("log failed")}
  assertEquals(listOf(1,2,3,4,5),seen)
 }
 @Test fun sessionReleasesEvenWhenPowerAndCompletionLogFail(){
  val session=RecordingSession{0L};session.start();session.finish();var left=false;var reset=false
  CaptureCompletion.finish({error("release")},{reset=true},{session.complete()},{error("log")},{left=true}){_,_->}
  assertTrue(reset);assertTrue(left);assertEquals(RecordingSession.State.IDLE,session.state)
 }
}
