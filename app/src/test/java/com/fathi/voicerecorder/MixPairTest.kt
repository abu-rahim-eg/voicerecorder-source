package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** The start and the end of the mix in the multitrack bar. The mix begins at the start, the rendered file ends at the end,
 * and the loop lives inside the pair. */
class MixPairTest {
 private fun t() = MultitrackTransport(100, 10000, prerollFrames = 200, scrubFrames = 50)

 @Test fun theMixBeginsAtTheStartAndEndsAtTheEnd() {
  val t = t(); t.setMixStart(1000); t.setMixEnd(3000)
  assertEquals(1000L, t.mixStart); assertEquals(3000L, t.mixEnd)
  assertFalse(t.atMixEnd(2999)); assertTrue(t.atMixEnd(3000)); assertTrue(t.atMixEnd(3001))
 }

 @Test fun theCursorPlaybackAndScrubStayInsideThePair() {
  val t = t(); t.setMixStart(1000); t.setMixEnd(3000)
  t.moveCursor(500); assertEquals(1000L, t.cursor)
  t.moveCursor(9000); assertEquals(3000L, t.cursor)
  assertEquals(1000L, t.playFromStopWithPreroll())
  t.stop(9000); assertEquals(3000L, t.cursor)
  t.moveCursor(1075); assertEquals(1050L until 1100L, t.scrubWindow())
 }

 @Test fun thePairRefusesAValueOnTheWrongSideAndKeepsTheOldOne() {
  val t = t(); t.setMixStart(2000); t.setMixEnd(4000)
  assertEquals("The start must be before the end of the mix", refusal { t.setMixStart(4000) })
  assertEquals(2000L, t.mixStart)
  assertEquals("The end must be after the start of the mix", refusal { t.setMixEnd(2000) })
  assertEquals(4000L, t.mixEnd)
  assertEquals("The end must be after the start of the mix", refusal { t.setMixEnd(10001) })
  t.setMixEnd(10000); assertEquals(10000L, t.mixEnd)
  assertFalse("the whole project is not a bounded mix", t.atMixEnd(10000))
 }

 @Test fun theLoopIsPulledInsideThePair() {
  val t = t(); t.setLoopStart(500); t.setLoopEnd(2000)
  t.setMixStart(1000)
  assertEquals(1000L, t.loopStart); assertEquals(2000L, t.loopEnd)
  t.setMixEnd(1500)
  assertEquals(1000L, t.loopStart); assertEquals(1500L, t.loopEnd)
 }

 @Test fun aLoopWithNoRoomLeftIsCleared() {
  val t = t(); t.setLoopStart(500); t.setLoopEnd(1200); t.setLoop(true)
  assertTrue(t.loopOn)
  t.setMixStart(1200)
  assertNull(t.loopStart); assertNull(t.loopEnd); assertFalse(t.loopOn)
 }

 @Test fun aLoopEndOutsideThePairIsRefusedWithOneSentence() {
  val t = t(); t.setMixStart(1000); t.setMixEnd(3000)
  val said = refusal { t.setLoopStart(500) }
  assertEquals("The loop must stay between the start and the end of the mix", said)
  assertNull(t.loopStart)
  assertEquals("The loop must stay between the start and the end of the mix", refusal { t.setLoopEnd(3500) })
  assertNull(t.loopEnd)
  t.setLoopStart(1000); t.setLoopEnd(3000)
  assertEquals(1000L, t.loopStart); assertEquals(3000L, t.loopEnd)
 }

 @Test fun theRenderedFileBeginsAtTheStartAndEndsAtTheEnd() {
  // 10 seconds at 100 frames a second; a mix from 1 second to 3 seconds is 200 frames long, not 1000.
  assertEquals(1000L to 3000L, MixRegion.of(10000, 1000, 3000))
  assertEquals(2000L, MixRegion.of(10000, 1000, 3000)!!.let { it.second - it.first })
 }

 @Test fun withoutAPairTheWholeTimelineIsRendered() {
  assertEquals(0L to 10000L, MixRegion.of(10000, 0, -1))
  assertEquals(0L to 10000L, MixRegion.of(10000, 0, 0))
  assertEquals(1000L to 10000L, MixRegion.of(10000, 1000, -1))
  assertEquals(5000L to 10000L, MixRegion.of(10000, 5000, 99999))
  assertEquals(9999L to 10000L, MixRegion.of(10000, 20000, -1))
  assertNull(MixRegion.of(0, 0, -1))
 }

 private fun refusal(block: () -> Unit): String? = try { block(); null } catch (e: IllegalArgumentException) { e.message }
}
