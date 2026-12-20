package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt

/** Explicit no-dither quantization, no resampling/downmix/automatic gain or clipping. */
internal object Pcm16Preparation {
 data class Report(val frames:Long,val channels:Int,val rate:Int,val samplePeak:Double,val gainDb:Double)
 fun render(input:File,output:File,gainDb:Double=0.0,cancelled:()->Boolean={false}):Report {
  require(gainDb.isFinite() && gainDb in -120.0..0.0){"Preparation gain must be minus 120 to 0 decibels"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val captured=VerifiedWavSource.capture(input,cancelled);val info=captured.info
  require(info.dataSize>0){"Input contains no audio"}
  val frames=info.dataSize/info.frameSize;val bytes=frames*info.channels*2
  require(bytes<=0xffffffffL-36){"PCM16 output exceeds RIFF limit"}
  val factor=LevelWavRender.factor(gainDb)
  var peak=0.0
  val temporary=File.createTempFile(".pcm16_prepare_",".wav.part",output.absoluteFile.parentFile)
  try{
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temporary,"rw").use{target->
    source.seek(info.dataOffset);target.write(ByteArray(44))
    val block=ByteArray(4096*info.frameSize);val values=ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
    val encoded=ByteBuffer.allocate(4096*info.channels*2).order(ByteOrder.LITTLE_ENDIAN)
    var left=info.dataSize
    while(left>0){
     if(cancelled())throw CancellationException("PCM16 preparation cancelled")
     val count=minOf(left,block.size.toLong()).toInt();source.readFully(block,0,count);encoded.clear()
     for(offset in 0 until count step info.bits/8){
      val sample=when(info.bits){
       16->values.getShort(offset)/32768.0
       24->((block[offset].toInt() and 255) or ((block[offset+1].toInt() and 255) shl 8) or (block[offset+2].toInt() shl 16))/8388608.0
       else->values.getFloat(offset).toDouble()
      }
      val value=sample*factor
      require(value.isFinite() && value>=-1.0 && value<=1.0){"Input exceeds full scale after gain; reduce gain explicitly before PCM16 preparation"}
      peak=maxOf(peak,kotlin.math.abs(value))
      // Positive full scale maps to the largest positive PCM16 sample. No out-of-range clipping.
      val integer=(value*32768.0).roundToInt().coerceIn(-32768,32767)
      encoded.putShort(integer.toShort())
     }
     target.write(encoded.array(),0,encoded.position());left-=count
    }
    WavIO.header(target,bytes,info.sampleRate,info.channels,16);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==captured.identity){"Source changed during PCM16 preparation"}
   if(cancelled())throw CancellationException("PCM16 preparation cancelled")
   Files.move(temporary.toPath(),output.toPath())
   return Report(frames,info.channels,info.sampleRate,peak,gainDb)
  }finally{temporary.delete()}
 }
}
