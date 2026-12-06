package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class ClipJointsTest {
 private fun clip(id:String,frames:Long,pos:Long)=MultitrackProject.Clip(id,"s1",0,frames,pos)
 /** Voice: a 0..1s, b 2..3s, c 4..5s. Music: m 2..4s. Rate 8000. */
 private fun base(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL):MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a",8000,0),clip("b",8000,16000),clip("c",8000,32000)))
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m",16000,16000)))
  return MultitrackProject("p",8000,listOf(MultitrackProject.Source("s1","/s.wav",100000,8000,1)),listOf(v,m),ripple=ripple)
 }
 private fun sel(vararg ids:String)=MultitrackEdits.Selection(clips=ids.toSet())
 private fun clips(p:MultitrackProject,t:String)=p.tracks.single{it.id==t}.clips.associateBy{it.id}
 private var n=0
 private fun id()="n"+(n++)
 @Test fun duplicateRightAfterItself(){
  val r=ClipJoints.duplicate(base(),sel("a"),0,false,{id()})
  val v=clips(r.project,"t1");assertEquals(4,v.size);val copy=v.getValue(r.clips.single());assertEquals(8000L,copy.position);assertEquals(8000L,copy.frames)
  assertTrue(r.spoken,r.spoken.contains("right after it"));assertFalse(r.spoken,r.spoken.contains("Warning"))
 }
 @Test fun duplicateAtCursorKeepsFadesAndWarnsOnOverlap(){
  var p=base();p=ClipFades.set(p,"a",100,200,ClipFades.Curve.EQUAL_POWER)
  val r=ClipJoints.duplicate(p,sel("a"),4000,true,{id()});val copy=clips(r.project,"t1").getValue(r.clips.single())
  assertEquals(4000L,copy.position);assertEquals(100L,copy.fadeInFrames);assertEquals(200L,copy.fadeOutFrames);assertEquals(ClipFades.Curve.EQUAL_POWER,copy.fadeCurve)
  assertTrue(r.spoken,r.spoken.contains("Warning: it overlaps 1 other clip"))
 }
 @Test fun duplicateRefusesLockedNoneAndMany(){
  assertThrows(IllegalArgumentException::class.java){ClipJoints.duplicate(base(),sel("a"),0,false,{id()},setOf("t1"))}
  assertThrows(IllegalArgumentException::class.java){ClipJoints.duplicate(base(),MultitrackEdits.Selection(),0,false,{id()})}
  assertThrows(IllegalArgumentException::class.java){ClipJoints.duplicate(base(),sel("a","b"),0,false,{id()})}
 }
 @Test fun pairUsesNextClipOrTheTwoChosen(){
  val p=base();assertEquals("a" to "b",ClipJoints.pair(p,sel("a")).let{it.first.id to it.second.id});assertEquals("a" to "c",ClipJoints.pair(p,sel("c","a")).let{it.first.id to it.second.id})
  assertThrows(IllegalArgumentException::class.java){ClipJoints.pair(p,sel("c"))};assertThrows(IllegalArgumentException::class.java){ClipJoints.pair(p,sel("a","m"))}
 }
 @Test fun crossfadeSetsFadesWithoutMovingClips(){
  val p=base();val r=ClipJoints.crossfade(p,sel("a"),400,ClipFades.Curve.EQUAL_POWER)
  val v=clips(r.project,"t1");assertEquals(400L,v.getValue("a").fadeOutFrames);assertEquals(400L,v.getValue("b").fadeInFrames)
  assertEquals(clips(p,"t1").mapValues{it.value.position},v.mapValues{it.value.position})
  assertTrue(r.spoken,r.spoken.contains("gap of 1.0 s").or(r.spoken.contains("gap")));assertTrue(r.spoken.contains("did not move"))
 }
 @Test fun crossfadeRefusesTooLongMutedLockedAndTiny(){
  val p=base()
  assertThrows(IllegalArgumentException::class.java){ClipJoints.crossfade(p,sel("a"),9000,ClipFades.Curve.LINEAR)}
  assertThrows(IllegalArgumentException::class.java){ClipJoints.crossfade(p,sel("a"),1,ClipFades.Curve.LINEAR)}
  assertThrows(IllegalArgumentException::class.java){ClipJoints.crossfade(p,sel("a"),400,ClipFades.Curve.LINEAR,setOf("t1"))}
  val muted=p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.map{if(it.id=="b")it.copy(muted=true) else it})})
  assertThrows(IllegalArgumentException::class.java){ClipJoints.crossfade(muted,sel("a"),400,ClipFades.Curve.LINEAR)}
 }
 @Test fun setGapMovesSecondAndRipplesLaterClipsByTheRule(){
  val p=base();val r=ClipJoints.setGap(p,sel("a"),4000,MultitrackEdits.Ripple.ALL)
  val v=clips(r.project,"t1");assertEquals(12000L,v.getValue("b").position);assertEquals(28000L,v.getValue("c").position);assertEquals(12000L,clips(r.project,"t2").getValue("m").position)
  assertTrue(r.spoken,r.spoken.contains("now 0.5 s").or(r.spoken.contains("now")));assertTrue(r.spoken.contains("Ripple on Voice"))
 }
 @Test fun setGapRippleOffMovesOnlySecondAndWarnsOnOverlap(){
  val p=base(MultitrackEdits.Ripple.OFF);val r=ClipJoints.setGap(p,sel("a"),20000,MultitrackEdits.Ripple.OFF)
  val v=clips(r.project,"t1");assertEquals(28000L,v.getValue("b").position);assertEquals(32000L,v.getValue("c").position)
  assertTrue(r.spoken,r.spoken.contains("Warning: it overlaps 1 other clip"))
 }
 @Test fun setGapSameValueChangesNothingAndNegativeOrLockedRefused(){
  val p=base();val same=ClipJoints.setGap(p,sel("a"),8000,MultitrackEdits.Ripple.ALL);assertSame(p,same.project);assertTrue(same.spoken.contains("Nothing changed"))
  assertThrows(IllegalArgumentException::class.java){ClipJoints.setGap(p,sel("a"),-1,MultitrackEdits.Ripple.ALL)}
  assertThrows(IllegalArgumentException::class.java){ClipJoints.setGap(p,sel("a"),0,MultitrackEdits.Ripple.ALL,setOf("t1"))}
 }
 @Test fun setGapPerTrackOverrideWins(){
  val p=base().let{q->q.copy(tracks=q.tracks.map{if(it.id=="t2")it.copy(ripple=false) else it})}
  val r=ClipJoints.setGap(p,sel("a"),4000,MultitrackEdits.Ripple.ALL);assertEquals(16000L,clips(r.project,"t2").getValue("m").position)
 }
}
