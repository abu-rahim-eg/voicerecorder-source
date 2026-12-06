package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class PreviewReplacementTest {
 @Test fun newerOfferReplacesPendingAndAdoptsOnce() {val queue=PreviewReplacement<Int>();val seen=mutableListOf<Int>();queue.offer(1);queue.offer(2);queue.adopt {seen.add(it)};queue.adopt {seen.add(it)};assertEquals(listOf(2),seen)}
 @Test fun invalidationPreventsOldOutputAdoption() {val queue=PreviewReplacement<Int>();var original=false;queue.offer(1);queue.invalidate {original=true};queue.adopt {fail("Stale result")};assertTrue(original);queue.offer(2);queue.adopt {assertEquals(2,it)}}
 @Test fun pendingChangeDoesNotInventPauseSeekOrLoopReset() {val transport=PreviewTransport(10000);val r=transport.beginRender();transport.rendered(r,10000);transport.select(PreviewTransport.Side.PROCESSED);transport.seekTo(2345);transport.setLoop(true);transport.play();transport.beginRender();val v=transport.view();assertEquals(2345,v.positionMs);assertTrue(v.playRequested);assertTrue(v.loop);assertFalse(v.canApply);assertEquals(PreviewTransport.Side.ORIGINAL,v.side)}
 @Test fun supersededAndInvalidatedResourcesReturnToOwnerExactlyOnce() {val q=PreviewReplacement<Int>();assertNull(q.offer(1));assertEquals(1,q.offer(2));assertEquals(2,q.invalidate());assertNull(q.invalidate());q.offer(3);q.adopt {assertEquals(3,it)};assertNull(q.invalidate())}
 @Test fun closeReturnsPendingOnceAndRejectsLateOffers() {
  val q=PreviewReplacement<Int>();q.offer(1);assertEquals(1,q.close());assertNull(q.close())
  try {q.offer(2);fail()} catch(_:IllegalStateException) {}
  q.adopt {fail("Closed queue cannot adopt")};assertNull(q.invalidate())
 }
 @Test fun offerRacingCloseNeverStrandsAnAcceptedResource() {
  repeat(100) {
   val q=PreviewReplacement<Int>();val start=java.util.concurrent.CountDownLatch(1)
   var accepted=false;var rejected=false;var returned:Int?=null
   val sender=Thread {start.await();try {q.offer(7);accepted=true} catch(_:IllegalStateException){rejected=true}}
   val closer=Thread {start.await();returned=q.close()}
   sender.start();closer.start();start.countDown();sender.join();closer.join()
   assertTrue(accepted.xor(rejected));assertEquals(if(accepted)7 else null,returned);assertNull(q.close())
  }
 }
}
