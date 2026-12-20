package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TrackPanelTest {
 private fun project():MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",1000000,8000,1,MultitrackProject.ContentIdentity(1000,"a".repeat(64)))
  val t1=MultitrackProject.Track("t1","Voice",listOf(MultitrackProject.Clip("a","s",0,16000,0),MultitrackProject.Clip("b","s",0,64000,40000)),gainDb=-3.0,pan=-0.25,muted=true)
  val t2=MultitrackProject.Track("t2","Music",listOf(MultitrackProject.Clip("c","s",0,8000,0)))
  return MultitrackProject("P",8000,listOf(src),listOf(t1,t2))
 }
 @Test fun detailsAndSummary(){
  val d=TrackPanel.details(project(),"t1",true)
  assertTrue(d.contains("Track 1 of 2: Voice"));assertTrue(d.contains("Volume: minus 3 decibels"));assertTrue(d.contains("Pan: left 25 percent"))
  assertTrue(d.contains("Mute: on"));assertTrue(d.contains("Movement lock: on"));assertTrue(d.contains("Clips: 2"));assertTrue(d.contains("Track length: 13 seconds"))
  assertTrue(TrackPanel.summary(project(),"t2",false).contains("Group: none"))
 }
 @Test fun duplicateCopiesClipsAndSettings(){
  var n=0;val p=TrackPanel.duplicate(project(),"t1","t9"){"x"+(n++)}
  assertEquals(listOf("t1","t9","t2"),p.tracks.map{it.id})
  val d=p.tracks[1];assertEquals("Voice copy",d.name);assertEquals(listOf("x0","x1"),d.clips.map{it.id});assertEquals(-3.0,d.gainDb,0.0);assertTrue(d.muted)
  assertEquals(p.tracks[0].clips.map{it.position},d.clips.map{it.position})
 }
 @Test fun pasteSettingsAndErrors(){
  val p=project();val s=TrackPanel.settingsOf(p,"t1");val q=TrackPanel.paste(p,s,setOf("t2"))
  assertEquals(-3.0,q.tracks[1].gainDb,0.0);assertEquals(-0.25,q.tracks[1].pan,0.0);assertTrue(q.tracks[1].muted);assertEquals(2,q.tracks[1].clips.size+1)
  assertTrue(runCatching{TrackPanel.paste(p,s,emptySet())}.isFailure);assertTrue(runCatching{TrackPanel.paste(p,s,setOf("zz"))}.isFailure)
 }
 @Test fun aloneAndRanges(){
  val a=TrackPanel.alone(project(),"t1");assertEquals(1,a.tracks.size);assertFalse(a.tracks[0].muted)
  assertEquals(-10.0,TrackPanel.setGain(project(),"t2",-10.0).tracks[1].gainDb,0.0)
  assertTrue(runCatching{TrackPanel.setGain(project(),"t2",13.0)}.isFailure)
  assertEquals(0.5,TrackPanel.setPan(project(),"t2",50.0).tracks[1].pan,1e-9)
  assertTrue(runCatching{TrackPanel.setPan(project(),"t2",101.0)}.isFailure)
 }
}
