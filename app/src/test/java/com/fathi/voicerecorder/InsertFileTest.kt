package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class InsertFileTest {
 private val R=8000
 private fun src(id:String,frames:Long)=MultitrackProject.Source(id,"/"+id+".wav",frames,R,1)
 private fun clip(id:String,s:String,frames:Long,pos:Long)=MultitrackProject.Clip(id,s,0,frames,pos)
 /** Track Voice with a at 0..2s, b at 3..5s. */
 private fun base(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.TRACK,trackRipple:Boolean?=null):MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a","s1",16000,0),clip("b","s1",16000,24000)),ripple=trackRipple)
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m","s1",16000,24000)))
  return MultitrackProject("p",R,listOf(src("s1",100000)),listOf(v,m),ripple=ripple)
 }
 private fun withFile(p:MultitrackProject,id:String,frames:Long,name:String):MultitrackProject =
  p.copy(sources=p.sources+src("n"+id,frames),tracks=p.tracks+MultitrackProject.Track("tn"+id,name,listOf(clip("cn"+id,"n"+id,frames,0))))
 private var n=0
 private fun nid()="x"+(n++)
 private fun pos(p:MultitrackProject,id:String)=p.tracks.flatMap{it.clips}.single{it.id==id}.position
 @Test fun pushSplitsClipUnderCursorAndMovesLater(){
  val b=base();val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,"t1",8000,true,::nid)
  assertEquals(8000L,pos(r.project,"cn1"));assertEquals(16000L,r.end)
  assertEquals(32000L,pos(r.project,"b"));assertEquals(24000L,pos(r.project,"m"))
  assertEquals(4,r.project.tracks.single{it.id=="t1"}.clips.size)
 }
 @Test fun overlayMovesNothing(){
  val b=base();val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,"t1",24000,false,::nid)
  assertEquals(24000L,pos(r.project,"b"));assertEquals(24000L,pos(r.project,"cn1"));assertEquals(1,r.overlaid);assertEquals(0,r.moved)
 }
 @Test fun endOfProjectGrowsLength(){
  val b=base();val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,"t1",b.durationFrames,true,::nid)
  assertEquals(b.durationFrames+8000,r.project.durationFrames);assertEquals(0,r.moved)
 }
 @Test fun severalFilesChain(){
  val b=base();var a=withFile(b,"1",8000,"One");a=withFile(a,"2",4000,"Two")
  val r=InsertFile.place(b,a,"t1",0,true,::nid)
  assertEquals(0L,pos(r.project,"cn1"));assertEquals(8000L,pos(r.project,"cn2"));assertEquals(12000L,r.end)
  assertEquals(36000L,pos(r.project,"b"))
 }
 @Test fun noSelectedTrackMakesNewTrackNamedAfterFile(){
  val b=base();val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,null,4000,false,::nid)
  assertEquals(3,r.project.tracks.size);assertEquals("Take",r.trackName);assertEquals(4000L,pos(r.project,"cn1"))
 }
 @Test fun trackOverrideAndProjectAllDecideWhoIsPushed(){
  val b=base(MultitrackEdits.Ripple.ALL);val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,"t1",0,true,::nid)
  assertEquals(32000L,pos(r.project,"m"))
  val b2=base(MultitrackEdits.Ripple.ALL).let{it.copy(tracks=it.tracks.map{t->if(t.id=="t2")t.copy(ripple=false) else t})}
  val r2=InsertFile.place(b2,withFile(b2,"1",8000,"Take"),"t1",0,true,::nid);assertEquals(24000L,pos(r2.project,"m"))
 }
 @Test fun defaultPushFollowsRipple(){
  assertTrue(InsertFile.defaultPush(base(MultitrackEdits.Ripple.TRACK),"t1"));assertFalse(InsertFile.defaultPush(base(MultitrackEdits.Ripple.OFF),"t1"))
  assertTrue(InsertFile.defaultPush(base(MultitrackEdits.Ripple.OFF,true),"t1"));assertFalse(InsertFile.defaultPush(base(MultitrackEdits.Ripple.TRACK,false),"t1"))
 }
 @Test fun lockedAndFadeRefused(){
  val b=base();val a=withFile(b,"1",8000,"Take")
  assertThrows(IllegalArgumentException::class.java){InsertFile.place(b,a,"t1",0,true,::nid,setOf("t1"))}
  val f=b.copy(tracks=b.tracks.map{t->if(t.id=="t1")t.copy(clips=t.clips.map{c->if(c.id=="a")c.copy(fadeInFrames=100) else c}) else t})
  assertThrows(IllegalArgumentException::class.java){InsertFile.place(f,withFile(f,"1",8000,"Take"),"t1",8000,true,::nid)}
 }
 @Test fun targetTrackRules(){
  val b=base()
  assertEquals("t1",InsertFile.targetTrack(b,MultitrackEdits.Selection(tracks=setOf("t1"))))
  assertEquals("t2",InsertFile.targetTrack(b,MultitrackEdits.Selection(clips=setOf("m"))))
  assertNull(InsertFile.targetTrack(b,MultitrackEdits.Selection()));assertNull(InsertFile.targetTrack(b,MultitrackEdits.Selection(tracks=setOf("t1","t2"))))
 }
 @Test fun speakMentionsPushAndEnd(){
  val b=base();val a=withFile(b,"1",8000,"Take");val r=InsertFile.place(b,a,"t1",8000,true,::nid)
  val s=InsertFile.speak(r,listOf("Take"),R);assertTrue(s,s.contains("Inserted Take, 1 second, on Voice, from 1 second to 2 seconds"));assertTrue(s.contains("pushed later"))
 }
}
