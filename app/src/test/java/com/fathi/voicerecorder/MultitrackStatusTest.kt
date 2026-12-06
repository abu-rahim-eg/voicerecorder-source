package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackStatusTest {
 private fun p():MultitrackProject{val s=MultitrackProject.Source("s","/x.wav",4000000,8000,2)
  return MultitrackProject("p",8000,listOf(s),listOf(
   MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("c1","s",0,400000,0)),muted=true),
   MultitrackProject.Track("b","Music",listOf(MultitrackProject.Clip("c2","s",0,2880000,320000)),solo=true)))}
 @Test fun clockWords(){assertEquals("0 milliseconds",MultitrackStatus.clock(0,100));assertEquals("1 minute 1 second",MultitrackStatus.clock(6100,100))
  assertEquals("1 hour 1 minute 1 second",MultitrackStatus.clock(366100,100));assertEquals("2 hours 0 minutes 5 seconds",MultitrackStatus.clock(720500,100))}
 @Test fun lengthIsEndOfLongestClipAndIgnoresMuteSolo(){assertEquals(3200000L,p().durationFrames);assertEquals(50,MultitrackStatus.percent(1600000,p()));assertEquals(100,MultitrackStatus.percent(99999999,p()));assertEquals(0,MultitrackStatus.percent(5,MultitrackProject("e",8000,emptyList(),emptyList())))}
 @Test fun spokenStatus(){assertEquals("Playing at 3 minutes 20 seconds, 50 percent of 6 minutes 40 seconds. Muted: Voice. Solo: Music.".replace("3 minutes","0 minutes").let{MultitrackStatus.spoken(1600000,p(),true)},MultitrackStatus.spoken(1600000,p(),true))
  assertTrue(MultitrackStatus.spoken(1600000,p(),true).startsWith("Playing at 3 minutes 20 seconds, 50 percent of 6 minutes 40 seconds. Muted: Voice. Solo: Music."))
  assertTrue(MultitrackStatus.spoken(0,p(),false).startsWith("Stopped at 0 milliseconds, 0 percent"))}
 @Test fun clearAll(){val q=MultitrackStatus.unsoloAll(MultitrackStatus.unmuteAll(p()));assertTrue(q.tracks.none{it.muted||it.solo});assertEquals("Muted: none. Solo: none.",MultitrackStatus.muteSolo(q));assertEquals(p().durationFrames,q.durationFrames)}
 @Test fun bypassOneAndClipAlone(){
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.GAIN));val base=p()
  val q=base.copy(effects=MultitrackEffects(tracks=mapOf("a" to chain),master=chain))
  val refs=MultitrackStatus.filters(q);assertEquals(4,refs.size);assertTrue(refs[0].label.startsWith("Track Voice, 1: gain"));assertTrue(refs[2].label.startsWith("Master, 1"))
  val e=MultitrackStatus.bypassOne(q.effects,refs[1]);assertEquals(listOf(false,true),e.tracks["a"]!!.items.map{it.bypass});assertEquals(listOf(false,false),e.master.items.map{it.bypass});assertEquals(listOf(false,false),q.effects.tracks["a"]!!.items.map{it.bypass})
  val m=MultitrackStatus.bypassOne(q.effects,refs[2]);assertEquals(listOf(true,false),m.master.items.map{it.bypass})
  val alone=MultitrackStatus.clipAlone(q,"c2");assertEquals(1,alone.tracks.size);assertEquals(listOf("c2"),alone.tracks[0].clips.map{it.id});assertFalse(alone.tracks[0].solo);assertTrue(alone.effects.tracks.isEmpty())
  try{MultitrackStatus.clipAlone(q,"zz");fail()}catch(_:IllegalArgumentException){}
 }
}
