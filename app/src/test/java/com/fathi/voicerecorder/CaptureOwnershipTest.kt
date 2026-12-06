package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.*

class CaptureOwnershipTest {
 @Test fun activeCalibrationBlocksStartUntilReleased(){val s=RecordingSession{0};val o=CaptureOwnership(s);assertTrue(o.claimCalibration());assertFalse(o.claimCalibration());try{o.startRecording();fail()}catch(_:IllegalStateException){};assertEquals(RecordingSession.State.IDLE,s.state);o.releaseCalibration();assertTrue(o.startRecording());assertFalse(o.claimCalibration());s.finish();assertFalse(o.claimCalibration());s.complete();assertTrue(o.claimCalibration())}
 @Test fun simultaneousCalibrationAndRecordStartCannotBothWin(){repeat(100){val s=RecordingSession{0};val o=CaptureOwnership(s);val start=CountDownLatch(1);val pool=Executors.newFixedThreadPool(2)
  try{val c=pool.submit<Boolean>{start.await();o.claimCalibration()};val r=pool.submit<Boolean>{start.await();try{o.startRecording()}catch(_:IllegalStateException){false}};start.countDown();val calibration=c.get(2,TimeUnit.SECONDS);val recording=r.get(2,TimeUnit.SECONDS);assertTrue(calibration xor recording);assertEquals(recording,s.state==RecordingSession.State.RECORDING)}finally{pool.shutdownNow()}}}
}
