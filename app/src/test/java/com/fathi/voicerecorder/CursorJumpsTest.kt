package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class CursorJumpsTest {
 private fun clip(id:String,frames:Long,pos:Long)=MultitrackProject.Clip(id,"s1",0,frames,pos)
 /** Voice: a 0..1s, b 2..3s. Music: m 2..4s. */
 private fun base():MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a",8000,0),clip("b",8000,16000)))
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m",16000,16000)))
  return MultitrackProject("p",8000,listOf(MultitrackProject.Source("s1","/s.wav",100000,8000,1)),listOf(v,m))
 }
 private val none=MultitrackEdits.Selection()
 @Test fun parseAcceptsSecondsAndMilliseconds(){
  val p=base();assertEquals(12000L,CursorJumps.parse("1.5",p));assertEquals(2000L,CursorJumps.parse("250ms",p));assertEquals(8000L*62,CursorJumps.parse("1:02",p))
 }
 @Test fun parseRefusesEmptyAndGarbage(){
  assertThrows(IllegalArgumentException::class.java){CursorJumps.parse("  ",base())}
  assertThrows(IllegalArgumentException::class.java){CursorJumps.parse("abc",base())}
 }
 @Test fun goToSpeaksClipsUnderCursorAndClampsAtEnd(){
  val p=base();val j=CursorJumps.goTo(p,17000);assertEquals(17000L,j.frame)
  assertTrue(j.spoken,j.spoken.contains("Voice: clip 2 of 2"));assertTrue(j.spoken.contains("Music: clip 1 of 1"))
  val far=CursorJumps.goTo(p,999999);assertEquals(p.durationFrames,far.frame);assertTrue(far.spoken.contains("past the end"))
  assertTrue(CursorJumps.goTo(p,9000).spoken.contains("Voice: silence"))
 }
 @Test fun nextAndPreviousEdgesAllTracks(){
  val p=base()
  assertEquals(8000L,CursorJumps.next(p,none,0).frame)
  val n=CursorJumps.next(p,none,8000);assertEquals(16000L,n.frame);assertTrue(n.spoken,n.spoken.contains("more edge"))
  assertEquals(24000L,CursorJumps.next(p,none,16000).frame)
  assertEquals(16000L,CursorJumps.previous(p,none,24000).frame)
  assertEquals("No more clip edges after the cursor",CursorJumps.next(p,none,32000).spoken)
  assertEquals("No clip edges before the cursor",CursorJumps.previous(p,none,0).spoken)
 }
 @Test fun selectedTrackLimitsEdges(){
  val p=base();val s=MultitrackEdits.Selection(tracks=setOf("t1"))
  assertEquals(8000L,CursorJumps.next(p,s,0).frame);assertEquals(16000L,CursorJumps.next(p,s,8000).frame)
  assertEquals(24000L,CursorJumps.next(p,s,16000).frame);assertEquals(16000L,CursorJumps.previous(p,MultitrackEdits.Selection(clips=setOf("m")),32000).frame)
 }
}
