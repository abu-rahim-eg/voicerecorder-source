package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
class MultitrackMixerTest {
 private val mono=MultitrackProject.Source("s","/mono.wav",20,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private fun project(tracks:List<MultitrackProject.Track>,sources:List<MultitrackProject.Source> = listOf(mono),master:Double=0.0)=MultitrackProject("Session",48000,sources,tracks,master)
 private fun clip(id:String="c",position:Long=2,frames:Long=4)=MultitrackProject.Clip(id,"s",3,frames,position)
 @Test fun timelineSourceOffsetsGapsOverlapAndBlockBoundariesAreExact() {
  val p=project(listOf(MultitrackProject.Track("t","Voice",listOf(clip(),clip("d",4,4)))))
  val calls=mutableListOf<Pair<Long,Int>>()
  val reader=MultitrackMixer.Reader{_,start,count->calls.add(start to count);FloatArray(count){(start+it).toFloat()}}
  val expected=floatArrayOf(0f,0f,0f,0f,3f,3f,4f,4f,8f,8f,10f,10f,5f,5f,6f,6f)
  assertArrayEquals(expected,MultitrackMixer.block(p,0,8,reader),0f)
  assertEquals(listOf(3L to 4,3L to 4),calls)
  val joined=MultitrackMixer.block(p,0,3,reader)+MultitrackMixer.block(p,3,5,reader)
  assertArrayEquals(expected,joined,0f)
 }
 @Test fun muteSoloBalanceAndGainsHaveExplicitStereoSemantics() {
  val stereo=mono.copy(id="st",reference="/stereo.wav",channels=2)
  val p=project(listOf(
   MultitrackProject.Track("a","Muted",listOf(clip()),muted=true),
   MultitrackProject.Track("b","Solo",listOf(clip("solo").copy(sourceId="st",position=0,gainDb=-6.020599913279624)),gainDb=-6.020599913279624,pan=1.0,solo=true),
   MultitrackProject.Track("c","Not solo",listOf(clip("unused")))
  ),listOf(mono,stereo),master=-6.020599913279624)
  val mixed=MultitrackMixer.block(p,0,4,MultitrackMixer.Reader{s,_,n->assertEquals("st",s.id);FloatArray(n*2){if(it%2==0)2f else 4f}})
  assertArrayEquals(FloatArray(8){if(it%2==0)0f else .5f},mixed,1e-6f)
 }
 @Test fun clipMuteAndUnpinnedSourcesNeverTriggerHiddenReads() {
  val p=project(listOf(MultitrackProject.Track("a","Voice",listOf(clip().copy(muted=true)))))
  assertTrue(MultitrackMixer.block(p,0,6,MultitrackMixer.Reader{_,_,_->fail();FloatArray(0)}).all{it==0f})
  try{MultitrackMixer.block(p.copy(sources=listOf(mono.copy(identity=null)),tracks=listOf(p.tracks[0].copy(clips=listOf(clip())))),0,6,MultitrackMixer.Reader{_,_,_->fail();FloatArray(0)});fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun badRangesBadPcmAndCancellationFailClosed() {
  val p=project(listOf(MultitrackProject.Track("a","Voice",listOf(clip()))))
  val reader=MultitrackMixer.Reader{_,_,n->FloatArray(n){1f}}
  for((start,count) in listOf(Long.MAX_VALUE to 1,0L to -1,0L to 8193,5L to 2))try{MultitrackMixer.block(p,start,count,reader);fail()}catch(_:IllegalArgumentException){}
  for(bad in listOf(FloatArray(0),FloatArray(4){Float.NaN}))try{MultitrackMixer.block(p,2,4,MultitrackMixer.Reader{_,_,_->bad});fail()}catch(_:IllegalArgumentException){}
  try{MultitrackMixer.block(p,2,4,reader){true};fail()}catch(_:CancellationException){}
  assertEquals(0,MultitrackMixer.block(p,6,0,reader).size)
 }
 @Test fun finiteOverrangeIsNotClippedButFloatOverflowIsRejected() {
  val p=project(listOf(MultitrackProject.Track("a","Voice",listOf(clip(),clip("d")))))
  assertTrue(MultitrackMixer.block(p,2,4,MultitrackMixer.Reader{_,_,n->FloatArray(n){.8f}}).all{it==1.6f})
  try{MultitrackMixer.block(p,2,4,MultitrackMixer.Reader{_,_,n->FloatArray(n){Float.MAX_VALUE}});fail()}catch(_:IllegalArgumentException){}
 }
}
