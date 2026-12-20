package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Quiet-interval proposal, NOT a speech classifier. The user must audition before accepting. */
internal object NoiseProfileSearch {
 data class Settings(val durationMs:Int=500,val maximumRmsDb:Double=-35.0) {
  fun validate() {require(durationMs in 20..10000 && durationMs%20==0 && maximumRmsDb.isFinite() && maximumRmsDb in -120.0..0.0)}
 }
 data class Candidate(val startMs:Long,val durationMs:Int,val rmsDb:Double,val examinedWindows:Long)
 fun search(input:File,settings:Settings,cancelled:()->Boolean={false}):Candidate? {
  settings.validate();val info=WavIO.read(input)
  require(info.sampleRate%50==0) {"Noise search requires a frame size of exactly 20 milliseconds"}
  val identity=DraftJournal.identity(input,cancelled);val blockFrames=info.sampleRate/50
  val count=settings.durationMs/20;val ring=DoubleArray(count);var sum=0.0;var blocks=0L;var examined=0L;var best=Double.POSITIVE_INFINITY;var bestStart=0L
  val bytes=ByteArray(blockFrames*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  RandomAccessFile(input,"r").use {source ->
   source.seek(info.dataOffset);var remaining=info.dataSize
   while(remaining>=bytes.size) {
    if(cancelled())throw CancellationException("Noise search cancelled")
    source.readFully(bytes);remaining-=bytes.size
    // The loudest channel prevents antiphase or one-channel speech being hidden by averaging.
    var energy=0.0
    for(c in 0 until info.channels) {var channel=0.0;for(i in 0 until blockFrames) {val offset=i*info.frameSize+c*(info.bits/8);val x=when(info.bits) {
     32 ->buffer.getFloat(offset).toDouble()
     16 ->buffer.getShort(offset).toDouble()/32768.0
     else -> {val bits=(bytes[offset].toInt() and 255) or ((bytes[offset+1].toInt() and 255) shl 8) or (bytes[offset+2].toInt() shl 16);bits/8388608.0}
    };require(x.isFinite()) {"Non-finite noise search sample"};channel+=x*x};energy=max(energy,channel/blockFrames)}
    val index=(blocks%count).toInt();sum+=energy-ring[index];ring[index]=energy;blocks++
    if(blocks>=count) {examined++;val mean=max(0.0,sum/count);if(mean<best) {best=mean;bestStart=(blocks-count)*20}}
   }
  }
  check(DraftJournal.identity(input,cancelled)==identity) {"Noise search input changed"}
  if(cancelled())throw CancellationException("Noise search cancelled")
  if(examined==0L)return null
  val db=if(best<=0.0)Double.NEGATIVE_INFINITY else 10*log10(best)
  return if(db<=settings.maximumRmsDb)Candidate(bestStart,settings.durationMs,db,examined) else null
 }
}
