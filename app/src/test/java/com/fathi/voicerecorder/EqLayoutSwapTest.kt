package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** Changing the band count publishes a new list instead of emptying the old one, so nothing that reads the
 *  equalizer while it changes can catch it holding no bands. */
class EqLayoutSwapTest {
 @Test fun redistributingPublishesANewListAndLeavesTheOldOneWhole(){
  val engine=EqEngine(); val before=engine.bands
  engine.redistribute(8)
  assertNotSame("Redistribute must publish a new list, not empty the live one",before,engine.bands)
  assertEquals("The list a reader already held must keep its bands",EqEngine.DEFAULT_BANDS,before.size)
  assertEquals(8,engine.bands.size)
  assertTrue(engine.bands.all{it.id in 1..8})
 }
 @Test fun addingABandPublishesANewList(){
  val engine=EqEngine(); val before=engine.bands; val added=engine.addBand()
  assertNotSame(before,engine.bands)
  assertEquals(EqEngine.DEFAULT_BANDS,before.size)
  assertEquals(EqEngine.DEFAULT_BANDS+1,engine.bands.size)
  assertTrue(engine.bands.any{it===added})
 }
 @Test fun removingABandPublishesANewList(){
  val engine=EqEngine(); val before=engine.bands; val victim=engine.bands[3].id
  engine.removeBand(victim)
  assertNotSame(before,engine.bands)
  assertEquals(EqEngine.DEFAULT_BANDS,before.size)
  assertEquals(EqEngine.DEFAULT_BANDS-1,engine.bands.size)
  assertEquals((1..engine.bands.size).toList(),engine.bands.map{it.id})
 }
}
