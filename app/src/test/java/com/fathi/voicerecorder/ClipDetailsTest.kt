package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class ClipDetailsTest {
 private fun clip(id:String,frames:Long,pos:Long,off:Long=0,fi:Long=0,fo:Long=0)=MultitrackProject.Clip(id,"s1",off,frames,pos,fadeInFrames=fi,fadeOutFrames=fo)
 /** Rate 8000. Source 10 s. Voice: a 1..2 s (offset 1 s), b 3..4 s, c 5..6 s. Music: m 3..5 s. */
 private fun base(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL):MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a",8000,8000,8000),clip("b",8000,24000),clip("c",8000,40000)))
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m",16000,24000)))
  return MultitrackProject("p",8000,listOf(MultitrackProject.Source("s1","/dir/voice.wav",80000,8000,1)),listOf(v,m),ripple=ripple)
 }
 private fun get(p:MultitrackProject,id:String)=p.tracks.flatMap{it.clips}.single{it.id==id}
 @Test fun describeHasSecondsAndMillisecondsAndNoFrames(){
  val d=ClipDetails.describe(base(),"a");assertTrue(d,d.contains("Start on the track: 1.000 seconds (1000 ms)"));assertTrue(d.contains("Source offset (where in the file it starts): 1.000 seconds (1000 ms)"))
  assertTrue(d.contains("Source file: voice.wav"));assertTrue(d.contains("Longest length keeping the start: 9.000 seconds (9000 ms)"));assertFalse(d.lowercase().contains("frame"))
 }
 @Test fun setLengthTrimsEndAndRipplesLaterClips(){
  val r=ClipDetails.setLength(base(),"b",4000,false,MultitrackEdits.Ripple.ALL)
  assertEquals(4000L,get(r.project,"b").frames);assertEquals(36000L,get(r.project,"c").position);assertEquals(24000L,get(r.project,"m").position)
  assertTrue(r.spoken,r.spoken.contains("Speed is unchanged"));assertTrue(r.spoken.contains("Ripple on Voice"))
 }
 @Test fun setLengthRippleOffMovesNothingElse(){
  val r=ClipDetails.setLength(base(MultitrackEdits.Ripple.OFF),"b",20000,false,MultitrackEdits.Ripple.OFF)
  assertEquals(40000L,get(r.project,"c").position);assertTrue(r.spoken,r.spoken.contains("Warning: it overlaps 1 other clip"))
 }
 @Test fun setLengthFromStartKeepsEnd(){
  val r=ClipDetails.setLength(base(),"a",4000,true,MultitrackEdits.Ripple.ALL);val a=get(r.project,"a")
  assertEquals(4000L,a.frames);assertEquals(12000L,a.position);assertEquals(12000L,a.sourceStart);assertEquals(16000L,a.position+a.frames);assertEquals(24000L,get(r.project,"b").position)
 }
 @Test fun setLengthRefusesTooLongAndSaysLongest(){
  val e=assertThrows(IllegalArgumentException::class.java){ClipDetails.setLength(base(),"a",80000,false,MultitrackEdits.Ripple.ALL)}
  assertTrue(e.message,e.message!!.contains("longest possible length keeping the start is 9.000 seconds (9000 ms)"))
  assertThrows(IllegalArgumentException::class.java){ClipDetails.setLength(base(),"a",20000,true,MultitrackEdits.Ripple.ALL)}
  assertThrows(IllegalArgumentException::class.java){ClipDetails.setLength(base(),"a",0,false,MultitrackEdits.Ripple.ALL)}
 }
 @Test fun setLengthCutsFadesAndSaysSo(){
  val p=base().let{q->q.copy(tracks=q.tracks.map{t->t.copy(clips=t.clips.map{if(it.id=="b")clip("b",8000,24000,0,3000,3000) else it})})}
  val r=ClipDetails.setLength(p,"b",4000,false,MultitrackEdits.Ripple.OFF);val b=get(r.project,"b")
  assertTrue(b.fadeInFrames+b.fadeOutFrames<=4000);assertTrue(r.spoken,r.spoken.contains("fades were cut down"))
 }
 @Test fun lockedTrackRefusesAndSameValueChangesNothing(){
  assertThrows(IllegalArgumentException::class.java){ClipDetails.setLength(base(),"b",4000,false,MultitrackEdits.Ripple.ALL,setOf("t1"))}
  assertThrows(IllegalArgumentException::class.java){ClipDetails.setStart(base(),"b",1000,MultitrackEdits.Ripple.ALL,setOf("t1"))}
  val p=base();assertSame(p,ClipDetails.setLength(p,"b",8000,false,MultitrackEdits.Ripple.ALL).project);assertSame(p,ClipDetails.setStart(p,"b",24000,MultitrackEdits.Ripple.ALL).project)
 }
 @Test fun setStartMovesWithRippleRulesAndWarnsOnOverlap(){
  val r=ClipDetails.setStart(base(),"b",32000,MultitrackEdits.Ripple.ALL)
  assertEquals(32000L,get(r.project,"b").position);assertEquals(48000L,get(r.project,"c").position);assertTrue(r.spoken,r.spoken.contains("later by 1.000 seconds (1000 ms)"))
  val o=ClipDetails.setStart(base(MultitrackEdits.Ripple.OFF),"a",20000,MultitrackEdits.Ripple.OFF);assertTrue(o.spoken,o.spoken.contains("Warning: it overlaps 1 other clip"))
  assertThrows(IllegalArgumentException::class.java){ClipDetails.setStart(base(),"a",-1,MultitrackEdits.Ripple.ALL)}
 }
}
