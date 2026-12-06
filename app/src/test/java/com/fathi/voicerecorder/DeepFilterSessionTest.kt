package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
class DeepFilterSessionTest {
 private class Fake(override val frameBytes:Int=960):DeepFilterSession.Native {
  var closes=0;var calls=0
  override fun process(buffer:ByteBuffer):Float {check(closes==0);calls++;return -12f}
  override fun close() {closes++}
 }
 @Test fun correctFramesAcceptNegativeLsnrAndCloseOnce() {
  val native=Fake();val session=DeepFilterSession {native};session.initialize()
  assertEquals(-12f,session.process(ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN)),0f)
  session.close();session.close();assertEquals(1,native.closes)
  try {session.process(ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN));fail()} catch(_:IllegalStateException) {}
 }
 @Test fun closeDuringLoadClosesLateHandleWithoutPublishingIt() {
  val entered=CountDownLatch(1);val finish=CountDownLatch(1);val native=Fake()
  val session=DeepFilterSession {entered.countDown();check(finish.await(5,TimeUnit.SECONDS));native}
  val worker=Thread {session.initialize()};worker.start();assertTrue(entered.await(5,TimeUnit.SECONDS));session.close();finish.countDown();worker.join(5000)
  assertFalse(worker.isAlive);assertEquals(DeepFilterSession.State.CLOSED,session.state);assertEquals(1,native.closes)
 }
 @Test fun wrongFrameUnitsAndInvalidBuffersAreRejected() {
  val bad=Fake(480);val session=DeepFilterSession {bad}
  try {session.initialize();fail()} catch(_:IllegalArgumentException) {};assertEquals(1,bad.closes);assertEquals(DeepFilterSession.State.FAILED,session.state)
  val good=Fake();val ready=DeepFilterSession {good};ready.initialize()
  for(buffer in listOf(ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN),ByteBuffer.allocateDirect(480).order(ByteOrder.LITTLE_ENDIAN),ByteBuffer.allocateDirect(960).order(ByteOrder.BIG_ENDIAN))) {
   try {ready.process(buffer);fail()} catch(_:IllegalArgumentException) {}
  }
  assertEquals(0,good.calls);ready.close()
 }

 @Test fun failedOrNonfiniteFrameRetiresStateWithoutRetryAndPreservesRootFailure() {
  for(nonfinite in listOf(false,true)) {
   var calls=0;var closes=0
   val native=object:DeepFilterSession.Native {
    override val frameBytes=960
    override fun process(buffer:ByteBuffer):Float {calls++;if(nonfinite)return Float.NaN else error("native frame failed")}
    override fun close(){closes++;if(!nonfinite)error("cleanup failed")}
   }
   val session=DeepFilterSession {native};session.initialize();val buffer=ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN)
   try{session.process(buffer);fail()}catch(e:IllegalStateException){if(!nonfinite){assertEquals("native frame failed",e.message);assertEquals(1,e.suppressed.size)}}
   assertEquals(DeepFilterSession.State.FAILED,session.state)
   try{session.process(buffer);fail()}catch(_:IllegalStateException){}
   session.close();assertEquals(1,calls);assertEquals(1,closes)
  }
 }
 @Test fun readOnlyOrPartialWindowCannotEnterNativeAndDoesNotRetireGoodSession() {
  val native=Fake();val session=DeepFilterSession {native};session.initialize()
  val readonly=ByteBuffer.allocateDirect(960).asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
  val positioned=ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN).apply {position(2)}
  val limited=ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN).apply {limit(958)}
  for(buffer in listOf(readonly,positioned,limited)) {
   try {session.process(buffer);fail()} catch(_:IllegalArgumentException) {}
  }
  assertEquals(0,native.calls);assertEquals(DeepFilterSession.State.READY,session.state)
  session.process(ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN));assertEquals(1,native.calls)
  session.close();assertEquals(1,native.closes)
 }
 @Test fun lateHandleWithThrowingCloseIsNeverFreedTwice() {
  val entered=CountDownLatch(1);val finish=CountDownLatch(1);var closes=0
  val failure=java.util.concurrent.atomic.AtomicReference<Throwable?>()
  val native=object:DeepFilterSession.Native {
   override val frameBytes=960
   override fun process(buffer:ByteBuffer)=0f
   override fun close(){closes++;error("close failed")}
  }
  val session=DeepFilterSession {entered.countDown();check(finish.await(5,TimeUnit.SECONDS));native}
  val worker=Thread {try {session.initialize()}catch(t:Throwable){failure.set(t)}}
  worker.start();assertTrue(entered.await(5,TimeUnit.SECONDS));session.close();finish.countDown();worker.join(5000)
  assertFalse(worker.isAlive);assertEquals("close failed",failure.get()?.message)
  assertEquals(DeepFilterSession.State.CLOSED,session.state);session.close();assertEquals(1,closes)
 }

}
