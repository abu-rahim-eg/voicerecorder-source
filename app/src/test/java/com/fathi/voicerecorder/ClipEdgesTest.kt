package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ClipEdgesTest {
 private fun project():MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",1000000,8000,1,MultitrackProject.ContentIdentity(1000,"a".repeat(64)))
  return MultitrackProject("P",8000,listOf(src),listOf(MultitrackProject.Track("t","T",listOf(MultitrackProject.Clip("c","s",0,80000,4000)))))
 }
 @Test fun fourViewsStayLinked(){
  var e=ClipEdges.of(project(),"c");assertEquals(80000L,e.length)
  e=e.withStartPercent(10.0);assertEquals(8000L,e.start);assertEquals(10.0,e.startPercent,1e-9)
  e=e.withEndPercent(25.0);assertEquals(60000L,e.end);assertEquals(25.0,e.endPercent,1e-9);assertEquals(52000L,e.kept)
  e=e.withStart(16000);assertEquals(20.0,e.startPercent,1e-9)
  e=e.withEnd(72000);assertEquals(10.0,e.endPercent,1e-9)
 }
 @Test fun refusesCrossingAndBadValues(){
  val e=ClipEdges(80000,8000,32000,48000)
  assertTrue(runCatching{e.withStartPercent(60.0)}.isFailure);assertTrue(runCatching{e.withEndPercent(70.0)}.isFailure)
  assertTrue(runCatching{e.withStart(48000)}.isFailure);assertTrue(runCatching{e.withEnd(32000)}.isFailure)
  assertTrue(runCatching{e.withStartPercent(-1.0)}.isFailure);assertTrue(runCatching{e.withEnd(80001)}.isFailure)
 }
 @Test fun stepsClamp(){
  val e=ClipEdges(80000,8000,32000,48000)
  assertEquals(0L,e.stepStart(-999999).start);assertEquals(47999L,e.stepStart(999999).start)
  assertEquals(32001L,e.stepEnd(-999999).end);assertEquals(80000L,e.stepEnd(999999).end)
  assertEquals(32010L,e.stepStart(10).start)
 }
 @Test fun applyKeepsTimelinePositionAndPreviewsAreThreeSeconds(){
  val p=project();val e=ClipEdges.of(p,"c").withStart(8000).withEnd(72000)
  val a=ClipEdges.apply(p,"c",e);val c=a.tracks[0].clips[0]
  assertEquals(12000L,c.position);assertEquals(8000L,c.sourceStart);assertEquals(64000L,c.frames)
  assertEquals(p,ClipEdges.apply(p,"c",ClipEdges.of(p,"c")))
  val s=ClipEdges.previewProject(p,"c",e,true).tracks.flatMap{it.clips}.single();assertEquals(24000L,s.frames);assertEquals(8000L,s.sourceStart)
  val t=ClipEdges.previewProject(p,"c",e,false).tracks.flatMap{it.clips}.single();assertEquals(24000L,t.frames);assertEquals(48000L,t.sourceStart)
  assertTrue(ClipEdges.of(p,"c").describe().contains("Kept 10 seconds of 10 seconds"))
 }
 @Test fun fadedClipRefusesApply(){
  val p=ClipFades.set(project(),"c",10,10,ClipFades.Curve.LINEAR)
  assertTrue(runCatching{ClipEdges.apply(p,"c",ClipEdges.of(p,"c").withStart(5))}.isFailure)
 }
 @Test fun clipAloneSurvivesSendsAndDucking(){
  val base=project();val t2=MultitrackProject.Track("u","U",listOf(MultitrackProject.Clip("d","s",0,40000,0)))
  val p=TrackSends.addSend(base.copy(tracks=base.tracks+t2),"t","u",-3.0)
  val e=ClipEdges.of(p,"c").withStart(5000)
  val alone=ClipEdges.wholePreviewProject(p,"c",e);assertEquals(1,alone.tracks.size);assertTrue(alone.tracks[0].sends.isEmpty())
 }
}
