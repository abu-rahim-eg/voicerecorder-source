package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TypedTimesTest {
 private val r=48000
 @Test fun parsesUnits(){
  assertEquals(48000L,TypedTimes.parseFrames("1",r));assertEquals(72000L,TypedTimes.parseFrames("1.5s",r));assertEquals(2400L,TypedTimes.parseFrames("50ms",r))
  assertTrue(runCatching{TypedTimes.parseFrames("90f",r)}.isFailure);assertEquals("1.500000s",TypedTimes.exact(72000,r));assertEquals(72000L,TypedTimes.parseFrames(TypedTimes.exact(72000,r),r));assertEquals(62L*48000+12000,TypedTimes.parseFrames("1:02.250",r));assertEquals(3723L*48000,TypedTimes.parseFrames("1:02:03",r))
 }
 @Test fun theFourPlacesAreTypedLikeEverywhereElse(){
  // One minute, two seconds and fifty hundredths is 62,500 milliseconds, which is 3,000,000 frames at 48,000.
  assertEquals(3000000L,TypedTimes.parseFrames("00.01,02,50",r))
  assertEquals(3000000L,TypedTimes.parseFrames("00 01 02 50",r))
  assertEquals(0L,TypedTimes.parseFrames("00.00,00,00",r))
  assertEquals(-3000000L,TypedTimes.parseFrames("-00.01,02,50",r,true))
  assertTrue(runCatching{TypedTimes.parseFrames("1:2:3:4",r)}.isFailure)
  assertTrue(runCatching{TypedTimes.parseFrames("00.01,75,50",r)}.isFailure)
  assertTrue(runCatching{TypedTimes.parseFrames("-00.01,02,50",r)}.isFailure)
 }
 @Test fun signAndErrors(){
  assertEquals(-2400L,TypedTimes.parseFrames("-50ms",r,true));assertEquals(2400L,TypedTimes.parseFrames("+50ms",r,true))
  for(bad in listOf("","abc","-5","1:75","1:2:3:4","1.5f","--1","1e3"))assertTrue(bad,runCatching{TypedTimes.parseFrames(bad,r)}.isFailure)
 }
 @Test fun selectsOverlappingClips(){
  val src=MultitrackProject.Source("s","/s.wav",1000,48000,1)
  val p=MultitrackProject("P",48000,listOf(src),listOf(MultitrackProject.Track("t1","T1",listOf(MultitrackProject.Clip("a",  "s",0,500,100),MultitrackProject.Clip("b","s",0,200,700))),MultitrackProject.Track("t2","T2",listOf(MultitrackProject.Clip("c","s",0,100,0)))))
  assertEquals(setOf("a"),TypedTimes.selectOverlapping(p,150,300).clips)
  assertEquals(setOf("a","b"),TypedTimes.selectOverlapping(p,500,800).clips)
  assertEquals(setOf("a","c"),TypedTimes.selectOverlapping(p,50,120).clips)
  assertEquals(setOf("c"),TypedTimes.selectOverlapping(p,50,120,setOf("t2")).clips)
  assertTrue(runCatching{TypedTimes.selectOverlapping(p,950,990)}.isFailure);assertTrue(runCatching{TypedTimes.selectOverlapping(p,10,10)}.isFailure)
 }
}

class SnapExtraTargetsTest {
 @Test fun snapsToLoopEdges(){
  val src=MultitrackProject.Source("s","/s.wav",5000,48000,1)
  val p=MultitrackProject("P",48000,listOf(src),listOf(MultitrackProject.Track("t1","T1",listOf(MultitrackProject.Clip("a","s",0,500,1000),MultitrackProject.Clip("b","s",0,200,3000)))))
  val sel=MultitrackEdits.Selection(clips=setOf("b"))
  assertEquals(2000L,MultitrackEdits.snap(p,sel,2005,10,listOf(2000L)))
  assertEquals(2005L,MultitrackEdits.snap(p,sel,2005,10))
  assertEquals(1500L,MultitrackEdits.snap(p,sel,1503,10,listOf(2000L)))
 }
}
