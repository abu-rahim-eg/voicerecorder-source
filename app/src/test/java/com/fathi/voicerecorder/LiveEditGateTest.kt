package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class LiveEditGateTest {
 private val src=MultitrackProject.Source("s","/a.wav",10000,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private fun p(muted:Boolean=false,pos:Long=0)=MultitrackProject("L",48000,listOf(src),listOf(MultitrackProject.Track("t","V",listOf(MultitrackProject.Clip("c","s",0,5000,pos)),muted=muted)),0.0)
 private fun gate(auto:Boolean=true,live:Boolean=false)=LiveEditGate(48000,1,5,auto,live)
 @Test fun classifies(){
  assertEquals(LiveEditGate.Kind.NONE,LiveEditGate.classify(p(),p()))
  assertEquals(LiveEditGate.Kind.LIVE,LiveEditGate.classify(p(),p(muted=true)))
  assertEquals(LiveEditGate.Kind.EDIT,LiveEditGate.classify(p(),p(pos=10)))
 }
 @Test fun editPausesThenResumesBackedUpOnce(){
  val g=gate()
  assertEquals(LiveEditGate.Action.Pause("Paused for editing"),g.onChange(LiveEditGate.Kind.EDIT,0,true,48000L*10))
  assertNull(g.onChange(LiveEditGate.Kind.EDIT,2000,false,0))
  assertNull(g.poll(6999))
  assertEquals(LiveEditGate.Action.Resume(48000L*9,"Resuming"),g.poll(7000))
  assertNull(g.poll(9000))
 }
 @Test fun backupClampsAtZero(){
  val g=gate();g.onChange(LiveEditGate.Kind.EDIT,0,true,100)
  assertEquals(0L,(g.poll(5000) as LiveEditGate.Action.Resume).frame)
 }
 @Test fun liveChangeDoesNotPauseByDefaultButCanBeAsked(){
  assertNull(gate().onChange(LiveEditGate.Kind.LIVE,0,true,100))
  assertNotNull(gate(live=true).onChange(LiveEditGate.Kind.LIVE,0,true,100))
 }
 @Test fun notPlayingNeverResumes(){
  val g=gate();assertNull(g.onChange(LiveEditGate.Kind.EDIT,0,false,100));assertNull(g.poll(99999))
 }
 @Test fun userTransportCancelsResume(){
  val g=gate();g.onChange(LiveEditGate.Kind.EDIT,0,true,100);g.userTransport();assertNull(g.poll(99999))
 }
 @Test fun autoResumeOffPausesButNeverResumes(){
  val g=gate(auto=false);assertNotNull(g.onChange(LiveEditGate.Kind.EDIT,0,true,100));assertNull(g.poll(99999))
 }
}
