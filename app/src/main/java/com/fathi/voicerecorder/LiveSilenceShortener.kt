package com.fathi.voicerecorder

/** A2 LiveSilenceGate contract with fixed, fragment-independent 20ms raw-RMS windows.
 * Removes excess quiet TIME, never mutes or adds samples. Linked channels retain exact bytes.
 * Raw detector and payload are separate so earlier gain/gates cannot change classification. */
class LiveSilenceShortener(val settings:Settings,val rate:Int,val channels:Int,val bits:Int) {
 data class Settings(val thresholdDb:Int,val retainedSeconds:Int) {
  init {require(thresholdDb in -90..-10 && retainedSeconds in 1..60)}
 }
 private val frame=channels*(bits/8)
 private val payload=ByteArray(maxOf(1,rate/50)*frame)
 private val raw=ByteArray(payload.size)
 private var filled=0;private var quiet=0L;private var closed=false
 private val retained=rate.toLong()*settings.retainedSeconds
 var omittedFrames=0L;private set
 init {require(rate in 8000..192000 && channels in 1..2 && bits in listOf(16,24,32))}
 private fun evaluate():ByteArray {
  val frames=filled/frame
  val keep=if(PcmRms.dbfs(raw,filled,bits,channels)>settings.thresholdDb){quiet=0;frames}else{
   val n=minOf(frames.toLong(),(retained-quiet).coerceAtLeast(0)).toInt();quiet=minOf(retained,quiet+frames);n
  }
  omittedFrames+=frames-keep;val out=payload.copyOf(keep*frame);filled=0;return out
 }
 fun process(input:ByteArray,count:Int=input.size,detector:ByteArray=input):ByteArray {
  check(!closed);require(count in 0..input.size && count<=detector.size && count%frame==0)
  val output=java.io.ByteArrayOutputStream();var at=0
  while(at<count){val n=minOf(payload.size-filled,count-at);input.copyInto(payload,filled,at,at+n);detector.copyInto(raw,filled,at,at+n);filled+=n;at+=n;if(filled==payload.size)output.write(evaluate())}
  return output.toByteArray()
 }
 /** Flush then discard this instance at a manual boundary, resetting quiet history. */
 fun finish():ByteArray {if(closed)return ByteArray(0);closed=true;return if(filled>0)evaluate()else ByteArray(0)}
}
