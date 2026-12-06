package com.fathi.voicerecorder

import java.util.concurrent.CancellationException

/** Streaming join boundary for decoded compressed audio plus newly captured PCM.
 * Does not concatenate encoded files, resample, change channels, write/replace files or trim
 * codec delay heuristically. Codec adapters must provide verified gapless sample timelines. */
internal object ContinuationPcm {
 enum class Order { BEFORE, AFTER }
 data class Format(val rate:Int,val channels:Int) {init{require(rate in 8000..192000 && channels in 1..2)}}
 interface Input:AutoCloseable {
  val format:Format
  val frames:Long
  /** Must certify that encoder delay/padding is excluded from this decoded timeline. */
  val exactTimeline:Boolean
  /** Return interleaved PCM16, empty only at EOF. Maximum requestedFrames frames. */
  fun read(requestedFrames:Int):ShortArray
  /** Recheck original bytes/recording snapshot, no mutations. */
  fun verifyUnchanged()
 }
 interface Sink {
  fun write(samples:ShortArray,frames:Int)
  /** Flush/tag/verify staged output only. Must not publish, replace or delete inputs.
   * Caller owns final publication after join returns successfully and source revalidation. */
  fun finish(totalFrames:Long)
 }
 /** Inputs remain caller-owned; caller must close them on every outcome. */
 fun join(original:Input,addition:Input,order:Order,sink:Sink,cancelled:()->Boolean={false}):Long {
  require(original!==addition && original.format==addition.format) {"Continuation needs explicit matching PCM formats"}
  require(original.frames>0 && addition.frames>0 && original.frames<=Long.MAX_VALUE-addition.frames) {"Invalid continuation duration"}
  require(original.exactTimeline && addition.exactTimeline) {"Decoder delay/padding is unverified; continuation refused"}
  fun checkCancel(){if(cancelled())throw CancellationException("Continuation cancelled")}
  checkCancel();original.verifyUnchanged();addition.verifyUnchanged()
  val inputs=if(order==Order.BEFORE)listOf(addition,original)else listOf(original,addition)
  for(input in inputs) {
   var at=0L
   while(at<input.frames) {
    checkCancel();val request=minOf(4096L,input.frames-at).toInt();val samples=input.read(request)
    require(samples.isNotEmpty() && samples.size%input.format.channels==0 && samples.size/input.format.channels<=request) {"Invalid decoded continuation block"}
    val frames=samples.size/input.format.channels
    sink.write(samples,frames);at+=frames
   }
   checkCancel();check(input.read(1).isEmpty()) {"Decoded continuation exceeds declared duration"}
  }
  checkCancel();original.verifyUnchanged();addition.verifyUnchanged()
  val total=original.frames+addition.frames;sink.finish(total)
  checkCancel();original.verifyUnchanged();addition.verifyUnchanged()
  return total
 }
}
