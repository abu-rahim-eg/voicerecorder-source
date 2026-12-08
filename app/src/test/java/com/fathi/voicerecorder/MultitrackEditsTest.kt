package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class MultitrackEditsTest {
 private fun p()=MultitrackProject("Project",48000,listOf(MultitrackProject.Source("s","/audio/قديم.wav",1000,48000,1)),listOf(
  MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("one","s",0,100,100),MultitrackProject.Clip("two","s",0,100,400))),
  MultitrackProject.Track("b","Other",listOf(MultitrackProject.Clip("three","s",0,100,200)))))
 private val selected=MultitrackEdits.Selection(clips=setOf("one"))
 private fun positions(p:MultitrackProject)=p.tracks.flatMap{it.clips}.associate{it.id to it.position}
 private fun rejected(action:()->Any){try{action();fail("Expected invalid operation")}catch(_:IllegalArgumentException){}}
 @Test fun rippleModesAreDistinctAndDoNotMutateOriginal(){
  val p=p()
  assertEquals(mapOf("one" to 150L,"two" to 400L,"three" to 200L),positions(MultitrackEdits.move(p,selected,50).project))
  assertEquals(mapOf("one" to 150L,"two" to 450L,"three" to 200L),positions(MultitrackEdits.move(p,selected,50,MultitrackEdits.Ripple.TRACK).project))
  assertEquals(mapOf("one" to 150L,"two" to 450L,"three" to 250L),positions(MultitrackEdits.move(p,selected,50,MultitrackEdits.Ripple.ALL).project))
  assertEquals(100L,positions(p).getValue("one"))
 }
 @Test fun groupedTracksAndNoncontiguousClipsKeepDistances(){
  val p=p();val q=MultitrackEdits.move(p,MultitrackEdits.Selection(tracks=setOf("a"),clips=setOf("three")),90).project
  assertEquals(300L,positions(q).getValue("two")-positions(q).getValue("one"));assertEquals(100L,positions(q).getValue("three")-positions(q).getValue("one"))
 }
 @Test fun locksRefuseWholeRippleWithoutPartialChange(){
  val p=p();rejected{MultitrackEdits.move(p,selected,50,MultitrackEdits.Ripple.ALL,setOf("b"))}
  assertEquals(100L,positions(p).getValue("one"));rejected{MultitrackEdits.transfer(p,selected,"b",setOf("b"))}
 }
 @Test fun negativeEmptyUnknownAndOverflowRefused(){
  val p=p();rejected{MultitrackEdits.move(p,selected,-101)};rejected{MultitrackEdits.move(p,MultitrackEdits.Selection(),1)}
  rejected{MultitrackEdits.move(p,MultitrackEdits.Selection(clips=setOf("missing")),1)}
  try{MultitrackEdits.move(p,selected,Long.MAX_VALUE);fail()}catch(_:ArithmeticException){}
 }
 @Test fun snapUsesNearestUnselectedEdgeAndLowerTie(){
  val p=p();assertEquals(200L,MultitrackEdits.snap(p,selected,205,10));assertEquals(350L,MultitrackEdits.snap(p,selected,350,40))
  assertEquals(300L,MultitrackEdits.snap(p,selected,350,50));assertEquals(100L,MultitrackEdits.snap(p,selected,100,0))
 }
 @Test fun transferAndReorderPreserveSourcesAndClipData(){
  val p=p();val q=MultitrackEdits.transfer(p,MultitrackEdits.Selection(tracks=setOf("a")),"b")
  assertTrue(q.tracks[0].clips.isEmpty());assertEquals(setOf("one","two","three"),q.tracks[1].clips.map{it.id}.toSet());assertEquals(p.sources,q.sources)
  assertEquals(listOf("b","a"),MultitrackEdits.reorderTrack(p,"b",-1).tracks.map{it.id});rejected{MultitrackEdits.reorderTrack(p,"a",-1)}
 }
 @Test fun rippleRemovalDoesNotTrimOverlappingItems(){
  val p=p();val q=MultitrackEdits.remove(p,"one",MultitrackEdits.Ripple.ALL)
  assertEquals(mapOf("two" to 300L,"three" to 100L),positions(q));assertEquals(p.sources,q.sources)
  val overlap=p.copy(tracks=p.tracks.map{if(it.id=="b")it.copy(clips=it.clips.map{c->c.copy(position=150)})else it})
  assertEquals(150L,positions(MultitrackEdits.remove(overlap,"one",MultitrackEdits.Ripple.ALL)).getValue("three"))
 }
 @Test fun movementCommandReportsSnappedDeltaWithFixedReference(){
  val p=p();val moved=TimelineMovement.apply(p,selected,96,MultitrackEdits.Ripple.ALL,snapTolerance=10,referenceFrames=1000)
  assertEquals(100L,moved.report.deltaFrames);assertEquals(200L,moved.report.startFrame);assertEquals(10.0,moved.report.percentage!!,0.0)
  assertEquals(500L,positions(moved.project).getValue("two"));assertEquals(300L,positions(moved.project).getValue("three"))
 }
 @Test fun movementCommandRejectsLocksInvalidSelectionsAndOverflow(){
  val p=p();rejected{TimelineMovement.apply(p,selected,100,MultitrackEdits.Ripple.ALL,setOf("b"))}
  rejected{TimelineMovement.apply(p,MultitrackEdits.Selection(),100,MultitrackEdits.Ripple.OFF)}
  rejected{TimelineMovement.apply(p,selected,100,MultitrackEdits.Ripple.OFF,snapTolerance=-1)}
  rejected{TimelineMovement.apply(p,selected,-101,MultitrackEdits.Ripple.OFF)}
  try{TimelineMovement.apply(p,selected,Long.MAX_VALUE,MultitrackEdits.Ripple.OFF);fail()}catch(_:ArithmeticException){}
 }
 @Test fun snappingDoesNotTrapRepeatedSmallStepsAtAnEdge(){
  val p=p().move("one",0)
  val moved=TimelineMovement.apply(p,selected,1,MultitrackEdits.Ripple.OFF,snapTolerance=10)
  assertEquals(1L,moved.report.deltaFrames);assertEquals(1L,moved.report.startFrame)
 }
 @Test fun fixedReferenceDoesNotGrowAcrossRepeatedMoves(){
  val p=p();val first=TimelineMovement.apply(p,selected,100,MultitrackEdits.Ripple.ALL,referenceFrames=500)
  val second=TimelineMovement.apply(first.project,selected,100,MultitrackEdits.Ripple.ALL,referenceFrames=500)
  assertEquals(20.0,first.report.percentage!!,0.0);assertEquals(first.report.percentage,second.report.percentage)
 }
 @Test fun movementArithmeticReportsActualDeltaAndFixedReference(){
  val p=p();val q=MultitrackEdits.move(p,selected,48).project;val r=TimelineMovement.report(p,q,selected)
  assertEquals(48L,r.deltaFrames);assertEquals(148L,r.startFrame);assertEquals(1.0,r.deltaMilliseconds,0.0);assertEquals(9.6,r.percentage!!,0.00001)
  assertNull(TimelineMovement.Report(1,0,48000,0).percentage)
 }
 @Test fun stepsAreOrderedAndNeverOverflowSilently(){
  assertEquals(TimelineMovement.framePresets.sorted().distinct(),TimelineMovement.framePresets)
  assertEquals(TimelineMovement.millisecondPresets.sorted().distinct(),TimelineMovement.millisecondPresets)
  assertEquals(44L,TimelineMovement.Step(1,TimelineMovement.Unit.MILLISECONDS).frames(44100))
  assertEquals(1L,TimelineMovement.Step(1,TimelineMovement.Unit.FRAMES).frames(44100))
  rejected{TimelineMovement.Step(0,TimelineMovement.Unit.FRAMES)}
  rejected{TimelineMovement.Step(Long.MAX_VALUE,TimelineMovement.Unit.MILLISECONDS).frames(192000)}
 }

 @Test fun movementStepsAreCountedInHundredths(){
  assertEquals(listOf(10L,20L,30L,40L,50L,100L,250L,500L,1000L),TimelineMovement.millisecondPresets)
  assertTrue(TimelineMovement.millisecondPresets.all{it>=10L && it%10L==0L})
  assertEquals("1 hundredth",SpokenTime.positionFromMilliseconds(10L))
  assertEquals("less than one hundredth",SpokenTime.positionFromMilliseconds(5L))
 }
}
