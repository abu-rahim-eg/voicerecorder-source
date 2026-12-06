package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class SelectionMovesTest {
 private fun clip(id:String,frames:Long,pos:Long)=MultitrackProject.Clip(id,"s1",0,frames,pos)
 /** Voice: a 0..1s, b 2..3s. Music: m 2..3s. Fx: empty. */
 private fun base(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.OFF):MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a",8000,0),clip("b",8000,16000)))
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m",8000,16000)))
  val f=MultitrackProject.Track("t3","Fx",emptyList())
  return MultitrackProject("p",8000,listOf(MultitrackProject.Source("s1","/s.wav",100000,8000,1)),listOf(v,m,f),ripple=ripple)
 }
 private fun clips(p:MultitrackProject,t:String)=p.tracks.single{it.id==t}.clips
 private fun pos(p:MultitrackProject,id:String)=p.tracks.flatMap{it.clips}.single{it.id==id}.position
 private fun sel(vararg c:String)=MultitrackEdits.Selection(clips=c.toSet())
 @Test fun transferKeepTimeOrStartAtCursor(){
  val p=base();val keep=SelectionMoves.transfer(p,sel("a","b"),"t3",null)
  assertEquals(2,clips(keep.project,"t3").size);assertEquals(0L,pos(keep.project,"a"));assertEquals(16000L,pos(keep.project,"b"))
  val at=SelectionMoves.transfer(p,sel("a","b"),"t3",4000)
  assertEquals(4000L,pos(at.project,"a"));assertEquals(20000L,pos(at.project,"b"))
 }
 @Test fun transferWarnsOnOverlapButDoesNotRefuse(){
  val r=SelectionMoves.transfer(base(),sel("a"),"t2",16000)
  assertEquals("Now overlaps 1 clip on Music",r.warning);assertEquals(2,clips(r.project,"t2").size)
  assertTrue(SelectionMoves.speak(r.project,r,"Moved").contains("Now overlaps 1 clip on Music"))
 }
 @Test fun transferAtCursorIgnoresRippleOverrides(){
  val p=base().let{q->q.copy(tracks=q.tracks.map{t->if(t.id=="t1")t.copy(ripple=true) else t})}
  val r=SelectionMoves.transfer(p,sel("a"),"t3",8000);assertEquals(16000L,pos(r.project,"b"))
 }
 @Test fun moveToCursorKeepsGapsAndFollowsRipple(){
  val p=base();val r=SelectionMoves.moveToCursor(p,sel("b","m"),40000,MultitrackEdits.Ripple.OFF)
  assertEquals(40000L,pos(r.project,"b"));assertEquals(40000L,pos(r.project,"m"))
  val r2=SelectionMoves.moveToCursor(base(MultitrackEdits.Ripple.TRACK),sel("a"),4000,MultitrackEdits.Ripple.TRACK)
  assertEquals(4000L,pos(r2.project,"a"));assertEquals(20000L,pos(r2.project,"b"))
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.moveToCursor(p,sel("a"),0,MultitrackEdits.Ripple.OFF)}
 }
 @Test fun shiftTracksDownAndUpWithEdgesAndLocks(){
  val p=base();val d=SelectionMoves.shiftTracks(p,sel("a","b"),1)
  assertEquals(0L,pos(d.project,"a"));assertTrue(clips(d.project,"t1").isEmpty())
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.shiftTracks(p,sel("m"),2)}
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.shiftTracks(p,sel("a"),-1)}
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.shiftTracks(p,sel("a"),1,setOf("t2"))}
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.shiftTracks(p,sel("a"),0)}
  val up=SelectionMoves.shiftTracks(p,sel("m"),-1);assertEquals(3,clips(up.project,"t1").size);assertEquals("Now overlaps 1 clip on Voice",up.warning)
 }
 @Test fun blockKeepsRelativeTrackOffset(){
  val r=SelectionMoves.shiftTracks(base(),sel("a","m"),1)
  assertEquals(1,clips(r.project,"t2").size);assertEquals("a",clips(r.project,"t2").single().id);assertEquals("m",clips(r.project,"t3").single().id)
 }
 @Test fun selectFromCursorUsesSelectedTracksOrAll(){
  val p=base()
  assertEquals(setOf("b","m"),SelectionMoves.selectFromCursor(p,MultitrackEdits.Selection(),16000).clips)
  assertEquals(setOf("b"),SelectionMoves.selectFromCursor(p,MultitrackEdits.Selection(tracks=setOf("t1")),1).clips)
  assertEquals(setOf("a","b"),SelectionMoves.selectFromCursor(p,sel("a"),0).clips)
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.selectFromCursor(p,MultitrackEdits.Selection(),99999)}
 }
 @Test fun lockedSourceRefuses(){
  assertThrows(IllegalArgumentException::class.java){SelectionMoves.transfer(base(),sel("a"),"t3",null,setOf("t1"))}
 }
}
