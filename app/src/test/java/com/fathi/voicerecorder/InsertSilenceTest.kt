package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** Rate 8000 so one millisecond is eight frames. */
class InsertSilenceTest {
 private fun f(ms:Long)=ms*8
 private fun project(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL):MultitrackProject{
  val src=MultitrackProject.Source("s","content://x",f(100000),8000,2)
  val a=MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("a1","s",0,f(1000),0),MultitrackProject.Clip("a2","s",0,f(1000),f(2000))))
  val b=MultitrackProject.Track("b","Music",listOf(MultitrackProject.Clip("b1","s",0,f(3000),0)))
  return MultitrackProject("p",8000,listOf(src),listOf(a,b),ripple=ripple)
 }
 private var n=0
 private fun id()="n"+(n++)
 @Test fun splitsTheClipUnderTheCursorAndShiftsEverythingLater(){
  val q=ClipEditing.insertSilence(project(),MultitrackEdits.Selection(),f(500),f(250),{id()})
  val a=q.tracks[0].clips;assertEquals(listOf(0L,f(750),f(2250)),a.map{it.position});assertEquals(listOf(f(500),f(500),f(1000)),a.map{it.frames})
  val b=q.tracks[1].clips;assertEquals(listOf(0L,f(750)),b.map{it.position});assertEquals(listOf(f(500),f(2500)),b.map{it.frames})
  assertEquals(f(500),a[1].sourceStart)
 }
 @Test fun cursorOnAGapOrBoundaryJustShifts(){
  val q=ClipEditing.insertSilence(project(),MultitrackEdits.Selection(),f(1500),f(1000),{id()})
  assertEquals(listOf(0L,f(3000)),q.tracks[0].clips.map{it.position})
  val r=ClipEditing.insertSilence(project(),MultitrackEdits.Selection(),f(1000),f(100),{id()});assertEquals(listOf(0L,f(2100)),r.tracks[0].clips.map{it.position})
 }
 @Test fun rippleOffNeedsASelectionAndOnlyMovesSelectedTracks(){
  val p=project(MultitrackEdits.Ripple.OFF)
  assertTrue(runCatching{ClipEditing.insertSilence(p,MultitrackEdits.Selection(),f(1500),f(100),{id()})}.isFailure)
  val q=ClipEditing.insertSilence(p,MultitrackEdits.Selection(tracks=setOf("a")),f(1500),f(100),{id()})
  assertEquals(listOf(0L,f(2100)),q.tracks[0].clips.map{it.position});assertEquals(listOf(0L),q.tracks[1].clips.map{it.position})
  assertTrue(runCatching{ClipEditing.insertSilence(p,MultitrackEdits.Selection(tracks=setOf("a")),f(1500),f(100),{id()},setOf("a"))}.isFailure)
  assertTrue(runCatching{ClipEditing.insertSilence(project(),MultitrackEdits.Selection(),0,0,{id()})}.isFailure)
 }
 @Test fun whereAmISaysCursorClipsSelectionAndLoop(){
  val t=MultitrackStatus.whereAmI(project(),MultitrackEdits.Selection(clips=setOf("a2")),f(500),listOf(f(100),f(900)))
  assertTrue(t,t.contains("Cursor at 500 milliseconds"));assertTrue(t,t.contains("Track Voice: clip 1 of 2, 500 milliseconds into it, 500 milliseconds before its end"))
  assertTrue(t.contains("Track Music: clip 1 of 1"));assertTrue(t,t.contains("Selection: 1 clip from 2 seconds to 3 seconds"));assertTrue(t.contains("Loop from 100 milliseconds to 900 milliseconds"))
  val g=MultitrackStatus.whereAmI(project(),MultitrackEdits.Selection(),f(1500),emptyList())
  assertTrue(g,g.contains("Track Voice: silence, next clip in 500 milliseconds"));assertTrue(g.contains("Nothing selected"));assertTrue(g.contains("No loop set"))
 }
}
