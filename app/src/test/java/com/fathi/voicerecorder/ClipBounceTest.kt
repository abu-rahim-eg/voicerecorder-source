package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ClipBounceTest {
 private fun f(ms:Long)=ms*8
 private fun project():MultitrackProject {
  val s1=MultitrackProject.Source("s","content://x",f(100000),8000,2)
  val s2=MultitrackProject.Source("t","content://y",f(100000),8000,2)
  val a=MultitrackProject.Track("a","Voice #1",listOf(MultitrackProject.Clip("a1","s",0,f(1000),0),MultitrackProject.Clip("a2","s",f(500),f(2000),f(5000),gainDb=-3.0,fadeInFrames=f(100))),gainDb=2.0,muted=true)
  val b=MultitrackProject.Track("b","Music",listOf(MultitrackProject.Clip("b1","t",0,f(3000),0)))
  return MultitrackProject("p",8000,listOf(s1,s2),listOf(a,b),masterGainDb=-6.0)
 }
 @Test fun keepsOnlyThatClipAtTimeZero(){
  val q=ClipBounce.solo(project(),"a2")
  assertEquals(1,q.tracks.size);assertEquals(listOf("a2"),q.tracks[0].clips.map{it.id})
  assertEquals(0L,q.tracks[0].clips[0].position);assertEquals(f(2000),q.durationFrames)
  assertEquals(listOf("s"),q.sources.map{it.id});assertEquals(-3.0,q.tracks[0].clips[0].gainDb,0.0);assertEquals(f(100),q.tracks[0].clips[0].fadeInFrames)
  assertEquals(2.0,q.tracks[0].gainDb,0.0);assertFalse(q.tracks[0].muted);assertEquals(0.0,q.masterGainDb,0.0)
 }
 @Test fun pickNeedsExactlyOneClip(){
  val p=project()
  assertTrue(runCatching{ClipBounce.pick(p,MultitrackEdits.Selection())}.isFailure)
  assertTrue(runCatching{ClipBounce.pick(p,MultitrackEdits.Selection(clips=setOf("a1","b1")))}.isFailure)
  assertTrue(runCatching{ClipBounce.pick(p,MultitrackEdits.Selection(clips=setOf("zz")))}.isFailure)
  assertEquals("b1",ClipBounce.pick(p,MultitrackEdits.Selection(clips=setOf("b1"))))
 }
 @Test fun mutedClipIsRefused(){
  val p=project();val m=p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.map{if(it.id=="b1")it.copy(muted=true) else it})})
  assertTrue(runCatching{ClipBounce.solo(m,"b1")}.isFailure)
 }
 @Test fun fileNameIsSafe(){
  assertEquals("Clip_Voice__1_2_77.wav",ClipBounce.fileName(project(),"a2",77))
  assertTrue(ClipBounce.fileName(project(),"b1",5).matches(Regex("[A-Za-z0-9_]+\\.wav")))
 }
}
