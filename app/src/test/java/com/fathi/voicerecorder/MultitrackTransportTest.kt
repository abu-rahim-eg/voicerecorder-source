package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackTransportTest {
 private fun t()=MultitrackTransport(100,10000,prerollFrames=200,scrubFrames=50)
 @Test fun stopKeepsCursorWhereItStoppedAndPrerollStartsEarlier(){val t=t();t.moveCursor(500);assertEquals(500L,t.playFromCursor());t.stop(3000);assertEquals(3000L,t.cursor);assertFalse(t.playing)
  assertEquals(2800L,t.playFromStopWithPreroll());assertTrue(t.playing);t.stop(100);assertEquals(0L,t.playFromStopWithPreroll())}
 @Test fun cursorIsClamped(){val t=t();t.moveCursor(-5);assertEquals(0L,t.cursor);t.moveCursor(99999);assertEquals(10000L,t.cursor)}
 @Test fun loopWrapsAtEndOnlyWhenOn(){val t=t();t.setLoopStart(1000);t.setLoopEnd(2000);assertNull(t.nextJump(2500));t.setLoop(true);assertNull(t.nextJump(1999));assertEquals(1000L,t.nextJump(2000))
  t.clearLoop();assertNull(t.nextJump(2500))}
 @Test fun loopNeedsBothEndsInOrder(){val t=t();try{t.setLoop(true);fail()}catch(_:IllegalArgumentException){};t.setLoopStart(500);try{t.setLoopEnd(500);fail()}catch(_:IllegalArgumentException){};t.setLoopEnd(900);try{t.setLoopStart(900);fail()}catch(_:IllegalArgumentException){}}
 @Test fun scrubWindowIsShortAndInside(){val t=t();t.moveCursor(0);assertEquals(0L until 50L,t.scrubWindow());t.moveCursor(10000);assertEquals(9975L until 10000L,t.scrubWindow());t.moveCursor(5000);assertEquals(4975L until 5025L,t.scrubWindow())}
 @Test fun msConversion(){val t=t();assertEquals(1500L,t.toMs(150));assertEquals(150L,t.toFrame(1500))}
}
