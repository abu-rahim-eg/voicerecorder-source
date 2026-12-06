package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.*

/** File-spectrum activity suggestions, not voice identification or automatic destructive EQ. */
internal object EqFileAnalysis {
 data class Band(val id: Int,val frequencyHz: Float,val levelDb: Double,val detected: Boolean)
 data class Report(val bands: List<Band>,val fftSize: Int,val analyzedFrames: Long)
 fun analyze(file: File,bands: List<EqBand>,thresholdDb: Double=-60.0,cancelled: ()->Boolean={false}): Report {
  require(thresholdDb.isFinite() && thresholdDb in -120.0..0.0 && bands.isNotEmpty() && bands.size<=512)
  val info=WavIO.read(file);require(info.dataSize>0);val identity=DraftJournal.identity(file,cancelled)
  val ordered=bands.sortedWith(compareBy<EqBand> {it.freqHz}.thenBy {it.id});require(ordered.map {it.id}.distinct().size==ordered.size)
  val n=2048;val real=DoubleArray(n);val imaginary=DoubleArray(n);val peaks=DoubleArray(ordered.size)
  val window=DoubleArray(n) {.5-.5*cos(2*PI*it/(n-1))};val windowGain=window.sum()/2
  val bytes=ByteArray(n*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  var frames=0L
  RandomAccessFile(file,"r").use {source ->source.seek(info.dataOffset);var left=info.dataSize
   while(left>0) {
    if(cancelled())throw CancellationException("EQ file analysis cancelled")
    val count=minOf(left,bytes.size.toLong()).toInt();source.readFully(bytes,0,count);val available=count/info.frameSize
    for(channel in 0 until info.channels) {
     for(i in 0 until n) {
      val offset=i*info.frameSize+channel*info.bits/8
      val x=if(i>=available)0.0 else when(info.bits) {
       16 ->buffer.getShort(offset)/32768.0
       24 ->((bytes[offset].toInt() and 255) or ((bytes[offset+1].toInt() and 255) shl 8) or (bytes[offset+2].toInt() shl 16))/8388608.0
       else ->buffer.getFloat(offset).toDouble()
      }
      require(x.isFinite()) {"Non-finite EQ analysis input"};real[i]=x*window[i];imaginary[i]=0.0
     }
     AudioFft.transform(real,imaginary)
     for(bin in 1 until n/2) {
      val frequency=bin.toDouble()*info.sampleRate/n
      val nearest=ordered.indices.minByOrNull {abs(ln(frequency/ordered[it].freqHz))} ?: continue
      val magnitude=hypot(real[bin],imaginary[bin])/windowGain;peaks[nearest]=max(peaks[nearest],magnitude)
     }
    }
    left-=count;frames+=available
   }
  }
  check(DraftJournal.identity(file,cancelled)==identity) {"EQ analysis source changed"}
  return Report(ordered.mapIndexed {index,b ->val level=if(peaks[index]>0)20*log10(peaks[index]) else Double.NEGATIVE_INFINITY;Band(b.id,b.freqHz,level,level>=thresholdDb)},n,frames)
 }
}
