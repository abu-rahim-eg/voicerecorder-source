package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ClipEditingTest {
 private fun project(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL):MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",10000,48000,1,MultitrackProject.ContentIdentity(10,"a".repeat(64)))
  fun c(id:String,pos:Long,f:Long=100)=MultitrackProject.Clip(id,"s",0,f,pos)
  return MultitrackProject("P",48000,listOf(src),listOf(
   MultitrackProject.Track("t1","T1",listOf(c("a",0),c("b",200),c("c",400))),
   MultitrackProject.Track("t2","T2",listOf(c("d",0),c("e",450)))),ripple=ripple)
 }
 private var n=0
 private fun id()="n"+(n++)
 @Test fun deleteRippleClosesGapOnAllTracks(){
  val (q,gap)=ClipEditing.deleteRipple(project(),MultitrackEdits.Selection(clips=setOf("b")))
  assertEquals(100L,gap);val pos=q.tracks.flatMap{it.clips}.associate{it.id to it.position}
  assertNull(pos["b"]);assertEquals(300L,pos["c"]);assertEquals(350L,pos["e"]);assertEquals(0L,pos["a"]);assertEquals(0L,pos["d"])
 }
 @Test fun deleteRippleTrackModeShiftsOnlyTouchedTracks(){
  val (q,_)=ClipEditing.deleteRipple(project(MultitrackEdits.Ripple.TRACK),MultitrackEdits.Selection(clips=setOf("b")))
  val pos=q.tracks.flatMap{it.clips}.associate{it.id to it.position};assertEquals(300L,pos["c"]);assertEquals(450L,pos["e"])
 }
 @Test fun deleteRippleRefusesLockedAndEmpty(){
  assertTrue(runCatching{ClipEditing.deleteRipple(project(),MultitrackEdits.Selection(clips=setOf("b")),setOf("t1"))}.isFailure)
  assertTrue(runCatching{ClipEditing.deleteRipple(project(),MultitrackEdits.Selection())}.isFailure)
  assertTrue(runCatching{ClipEditing.deleteRipple(project(),MultitrackEdits.Selection(clips=setOf("a")),setOf("t2"))}.isFailure)
 }
 @Test fun copyCutPasteKeepsRelativeOffsetsAndNewIds(){
  val p=project();assertEquals(2,ClipEditing.copy(p,MultitrackEdits.Selection(clips=setOf("b","c"))))
  val (q,count)=ClipEditing.paste(p,emptySet(),1000,::id);assertEquals(2,count)
  val t1=q.tracks[0].clips;assertEquals(5,t1.size);assertEquals(setOf(1000L,1200L),t1.filter{it.id.startsWith("n")}.map{it.position}.toSet())
  assertEquals(t1.map{it.id}.size,t1.map{it.id}.distinct().size)
  val (r,_)=ClipEditing.paste(p,setOf("t2"),50,::id);assertEquals(4,r.tracks[1].clips.size);assertEquals(3,r.tracks[0].clips.size)
 }
 @Test fun cutIsCopyThenRemoveAndPasteRestores(){
  val p=project();ClipEditing.copy(p,MultitrackEdits.Selection(clips=setOf("b")))
  val (cut,_)=ClipEditing.remove(p,MultitrackEdits.Selection(clips=setOf("b")));assertEquals(2,cut.tracks[0].clips.size)
  val (back,_)=ClipEditing.paste(cut,emptySet(),200,::id);assertEquals(setOf(0L,200L,400L),back.tracks[0].clips.map{it.position}.toSet())
 }
 @Test fun pasteErrors(){
  ClipEditing.Clipboard.clear();assertTrue(runCatching{ClipEditing.paste(project(),emptySet(),0,::id)}.isFailure)
  val p=project();ClipEditing.copy(p,MultitrackEdits.Selection(clips=setOf("a")))
  assertTrue(runCatching{ClipEditing.paste(p.removeTrack("t1"),emptySet(),0,::id)}.isFailure)
  assertTrue(runCatching{ClipEditing.paste(p,emptySet(),0,::id,setOf("t1"))}.isFailure)
 }
 @Test fun splitAllAtCursorOnSelectedTracks(){
  val p=project()
  val r=ClipEditing.splitAllAtCursor(p,MultitrackEdits.Selection(tracks=setOf("t1","t2")),460,emptySet(),::id)
  assertEquals(2,r.split);assertEquals(7,r.project.tracks.sumOf{it.clips.size})
  assertTrue(runCatching{ClipEditing.splitAllAtCursor(p,MultitrackEdits.Selection(tracks=setOf("t1")),150,emptySet(),::id)}.isFailure)
 }
 @Test fun splitAllSkipsFadesAndLocked(){
  val p=project();val faded=p.copy(tracks=p.tracks.map{t->if(t.id=="t1")t.copy(clips=t.clips.map{if(it.id=="c")it.copy(fadeInFrames=10) else it}) else t})
  val r=ClipEditing.splitAllAtCursor(faded,MultitrackEdits.Selection(tracks=setOf("t1","t2")),460,emptySet(),::id);assertEquals(1,r.split);assertEquals(1,r.skippedFades)
  val l=ClipEditing.splitAllAtCursor(p,MultitrackEdits.Selection(tracks=setOf("t1","t2")),460,setOf("t1"),::id);assertEquals(1,l.split);assertEquals(1,l.skippedLocked)
  assertTrue(ClipEditing.describeSplit(r).contains("fades"))
 }
 @Test fun bareNumbersStayFramesTypedSecondsWork(){
  assertEquals(90L*48000,TypedTimes.parseFramesOrBare("90",48000));assertTrue(runCatching{TypedTimes.parseFramesOrBare("90f",48000)}.isFailure);assertEquals(72000L,TypedTimes.parseFramesOrBare("1.5s",48000));assertEquals(2400L,TypedTimes.parseFramesOrBare("50ms",48000))
  assertTrue(runCatching{TypedTimes.parseFramesOrBare("x",48000)}.isFailure)
 }
}
