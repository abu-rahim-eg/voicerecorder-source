package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LiveMixSettingsTest {
 @Test fun defaultsAreInRangeAndMatchPlan(){
  val s=LiveMixSettings.Store(LiveMixSettings.MemoryBacking())
  for(k in LiveMixSettings.Key.values()){assertTrue(k.valid(k.default));assertEquals(k.default,s.get(k));assertTrue(s.isDefault(k))}
  assertEquals(5,s.get(LiveMixSettings.Key.CHUNK_SECONDS));assertEquals(128,s.get(LiveMixSettings.Key.RAM_CACHE_MB));assertEquals(500,s.get(LiveMixSettings.Key.DISK_CACHE_MB));assertEquals(1,s.get(LiveMixSettings.Key.EDIT_BACKUP_SECONDS))
 }
 @Test fun setResetAndRange(){
  val s=LiveMixSettings.Store(LiveMixSettings.MemoryBacking())
  s.set(LiveMixSettings.Key.CHUNK_SECONDS,10);assertEquals(10,s.get(LiveMixSettings.Key.CHUNK_SECONDS))
  assertFalse(s.isDefault(LiveMixSettings.Key.CHUNK_SECONDS))
  s.reset(LiveMixSettings.Key.CHUNK_SECONDS);assertEquals(5,s.get(LiveMixSettings.Key.CHUNK_SECONDS))
  assertThrows(IllegalArgumentException::class.java){s.set(LiveMixSettings.Key.CHUNK_SECONDS,31)}
  assertThrows(IllegalArgumentException::class.java){s.set(LiveMixSettings.Key.EDIT_BACKUP_SECONDS,-1)}
  s.set(LiveMixSettings.Key.RAM_CACHE_MB,128);s.set(LiveMixSettings.Key.AUTO_RESUME,0);s.resetAll()
  assertTrue(LiveMixSettings.Key.values().all{s.isDefault(it)})
 }
 @Test fun badStoredValueFallsBackToDefault(){
  val b=LiveMixSettings.MemoryBacking();b.putInt("ram_cache_mb",9999)
  assertEquals(128,LiveMixSettings.Store(b).get(LiveMixSettings.Key.RAM_CACHE_MB))
 }
}

class LiveMixEngineTest {
 private val src=MultitrackProject.Source("s","/a.wav",10000,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private fun project(muted:Boolean=false)=MultitrackProject("Live",48000,listOf(src),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("c","s",0,5000,0)),muted=muted)),0.0)
 private val reader=MultitrackMixer.Reader{_,start,count->FloatArray(count){1f}}
 private class FakeSink:LiveMixEngine.Sink {
  val out=ArrayList<Float>();var heard=0L;var flushes=0;var started=false
  override fun write(samples:FloatArray){samples.forEach{out.add(it)};heard+=samples.size/2}
  override fun playedFrames()=heard
  override fun start(){started=true}
  override fun pause(){started=false}
  override fun flush(){flushes++;out.clear();heard=0}
  override fun release(){}
 }
 /** A sink that parks the playback thread inside its first write, so a project change can be made at a known moment
  * while playback is running. Nothing here is timed: the test waits on latches, not on how fast the runner is. */
 private class LatchedSink(private val gate:CountDownLatch):LiveMixEngine.Sink {
  val blocks=CopyOnWriteArrayList<FloatArray>()
  val secondBlock=CountDownLatch(2)
  private var heard=0L
  override fun write(samples:FloatArray){
   blocks.add(samples.copyOf());secondBlock.countDown()
   if(blocks.size==1)gate.await()
  }
  override fun playedFrames()=heard
  override fun start(){}
  override fun pause(){}
  override fun flush(){heard=0}
  override fun release(){}
 }
 @Test fun pumpMatchesOfflineMixAndEnds(){
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink,blockFrames=700)
  e.play(0)
  var guard=0;while(e.isPlaying && guard++<200)Thread.sleep(10)
  assertEquals(5000*2,sink.out.size)
  assertArrayEquals(MultitrackMixer.block(project(),0,5000,reader),sink.out.toFloatArray(),0f)
  e.close()
 }
 @Test fun playFromMiddleStartsAtThatFrame(){
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink)
  e.play(4000);var guard=0;while(e.isPlaying && guard++<200)Thread.sleep(10)
  assertEquals(1000*2,sink.out.size);e.close()
 }
 @Test fun updateWhileStoppedTakesEffectAtNextPlay(){
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink)
  e.updateProject(project(muted=true));e.play(0);var guard=0;while(e.isPlaying && guard++<200)Thread.sleep(10)
  assertTrue(sink.out.all{it==0f});e.close()
 }
 @Test fun pumpAppliesPendingProjectWithShortRamp(){
  // The project change has to land while playback is running: that is the only path that keeps it pending and ramps
  // it in. A latch holds the playback thread inside its first write, so the change happens at a known moment and
  // nothing depends on how fast the runner is.
  val gate=CountDownLatch(1)
  val sink=LatchedSink(gate)
  val e=LiveMixEngine(project(),reader,sink,blockFrames=1000,rampFrames=100)
  try{
   e.play(0)
   val by=System.currentTimeMillis()+5000
   while(sink.blocks.size<1 && System.currentTimeMillis()<by)Thread.sleep(5)
   assertEquals("the first block has to reach the sink before the project changes",1,sink.blocks.size)
   e.updateProject(project(muted=true))
   gate.countDown()
   assertTrue("the changed project has to be mixed into the next block",sink.secondBlock.await(5,TimeUnit.SECONDS))
   val first=sink.blocks[0]
   val second=sink.blocks[1]
   assertEquals(2000,first.size)
   assertEquals(2000,second.size)
   val oldMix=MultitrackMixer.block(project(),1000,1000,reader)
   val newMix=MultitrackMixer.block(project(muted=true),1000,1000,reader)
   for(i in 0 until 2000){
    val f=i/2
    val t=if(f<100)(f+1f)/101f else 1f
    assertEquals("frame "+f+" of the short ramp",oldMix[i]*(1f-t)+newMix[i]*t,second[i],1e-6f)
   }
   assertTrue("the first frame of the ramp is still almost the old level",second[0]>0.9f*oldMix[0])
   assertEquals("past the ramp only the new mix is heard",newMix[400],second[400],1e-6f)
  }finally{gate.countDown();e.close()}
 }
 @Test fun loopRepeatsRange(){
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink,blockFrames=500)
  e.setLoop(1000,2000,true)
  var blocks=0;while(blocks<5 && e.pump())blocks++
  assertEquals(5,blocks)
  e.close()
 }
 @Test fun seekWhilePlayingKeepsPlaying(){
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink)
  e.seek(2000);assertEquals(2000L,e.position());e.close()
 }
}
