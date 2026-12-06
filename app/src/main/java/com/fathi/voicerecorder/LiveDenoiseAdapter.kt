package com.fathi.voicerecorder

import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

/** Qualification boundary only. Production factory is gated; no capture path calls this class.
 * One in-flight command, no waiting audio queue. Backend sees owned copies, never capture memory. */
internal class LiveDenoiseAdapter private constructor(private val frameSamples:Int,private val maxTailSamples:Int,
 private val deadlineNanos:Long,private val clock:()->Long,private val factory:()->Backend):AutoCloseable {
 interface Backend:AutoCloseable {
  /** Output must already be on the certified sample timeline; no guessed delay compensation. */
  fun process(frame:ShortArray):ShortArray
  fun drain():ShortArray
 }
 enum class State{NEW,READY,DRAINED,FAILED,CLOSED}
 @Volatile var state=State.NEW;private set
 private val occupied=AtomicBoolean(false)
 private var owner:Thread?=null
 private val executor=Executors.newSingleThreadExecutor{r->Thread(r,"Live-denoise-owner").also{owner=it}}
 private var backend:Backend?=null
 private var accepted=0L;private var emitted=0L
 private fun retire(failure:Throwable){if(state!=State.CLOSED)state=State.FAILED;val old=backend;backend=null;ResourceCleanup.afterFailure(failure,{old?.close()})}
 private fun <T> command(action:()->T):T {
  check(Thread.currentThread()!==owner){"Reentrant live denoise command"}
  check(occupied.compareAndSet(false,true)){"Live denoise backpressure: command already in flight"}
  try{
   val future=executor.submit(Callable{
    try{val start=clock();val value=action();check(clock()-start<=deadlineNanos){"Live denoise command exceeded qualified deadline"};value}
    catch(e:Throwable){retire(e);throw e}
   })
   var interrupted=false
   try{while(true){try{return future.get()}catch(_:InterruptedException){interrupted=true}catch(e:ExecutionException){throw(e.cause ?: e)}}}
   finally{if(interrupted)Thread.currentThread().interrupt()}
  }finally{occupied.set(false)}
 }
 fun initialize()=command{
  check(state==State.NEW);val created=factory();backend=created;state=State.READY
 }
 fun process(frame:ShortArray):ShortArray {
  require(frame.size==frameSamples){"Live denoise needs one exact mono PCM16 frame"}
  val owned=frame.copyOf()
  return command{
   check(state==State.READY){"Live denoise is not ready"}
   check(accepted<=Long.MAX_VALUE-frameSamples)
   val result=requireNotNull(backend).process(owned).copyOf()
   require(result.size<=frameSamples){"Backend output exceeds frame bound"}
   accepted+=frameSamples;emitted+=result.size
   check(emitted<=accepted){"Backend emitted unaccepted timeline audio"}
   check(accepted-emitted<=maxTailSamples){"Backend latency exceeds qualified pending-sample bound"}
   result
  }
 }
 /** Segment drain is terminal and exactly once. A new segment needs a new initialized adapter. */
 fun finish():ShortArray=command{
  check(state==State.READY){"Live denoise segment already drained or failed"}
  val tail=requireNotNull(backend).drain().copyOf()
  require(tail.size<=maxTailSamples){"Backend tail exceeds qualified bound"}
  check(tail.size.toLong()==accepted-emitted){"Backend timeline accounting mismatch"}
  emitted+=tail.size;state=State.DRAINED;tail
 }
 override fun close(){
  if(state==State.CLOSED)return
  command{val old=backend;backend=null;state=State.CLOSED;try{old?.close()}finally{executor.shutdown()}}
 }
 companion object {
  fun open(engine:LiveDenoiseDesign.Engine,rate:Int,bits:Int,channels:Int,qualification:LiveDenoiseDesign.Qualification,
   maxTailSamples:Int,deadlineNanos:Long,factory:()->Backend):LiveDenoiseAdapter {
   val plan=LiveDenoiseDesign.assess(engine,rate,bits,channels,qualification)
   check(plan.permitted){plan.issues.joinToString("; ")}
   return qualificationHarness(requireNotNull(plan.contract.frameSamples),maxTailSamples,deadlineNanos,System::nanoTime,factory)
  }
  /** Injected deterministic harness, not a model loader or capture enablement route. */
  internal fun qualificationHarness(frameSamples:Int,maxTailSamples:Int,deadlineNanos:Long,clock:()->Long=System::nanoTime,factory:()->Backend):LiveDenoiseAdapter {
   require(frameSamples in 1..4096 && maxTailSamples in 0..192000 && deadlineNanos>0)
   return LiveDenoiseAdapter(frameSamples,maxTailSamples,deadlineNanos,clock,factory)
  }
 }
}
