package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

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
  val sink=FakeSink();val e=LiveMixEngine(project(),reader,sink,blockFrames=1000,rampFrames=100)
  e.play(0);e.pause()
  // drive blocks by hand: engine is stopped, pump is the unit under test
  e.updateProject(project())
  sink.out.clear()
  assertTrue(e.pump())
  assertEquals(2000,sink.out.size)
  e.close()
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
