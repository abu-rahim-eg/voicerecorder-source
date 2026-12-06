package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class CaptureTailGuardTest {
 @Test fun captureFailureStillDrainsAcceptedTailExactlyOnce(){val g=CaptureTailGuard();var written=0;try{throw IllegalStateException("capture") }catch(_:IllegalStateException){g.drain(false){g.write{written+=17}}};g.drain(false){written+=100};assertEquals(17,written)}
 @Test fun failedSinkIsNeverRetriedEvenIfPartialWriteOccurred(){val g=CaptureTailGuard();var written=0;try{g.write{written+=3;throw java.io.IOException("disk")}}catch(_:java.io.IOException){};g.drain(false){written+=100};assertEquals(3,written);assertTrue(g.sinkFailed)}
 @Test fun cancellationDiscardsTailAndDrainFailureCannotRunTwice(){val a=CaptureTailGuard();var count=0;a.drain(true){count++};a.drain(false){count++};assertEquals(0,count);val b=CaptureTailGuard();try{b.drain(false){count++;throw IllegalStateException()}}catch(_:IllegalStateException){};b.drain(false){count++};assertEquals(1,count)}
 @Test fun automaticNotificationNeverUsesWallClockChronometer(){assertFalse(CaptureNotificationTiming.chronometer(true,false));assertFalse(CaptureNotificationTiming.chronometer(true,true));assertTrue(CaptureNotificationTiming.chronometer(false,false));assertFalse(CaptureNotificationTiming.chronometer(false,true));assertEquals("Automatic capture waiting for threshold. Saved: 5 seconds",CaptureNotificationTiming.text(true,true,false,5999));assertEquals("Paused at 5 seconds",CaptureNotificationTiming.text(true,true,true,5999))}
}
