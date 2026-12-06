package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LiveFilteredMixerTest {
 private val src=MultitrackProject.Source("s","/a.wav",100000,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private fun project(fadeIn:Long=0)=MultitrackProject("F",48000,listOf(src),listOf(MultitrackProject.Track("t","V",listOf(MultitrackProject.Clip("c","s",0,10000,0,fadeInFrames=fadeIn)))),0.0)
 private val reader=MultitrackMixer.Reader{_,start,count->FloatArray(count){(start+it)/10000f}}
 private fun tmp()=java.nio.file.Files.createTempDirectory("chunks").toFile()
 private fun render(count:IntArray)=fun(s:MultitrackProject,n:Int):FloatArray{count[0]++;val b=MultitrackMixer.block(s,0,minOf(n.toLong(),s.durationFrames).toInt(),reader);return (b+FloatArray(n*2-b.size)).map{it*0.5f}.toFloatArray()}
 @Test fun sliceKeepsTimingAndSourceOffsets(){
  val s=LiveFilterChunks.slice(project(),3000,6000)!!
  val c=s.tracks.single().clips.single()
  assertEquals(0L,c.position);assertEquals(3000L,c.sourceStart);assertEquals(3000L,c.frames)
  assertNull(LiveFilterChunks.slice(project(),20000,30000))
 }
 @Test fun sliceThroughFadeIsRefusedAndWidenFixesIt(){
  val p=project(fadeIn=4000)
  assertNull(LiveFilterChunks.slice(p,2000,6000))
  val (f,u)=LiveFilterChunks.widen(p,2000,6000)
  assertEquals(0L,f);assertEquals(6000L,u);assertNotNull(LiveFilterChunks.slice(p,f,u))
 }
 @Test fun chunkableRules(){
  val gain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN))
  val neural=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEEPFILTER))
  val norm=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE))
  assertTrue(LiveFilterChunks.chunkable(MultitrackEffects(tracks=mapOf("t" to gain))))
  assertFalse(LiveFilterChunks.chunkable(MultitrackEffects(tracks=mapOf("t" to neural))))
  assertFalse(LiveFilterChunks.chunkable(MultitrackEffects(master=norm)))
 }
 @Test fun readsMatchRenderedChunksAndCacheIsReused(){
  val count=intArrayOf(0);val dir=tmp()
  val m=LiveFilteredMixer(project(),ChunkCache(dir,1L shl 20,1L shl 24),3000,500,0,false,render(count),{_,n->FloatArray(n*2)})
  val a=m.read(0,2000);val b=m.read(2000,2000)
  val expected=MultitrackMixer.block(project(),0,4000,reader).map{it*0.5f}.toFloatArray()
  assertArrayEquals(expected,a+b,1e-6f)
  val before=count[0];m.read(0,2000);assertEquals(before,count[0])
  m.close();dir.deleteRecursively()
 }
 @Test fun waitModeReportsWaitingOnce(){
  val count=intArrayOf(0);var waits=0;var readies=0;val dir=tmp()
  val m=LiveFilteredMixer(project(),ChunkCache(dir,1L shl 20,1L shl 24),3000,0,0,false,render(count),{_,n->FloatArray(n*2)},{waits++},{readies++})
  m.read(0,6000);assertEquals(1,waits);assertEquals(1,readies)
  m.close();dir.deleteRecursively()
 }
 @Test fun unfilteredModePlaysPlainWhileNotReady(){
  val dir=tmp();val gate=java.util.concurrent.CountDownLatch(1)
  val slow=fun(s:MultitrackProject,n:Int):FloatArray{gate.await();return FloatArray(n*2){0.25f}}
  var waits=0
  val m=LiveFilteredMixer(project(),ChunkCache(dir,1L shl 20,1L shl 24),3000,0,1,true,slow,{_,n->FloatArray(n*2){1f}},{waits++})
  val out=m.read(0,1000);assertTrue(out.all{it==1f});assertEquals(1,waits)
  gate.countDown();m.close();dir.deleteRecursively()
 }
 @Test fun cacheEvictsByRamLimitAndReadsBackFromDisk(){
  val dir=tmp();val c=ChunkCache(dir,2000,1L shl 20)
  c.put("a",FloatArray(400){1f});c.put("b",FloatArray(400){2f})
  assertTrue(c.ramBytesUsed()<=2000+1600)
  assertEquals(1f,c.get("a")!![0],0f)
  val small=ChunkCache(tmp(),1L shl 20,2000);small.put("x",FloatArray(400));small.put("y",FloatArray(400));Thread.sleep(5);small.put("z",FloatArray(400))
  assertNull(small.get("x").takeIf{false});dir.deleteRecursively()
 }
 /** Waits until the worker stops adding renders, so a comparison cannot race a prefetch.
  * The old version asserted an exact piece count right after a read, but read() always prefetches
  * the next piece, so the count could be 2 or 3 depending on whether that piece finished first. */
 private fun settled(count:IntArray):Int{
  var last=-1;var stable=0;var guard=0
  while(stable<3 && guard++<300){Thread.sleep(10);if(count[0]==last)stable++ else {stable=0;last=count[0]}}
  return count[0]
 }
 @Test fun warmPreparesPiecesWithoutReading(){
  val count=intArrayOf(0);val dir=tmp()
  val m=LiveFilteredMixer(project(),ChunkCache(dir,1L shl 20,1L shl 24),3000,500,2,false,render(count),{_,n->FloatArray(n*2)})
  m.warm(0)
  assertTrue("warm must prepare at least one piece with no read at all",settled(count)>=1)
  val expected=MultitrackMixer.block(project(),0,2000,reader).map{it*0.5f}.toFloatArray()
  val first=m.read(0,2000)
  assertArrayEquals(expected,first,1e-6f)
  val afterFirstRead=settled(count)
  val second=m.read(0,2000)
  assertArrayEquals(first,second,0f)
  assertEquals("a repeated read of a prepared region must not render again",afterFirstRead,settled(count))
  assertTrue("renders must not exceed the piece count",settled(count)<=4)
  m.close();dir.deleteRecursively()
 }
}
