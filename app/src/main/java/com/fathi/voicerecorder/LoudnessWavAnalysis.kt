package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.log10

internal object LoudnessWavAnalysis {
 data class Result(val lufs: Double,val truePeak: Double,val momentaryEnd:Double=Double.NEGATIVE_INFINITY,val momentaryMax:Double=Double.NEGATIVE_INFINITY,val shortTermEnd:Double=Double.NEGATIVE_INFINITY,val shortTermMax:Double=Double.NEGATIVE_INFINITY,val rangeLu:Double=Double.NaN) {
  val truePeakDb: Double get()=if(truePeak==0.0) Double.NEGATIVE_INFINITY else 20*log10(truePeak)
 }
 fun measure(file: File,cancelled: ()->Boolean={false}): Result {
  val info=WavIO.read(file);require(info.encoding==3 && info.bits==32 && info.channels in 1..2 && info.sampleRate in 8000..192000) { "Loudness analysis needs a mono or stereo float WAV from 8 kilohertz to 192 kilohertz. Nothing was changed." }
  val identity=DraftJournal.identity(file,cancelled)
  val answer=LoudnessRuntime(info.sampleRate,info.channels).use { meter ->
   RandomAccessFile(file,"r").use { source ->source.seek(info.dataOffset);var remaining=info.dataSize
    val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    while(remaining>0) {
     if(cancelled())throw CancellationException("Loudness measurement cancelled")
     val n=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,n)
     val samples=FloatArray(n/4) { buffer.getFloat(it*4).also { x ->require(x.isFinite()) { "Non-finite audio sample" } } }
     meter.add(samples,n/info.frameSize);remaining-=n
    }
   }
   if(cancelled())throw CancellationException("Loudness measurement cancelled")
   val values=meter.finish();require(values.size==7 && values[1].isFinite() && values[1]>=0 && !values[0].isNaN()) { "Invalid loudness measurement" };Result(values[0],values[1],values[2],values[3],values[4],values[5],values[6])
  }
  check(DraftJournal.identity(file,cancelled)==identity) { "Loudness input changed" };return answer
 }
}
