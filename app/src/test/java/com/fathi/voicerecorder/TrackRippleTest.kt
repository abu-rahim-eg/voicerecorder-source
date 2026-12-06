package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TrackRippleTest {
 private fun f(ms:Long)=ms*8
 private fun project(mode:MultitrackEdits.Ripple,ra:Boolean?=null,rb:Boolean?=null):MultitrackProject {
  val src=MultitrackProject.Source("s","content://x",f(100000),8000,2)
  val a=MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("a1","s",0,f(1000),0),MultitrackProject.Clip("a2","s",0,f(1000),f(2000))),ripple=ra)
  val b=MultitrackProject.Track("b","Music",listOf(MultitrackProject.Clip("b1","s",0,f(1000),0),MultitrackProject.Clip("b2","s",0,f(1000),f(2500))),ripple=rb)
  return MultitrackProject("p",8000,listOf(src),listOf(a,b),ripple=mode)
 }
 private fun pos(p:MultitrackProject,id:String)=p.tracks.flatMap{it.clips}.first{it.id==id}.position
 @Test fun followingKeepsOldProjectBehaviour(){
  val all=MultitrackEdits.remove(project(MultitrackEdits.Ripple.ALL),"a1",MultitrackEdits.Ripple.ALL)
  assertEquals(f(1000),pos(all,"a2"));assertEquals(f(1500),pos(all,"b2"))
  val trackOnly=MultitrackEdits.remove(project(MultitrackEdits.Ripple.TRACK),"a1",MultitrackEdits.Ripple.TRACK)
  assertEquals(f(1000),pos(trackOnly,"a2"));assertEquals(f(2500),pos(trackOnly,"b2"))
  val off=MultitrackEdits.remove(project(MultitrackEdits.Ripple.OFF),"a1",MultitrackEdits.Ripple.OFF)
  assertEquals(f(2000),pos(off,"a2"));assertEquals(f(2500),pos(off,"b2"))
 }
 @Test fun trackOffStaysPutEvenWhenProjectIsAll(){
  val q=MultitrackEdits.remove(project(MultitrackEdits.Ripple.ALL,rb=false),"a1",MultitrackEdits.Ripple.ALL)
  assertEquals(f(1000),pos(q,"a2"));assertEquals(f(2500),pos(q,"b2"))
 }
 @Test fun trackOnShiftsEvenWhenProjectIsOff(){
  val q=MultitrackEdits.remove(project(MultitrackEdits.Ripple.OFF,rb=true),"a1",MultitrackEdits.Ripple.OFF)
  assertEquals(f(2000),pos(q,"a2"));assertEquals(f(1500),pos(q,"b2"))
 }
 @Test fun deleteRippleAndInsertSilenceUseTheTrackSetting(){
  val d=ClipEditing.deleteRipple(project(MultitrackEdits.Ripple.ALL,rb=false),MultitrackEdits.Selection(clips=setOf("a1"))).first
  assertEquals(f(1000),pos(d,"a2"));assertEquals(f(2500),pos(d,"b2"))
  var n=0
  val s=ClipEditing.insertSilence(project(MultitrackEdits.Ripple.ALL,ra=false),MultitrackEdits.Selection(),f(100),f(500),{"n"+(n++)})
  assertEquals(f(2000),pos(s,"a2"));assertEquals(f(3000),pos(s,"b2"))
 }
 @Test fun cycleGoesFollowOnOffFollow(){
  var p=project(MultitrackEdits.Ripple.ALL)
  p=TrackRipple.cycle(p,"a");assertEquals(true,p.tracks[0].ripple)
  p=TrackRipple.cycle(p,"a");assertEquals(false,p.tracks[0].ripple)
  p=TrackRipple.cycle(p,"a");assertNull(p.tracks[0].ripple);assertNull(p.tracks[1].ripple)
 }
 @Test fun speaksWhatMoved(){
  val b=project(MultitrackEdits.Ripple.ALL);val a=MultitrackEdits.remove(b,"a1",MultitrackEdits.Ripple.ALL)
  val t=TrackRipple.speak(b,a);assertTrue(t,t.contains("Ripple on Voice: 1 clip moved earlier by 1.000 seconds"));assertTrue(t,t.contains("Ripple on Music: 1 clip moved earlier by 1.000 seconds"))
  assertEquals("Ripple moved nothing",TrackRipple.speak(b,b))
 }
 @Test fun fileKeepsTrackRippleAndOldFilesStayVersion11(){
  val plain=MultitrackProjectFile.encode(project(MultitrackEdits.Ripple.ALL));assertEquals(11,plain[7].toInt())
  val p=project(MultitrackEdits.Ripple.TRACK,ra=true,rb=false);val bytes=MultitrackProjectFile.encode(p);assertEquals(12,bytes[7].toInt())
  assertEquals(p,MultitrackProjectFile.decode(bytes.inputStream()))
  assertEquals(project(MultitrackEdits.Ripple.ALL),MultitrackProjectFile.decode(plain.inputStream()))
 }
}
