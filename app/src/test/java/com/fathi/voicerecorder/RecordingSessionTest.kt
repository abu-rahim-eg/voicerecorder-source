package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class RecordingSessionTest {
    @Test fun pauseExcludesElapsedTime() {
        var clock = 100L; val s = RecordingSession { clock }
        assertTrue(s.start()); clock += 1200; assertEquals(1200L,s.elapsedMs())
        assertTrue(s.togglePause()); clock += 6000; assertEquals(1200L,s.elapsedMs())
        assertTrue(s.togglePause()); clock += 800; assertEquals(2000L,s.elapsedMs())
        s.finish();clock+=1000;assertEquals(2000L,s.elapsedMs())
    }
    @Test fun cannotOverlapOrPauseIdle() {
        val s=RecordingSession { 0L };assertFalse(s.togglePause())
        assertTrue(s.start());assertFalse(s.start());s.finish();assertFalse(s.start())
        assertFalse(s.togglePause());s.complete();assertTrue(s.start())
    }
    @Test fun cancellationRetainedUntilCompletion() {
        val s=RecordingSession { 0L };s.start();s.togglePause();s.finish(true)
        assertTrue(s.cancelled);assertEquals(RecordingSession.State.FINISHING,s.state)
        s.finish(false);assertTrue(s.cancelled)
        s.complete();assertTrue(s.start());assertFalse(s.cancelled)
    }
    @Test fun clockCannotProduceNegativeActiveTime() {
        var clock=100L;val s=RecordingSession { clock };s.start();clock=50
        assertEquals(0L,s.elapsedMs());s.finish();assertEquals(0L,s.elapsedMs())
    }
    @Test fun pauseResumeDuringReadRejectsOldAudioEvenWhenRecordingAgain() {
        val s=RecordingSession { 0L };s.start();val old=s.boundary
        assertTrue(s.acceptsAudio(old));s.togglePause();s.togglePause()
        assertFalse(s.acceptsAudio(old));assertTrue(s.acceptsAudio(s.boundary))
        val active=s.boundary;s.finish();assertFalse(s.acceptsAudio(active))
    }
    @Test fun encodingFinishingFreezesClockAndRejectsPauseOrNewCapture() {
        var clock=0L;val s=RecordingSession { clock };assertTrue(s.start())
        clock=2500;s.finish();clock=9500
        assertEquals(2500L,s.elapsedMs());assertFalse(s.togglePause());assertFalse(s.start())
        assertFalse(s.acceptsAudio(s.boundary));s.complete();assertTrue(s.start())
    }
    @Test fun flacDeclaresOnly16BitPcmCaptureAndNoLossyBitrate() {
        assertEquals(listOf(16),Format.FLAC.bitDepths)
        assertTrue(Format.FLAC.bitRates.isEmpty());assertEquals("flac",Format.FLAC.ext)
        assertEquals(listOf(44100,48000),Format.FLAC.sampleRates)
        assertEquals(Format.FLAC,Format.valueOf("FLAC"))
    }
    @Test fun explicitCancelDuringFinishingIsStickyWithoutRestartingClock(){
        var clock=0L;val session=RecordingSession{clock};session.start();clock=2500;session.finish()
        assertFalse(session.cancelled);val boundary=session.boundary;clock=9000;session.finish(true)
        assertTrue(session.cancelled);assertEquals(boundary,session.boundary);assertEquals(2500L,session.elapsedMs())
        session.finish(false);assertTrue(session.cancelled);assertFalse(session.acceptsAudio(boundary))
        session.complete();assertTrue(session.start());assertFalse(session.cancelled)
    }
    @Test fun cancellingIdleSessionDoesNotCancelNextCapture(){
        val session=RecordingSession{0L};session.finish(true);assertFalse(session.cancelled)
        assertTrue(session.start());assertFalse(session.cancelled)
    }
}
