package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class PreviewTransportTest {
    @Test fun beforeAfterKeepsSharedPositionAndPlayIntent() {
        val transport=PreviewTransport(10000)
        transport.seekTo(4300);transport.play()
        assertFalse(transport.select(PreviewTransport.Side.PROCESSED))
        val render=transport.beginRender();assertTrue(transport.rendered(render,10000))
        assertTrue(transport.select(PreviewTransport.Side.PROCESSED))
        assertEquals(4300L,transport.view().positionMs);assertTrue(transport.view().playRequested)
        assertTrue(transport.select(PreviewTransport.Side.ORIGINAL));assertEquals(4300L,transport.view().positionMs)
        assertTrue(transport.view().canApply)
    }
    @Test fun changingSettingsNeverKeepsOldProcessedResultPlayable() {
        val transport=PreviewTransport(10000)
        val first=transport.beginRender();transport.rendered(first,10000)
        transport.select(PreviewTransport.Side.PROCESSED);transport.seekTo(3000);transport.play()
        val second=transport.beginRender()
        assertEquals(PreviewTransport.Side.ORIGINAL,transport.view().side)
        assertTrue(transport.view().playRequested);assertFalse(transport.view().canApply)
        assertFalse(transport.select(PreviewTransport.Side.PROCESSED))
        assertFalse(transport.rendered(first,10000));assertFalse(transport.failed(first,"stale error"))
        assertTrue(transport.rendered(second,10000));assertEquals(3000L,transport.view().positionMs)
    }
    @Test fun mismatchedDurationIsNotReadyOrApplicable() {
        val transport=PreviewTransport(10000);val render=transport.beginRender()
        for (duration in listOf(0L,9999L,10001L)) {
            try { transport.rendered(render,duration);fail("must reject incomplete or misaligned render") }
            catch (_:IllegalArgumentException) {}
            assertFalse(transport.view().canApply)
        }
        assertTrue(transport.rendered(render,10000));assertFalse(transport.rendered(render,10000))
    }
    @Test fun failureKeepsOriginalAndRequiresNewRender() {
        val transport=PreviewTransport(10000);val render=transport.beginRender()
        assertTrue(transport.failed(render,"Preview failed"));assertFalse(transport.view().canApply)
        assertEquals("Preview failed",transport.view().issue);assertFalse(transport.rendered(render,10000))
        assertTrue(transport.select(PreviewTransport.Side.ORIGINAL));transport.play();assertTrue(transport.view().playRequested)
        val replacement=transport.beginRender();assertNull(transport.view().issue)
        assertTrue(transport.rendered(replacement,10000))
    }
    @Test fun seekingAndLoopUseTheSameCompleteTimeline() {
        val transport=PreviewTransport(10000)
        transport.seekTo(-1);assertEquals(0L,transport.view().positionMs)
        transport.playbackPosition(20000);assertEquals(10000L,transport.view().positionMs)
        transport.play();assertEquals(0L,transport.view().positionMs)
        transport.ended();assertEquals(10000L,transport.view().positionMs);assertFalse(transport.view().playRequested)
        transport.setLoop(true);transport.play();transport.ended()
        assertEquals(0L,transport.view().positionMs);assertTrue(transport.view().playRequested)
        transport.pause();assertFalse(transport.view().playRequested)
    }
    @Test fun closingRevokesPendingAndApplicablePreview() {
        val transport=PreviewTransport(10000);transport.beginRender();transport.close()
        assertFalse(transport.view().canApply);assertFalse(transport.view().playRequested)
        try { transport.beginRender();fail("closed session") } catch (_:IllegalStateException) {}
        try { transport.play();fail("closed session") } catch (_:IllegalStateException) {}
    }
}
