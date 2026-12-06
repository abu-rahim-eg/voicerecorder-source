package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class LiveListenTest {
 private val src=MultitrackProject.Source("s","/a.wav",10000,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN))
 private val p=MultitrackProject("L",48000,listOf(src),listOf(MultitrackProject.Track("t","V",listOf(MultitrackProject.Clip("c","s",0,5000,0)))),0.0,effects=MultitrackEffects(tracks=mapOf("t" to chain)))
 @Test fun checkedKeepsFilters(){assertSame(p,LiveListen.effective(p,true,emptySet()))}
 @Test fun uncheckedRemovesAllFiltersAndWinsOverBypass(){
  val e=LiveListen.effective(p,false,setOf(chain.items.single().id))
  assertTrue(e.effects.isEmpty);assertEquals(p.tracks,e.tracks)
 }
 @Test fun bypassOnlyMarksChosenFilter(){
  val e=LiveListen.effective(p,true,setOf(chain.items.single().id))
  assertTrue(e.effects.tracks.getValue("t").items.single().bypass)
  assertFalse(p.effects.tracks.getValue("t").items.single().bypass)
 }
 @Test fun originalProjectIsNeverChanged(){
  val before=p.toString();LiveListen.effective(p,false,emptySet());assertEquals(before,p.toString())
 }
}
