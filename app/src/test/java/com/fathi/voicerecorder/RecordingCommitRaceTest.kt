package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

class RecordingCommitRaceTest {
 @Test fun pausedOrFinishedReadCannotCommitAfterBoundary(){val s=RecordingSession{0};s.start();val old=s.boundary;s.togglePause();var writes=0;assertFalse(s.commitAudio(old){writes++});s.togglePause();assertFalse(s.commitAudio(old){writes++});val current=s.boundary;assertTrue(s.commitAudio(current){writes++});s.finish();assertFalse(s.commitAudio(current){writes++});assertEquals(1,writes)}
 @Test fun pauseWaitsUntilAdmittedBlockCompletesAndThenRejectsItsGeneration(){val s=RecordingSession{0};s.start();val boundary=s.boundary;val entered=CountDownLatch(1);val release=CountDownLatch(1);val pauseStarted=CountDownLatch(1);val pauseDone=AtomicBoolean(false);val pool=Executors.newFixedThreadPool(2)
  try {val writer=pool.submit<Boolean>{s.commitAudio(boundary){entered.countDown();check(release.await(2,TimeUnit.SECONDS))}};assertTrue(entered.await(2,TimeUnit.SECONDS));val pauser=pool.submit{pauseStarted.countDown();s.togglePause();pauseDone.set(true)};assertTrue(pauseStarted.await(2,TimeUnit.SECONDS));assertFalse(pauseDone.get());release.countDown();assertTrue(writer.get(2,TimeUnit.SECONDS));pauser.get(2,TimeUnit.SECONDS);assertTrue(pauseDone.get());assertEquals(RecordingSession.State.PAUSED,s.state);assertFalse(s.commitAudio(boundary){fail()})}finally{release.countDown();pool.shutdownNow()}}
 @Test fun cancelDuringPendingReadRejectsItsAudio(){val s=RecordingSession{0};s.start();val boundary=s.boundary;s.finish(true);assertTrue(s.cancelled);assertFalse(s.commitAudio(boundary){fail()});s.complete();assertFalse(s.commitAudio(boundary){fail()});s.start();assertFalse(s.commitAudio(boundary){fail()})}
 @Test fun sinkExceptionReleasesLifecycleLock(){val s=RecordingSession{0};s.start();try{s.commitAudio(s.boundary){throw java.io.IOException()};fail()}catch(_:java.io.IOException){};assertTrue(s.togglePause());assertEquals(RecordingSession.State.PAUSED,s.state)}
}
