package com.fathi.voicerecorder

import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Owns future thread-affine native state. No library is loaded or engine exposed here. */
internal class DeepFilterWorker(factory:()->DeepFilterSession.Native):AutoCloseable {
 private val lock=Any()
 @Volatile private var owner:Thread?=null
 private val executor=Executors.newSingleThreadExecutor {task ->Thread(task,"DeepFilter-owner").also {owner=it}}
 private val session=DeepFilterSession(factory)
 private var closing:Future<Unit>?=null
 private fun <T> call(action:()->T):T {
  check(Thread.currentThread()!==owner) {"Reentrant DeepFilter worker call"}
  val future=synchronized(lock) {
   check(closing==null) {"DeepFilter worker closed"}
   executor.submit(Callable {action()})
  }
  return await(future)
 }
 fun initialize()=call {session.initialize()}
 /** Synchronous: caller must not access the buffer until this method returns or throws. */
 fun process(buffer:ByteBuffer):Float=call {session.process(buffer)}
 override fun close() {
  check(Thread.currentThread()!==owner) {"Reentrant DeepFilter worker close"}
  val future=synchronized(lock) {
   closing?:executor.submit(Callable {session.close();Unit}).also {closing=it;executor.shutdown()}
  }
  await(future)
 }
 private fun <T> await(future:Future<T>):T {
  // Never return while native code may still mutate the caller's direct buffer.
  // Defer interruption until completion, then restore the caller's interrupt flag.
  var interrupted=false
  try {
   while(true) {
    try {return future.get()}
    catch(_:InterruptedException) {interrupted=true}
    catch(e:ExecutionException) {throw (e.cause?:e)}
   }
  } finally {if(interrupted)Thread.currentThread().interrupt()}
 }
}
