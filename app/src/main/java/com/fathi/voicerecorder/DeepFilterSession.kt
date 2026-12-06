package com.fathi.voicerecorder

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Synchronous ownership boundary around a future pinned JNI binding. Not an installed engine. */
internal class DeepFilterSession(private val factory:()->Native) : AutoCloseable {
 interface Native:AutoCloseable {
  val frameBytes:Int
  fun process(buffer:ByteBuffer):Float
 }
 enum class State { NEW, LOADING, READY, FAILED, CLOSED }
 private val lock=Any()
 @Volatile var state=State.NEW;private set
 private var native:Native?=null
 fun initialize() {
  synchronized(lock) {check(state==State.NEW) {"DeepFilter session already started or closed"};state=State.LOADING}
  var pending:Native?=null
  try {
   pending=factory();require(pending.frameBytes==960) {"DeepFilter mobile requires exactly 960 bytes per mono PCM16 frame"}
   synchronized(lock) {
    if(state==State.CLOSED) {val abandoned=pending;pending=null;abandoned?.close();return}
    check(state==State.LOADING);native=pending;pending=null;state=State.READY
   }
  } catch(e:Throwable) {
   pending?.let {runCatching {it.close()}}
   synchronized(lock) {if(state!=State.CLOSED)state=State.FAILED}
   throw e
  }
 }
 fun process(buffer:ByteBuffer):Float = synchronized(lock) {
  check(state==State.READY) {"DeepFilter session is not ready"}
  require(buffer.isDirect && !buffer.isReadOnly && buffer.capacity()==960 && buffer.position()==0 && buffer.limit()==960 && buffer.order()==ByteOrder.LITTLE_ENDIAN) {"DeepFilter needs a writable, full-window direct 960-byte little-endian PCM16 buffer"}
  try {
   val result=native!!.process(buffer)
   check(result.isFinite()) {"DeepFilter returned non-finite LSNR"}
   // Negative LSNR is valid. Binding must distinguish errors before returning this value.
   result
  } catch(failure:Throwable) {
   // A failed frame may already have mutated model state and buffer. Never retry this state.
   state=State.FAILED;val owned=native;native=null
   try {owned?.close()} catch(cleanup:Throwable) {failure.addSuppressed(cleanup)}
   throw failure
  }
 }
 override fun close() = synchronized(lock) {
  if(state!=State.CLOSED) {state=State.CLOSED;val owned=native;native=null;owned?.close()}
 }
}
