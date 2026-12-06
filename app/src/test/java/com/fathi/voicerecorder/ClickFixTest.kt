package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ClickFixTest {
 private fun f(ms:Long)=ms*8
 private fun project(fadeIn:Long=0):MultitrackProject {
  val src=MultitrackProject.Source("s","content://x",f(100000),8000,2)
  val a=MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("a1","s",0,f(2000),f(1000),fadeInFrames=fadeIn)))
  val b=MultitrackProject.Track("b","Music",listOf(MultitrackProject.Clip("b1","s",0,f(3000),0)))
  return MultitrackProject("p",8000,listOf(src),listOf(a,b))
 }
 private var n=0
 private fun id()="n"+(n++)
 @Test fun savedWindowAndThresholdAreUsed(){
  val custom=ClickFix.SETTINGS.copy(thresholdDb=-55.0)
  val r=ClickFix.repair(project(),MultitrackEdits.Selection(tracks=setOf("a")),f(2000),100,{id()},custom)
  val clips=r.project.tracks[0].clips
  assertEquals(f(100),clips[1].frames)
  assertEquals(-55.0,r.project.effects.clips[r.pieceClipId]!!.items.single().click!!.thresholdDb,0.0)
  assertTrue(runCatching{ClickFix.repair(project(),MultitrackEdits.Selection(tracks=setOf("a")),f(2000),4,{id()},custom)}.isFailure)
 }
 @Test fun splitsAroundTheCursorAndFiltersOnlyTheMiddle(){
  val r=ClickFix.repair(project(),MultitrackEdits.Selection(tracks=setOf("a")),f(2000),40,{id()})
  val clips=r.project.tracks[0].clips
  assertEquals(3,clips.size);assertEquals(f(2000)-f(20),clips[1].position);assertEquals(f(40),clips[1].frames)
  assertEquals(f(2000),clips.sumOf{it.frames});assertEquals(f(1000),clips[0].position);assertEquals(clips[0].position+clips[0].frames,clips[1].position);assertEquals(clips[1].position+clips[1].frames,clips[2].position)
  assertEquals(r.pieceClipId,clips[1].id)
  assertEquals(listOf(OrderedAudioEffects.Kind.CLICK),r.project.effects.clips[r.pieceClipId]!!.items.map{it.kind})
  assertNull(r.project.effects.clips[clips[0].id]);assertNull(r.project.effects.clips[clips[2].id])
  assertEquals(1,r.project.tracks[1].clips.size)
 }
 @Test fun selectedClipWorksAndEdgeIsClamped(){
  val r=ClickFix.repair(project(),MultitrackEdits.Selection(clips=setOf("a1")),f(1005),40,{id()})
  val clips=r.project.tracks[0].clips;assertEquals(2,clips.size);assertEquals(f(1000),clips[0].position);assertEquals(f(25),clips[0].frames);assertEquals(listOf(OrderedAudioEffects.Kind.CLICK),r.project.effects.clips[clips[0].id]!!.items.map{it.kind});assertNull(r.project.effects.clips[clips[1].id])
 }
 @Test fun refusesWrongSelectionFadesAndEdges(){
  val p=project()
  assertTrue(runCatching{ClickFix.repair(p,MultitrackEdits.Selection(),f(2000),40,{id()})}.isFailure)
  assertTrue(runCatching{ClickFix.repair(p,MultitrackEdits.Selection(tracks=setOf("a")),f(500),40,{id()})}.isFailure)
  assertTrue(runCatching{ClickFix.repair(p,MultitrackEdits.Selection(clips=setOf("a1")),f(3000)-1,40,{id()})}.isSuccess)
  assertTrue(runCatching{ClickFix.repair(project(fadeIn=f(10)),MultitrackEdits.Selection(tracks=setOf("a")),f(2000),40,{id()})}.isFailure)
  assertTrue(runCatching{ClickFix.repair(p,MultitrackEdits.Selection(tracks=setOf("a")),f(2000),2,{id()})}.isFailure)
 }
 @Test fun keepsExistingClipFilters(){
  val p=project();val base=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN))
  val q=p.copy(effects=p.effects.copy(clips=mapOf("a1" to base)))
  val r=ClickFix.repair(q,MultitrackEdits.Selection(tracks=setOf("a")),f(2000),40,{id()})
  assertEquals(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.CLICK),r.project.effects.clips[r.pieceClipId]!!.items.map{it.kind})
 }
}
