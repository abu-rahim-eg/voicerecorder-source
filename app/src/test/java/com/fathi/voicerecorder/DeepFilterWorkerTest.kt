package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class DeepFilterWorkerTest {
 private fun buffer()=ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN)
 @Test fun nativeLifetimeRemainsOnOneWorkerAcrossDifferentCallers() {
  val threads=mutableListOf<Thread>();var closes=0
  val worker=DeepFilterWorker {
   threads.add(Thread.currentThread())
   object:DeepFilterSession.Native {
    override val frameBytes=960
    override fun process(buffer:ByteBuffer):Float {threads.add(Thread.currentThread());return -3f}
    override fun close() {threads.add(Thread.currentThread());closes++}
   }
  }
  worker.initialize();val result=AtomicReference<Float>();val caller=Thread {result.set(worker.process(buffer()))};caller.start();caller.join(5000)
  assertFalse(caller.isAlive);assertEquals(-3f,result.get());worker.close();worker.close();assertEquals(1,closes)
  assertEquals(1,threads.toSet().size);assertNotEquals(Thread.currentThread(),threads.first())
  try {worker.process(buffer());fail()} catch(_:IllegalStateException) {}
 }
 @Test fun interruptionDoesNotReleaseDirectBufferBeforeNativeCompletes() {
  val entered=CountDownLatch(1);val release=CountDownLatch(1);val finished=CountDownLatch(1);val restored=AtomicReference<Boolean>();val error=AtomicReference<Throwable>()
  val worker=DeepFilterWorker {object:DeepFilterSession.Native {
   override val frameBytes=960
   override fun process(buffer:ByteBuffer):Float {entered.countDown();check(release.await(5,TimeUnit.SECONDS));buffer.putShort(0,123);return -2f}
   override fun close() {}
  }}
  worker.initialize();val bytes=buffer()
  val caller=Thread {try {assertEquals(-2f,worker.process(bytes));restored.set(Thread.currentThread().isInterrupted)} catch(t:Throwable) {error.set(t)} finally {finished.countDown()}}
  caller.start();assertTrue(entered.await(5,TimeUnit.SECONDS));caller.interrupt()
  assertFalse(finished.await(100,TimeUnit.MILLISECONDS));release.countDown();assertTrue(finished.await(5,TimeUnit.SECONDS));worker.close()
  assertNull(error.get());assertEquals(true,restored.get());assertEquals(123.toShort(),bytes.getShort(0))
 }
 @Test fun initializationFailureCleanupUsesOwnerAndCloseRemainsAvailable() {
  val threads=mutableListOf<Thread>();var closes=0
  val worker=DeepFilterWorker {threads.add(Thread.currentThread());object:DeepFilterSession.Native {
   override val frameBytes=1
   override fun process(buffer:ByteBuffer)=0f
   override fun close() {threads.add(Thread.currentThread());closes++}
  }}
  try {worker.initialize();fail()} catch(_:IllegalArgumentException) {}
  worker.close();assertEquals(1,closes);assertEquals(1,threads.toSet().size)
 }
 @Test fun nativeProcessFailureRetiresAndClosesOnSameOwner() {
  val threads=mutableListOf<Thread>();var closes=0
  val worker=DeepFilterWorker {threads.add(Thread.currentThread());object:DeepFilterSession.Native {
   override val frameBytes=960
   override fun process(buffer:ByteBuffer):Float {threads.add(Thread.currentThread());error("fixture native failure")}
   override fun close() {threads.add(Thread.currentThread());closes++}
  }}
  worker.initialize();try {worker.process(buffer());fail()} catch(e:IllegalStateException) {assertEquals("fixture native failure",e.message)}
  worker.close();assertEquals(1,closes);assertEquals(1,threads.toSet().size)
 }
 @Test fun concurrentCloseWaitsForOwnedFrameAndRejectsNewWork(){
  val entered=CountDownLatch(1);val release=CountDownLatch(1);val closed=CountDownLatch(1);val error=AtomicReference<Throwable>();var closes=0
  val worker=DeepFilterWorker{object:DeepFilterSession.Native{override val frameBytes=960;override fun process(buffer:ByteBuffer):Float{entered.countDown();check(release.await(5,TimeUnit.SECONDS));return 0f};override fun close(){closes++}}}
  worker.initialize();val process=Thread{try{worker.process(buffer())}catch(t:Throwable){error.set(t)}};process.start();assertTrue(entered.await(5,TimeUnit.SECONDS))
  val closer=Thread{try{worker.close()}catch(t:Throwable){error.set(t)}finally{closed.countDown()}};closer.start();assertFalse(closed.await(100,TimeUnit.MILLISECONDS));release.countDown();process.join(5000);closer.join(5000);assertNull(error.get());assertEquals(1,closes);worker.close();try{worker.process(buffer());fail()}catch(_:IllegalStateException){}
 }
 @Test fun closeFailureIsRetainedAndNativeClosedOnlyOnce(){var closes=0;val failure=IllegalStateException("close failure");val worker=DeepFilterWorker{object:DeepFilterSession.Native{override val frameBytes=960;override fun process(buffer:ByteBuffer)=0f;override fun close(){closes++;throw failure}}};worker.initialize();repeat(2){try{worker.close();fail()}catch(e:IllegalStateException){assertSame(failure,e)}};assertEquals(1,closes)}

}
