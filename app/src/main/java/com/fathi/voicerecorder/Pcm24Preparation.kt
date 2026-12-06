package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt

/** Explicit integer export. No dither, resampling, downmix, gain or overrange clipping. */
internal object Pcm24Preparation {
 fun render(input:File,output:File,cancelled:()->Boolean={false}) {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val captured=VerifiedWavSource.capture(input,cancelled);val info=captured.info
  require(info.dataSize>0)
  val length=Math.multiplyExact(info.dataSize/info.frameSize,info.channels*3L)
  require(length<=0xffffffffL-36-(length and 1)){"PCM24 output exceeds RIFF limit"}
  AudioStorageBudget.requireFree(output.absoluteFile.parentFile!!.usableSpace,length+44+(length and 1))
  val temp=File.createTempFile(".pcm24_",".wav.part",output.absoluteFile.parentFile)
  try{
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temp,"rw").use{target->
    target.write(ByteArray(44));source.seek(info.dataOffset)
    val bytes=ByteArray(4096*info.frameSize);val values=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val encoded=ByteArray(4096*info.channels*3)
    var left=info.dataSize
    while(left>0){
     if(cancelled())throw CancellationException("PCM24 export cancelled")
     val count=minOf(left,bytes.size.toLong()).toInt();source.readFully(bytes,0,count);var position=0
     for(offset in 0 until count step info.bits/8){
      val integer=when(info.bits){
       16->values.getShort(offset).toInt() shl 8
       24->(bytes[offset].toInt() and 255) or ((bytes[offset+1].toInt() and 255) shl 8) or (bytes[offset+2].toInt() shl 16)
       else->{val value=values.getFloat(offset).toDouble();require(value.isFinite() && value in -1.0..1.0){"PCM24 needs finite in-range audio. Set gain/limiter explicitly before rendering."};(value*8388608.0).roundToInt().coerceIn(-8388608,8388607)}
      }
      encoded[position++]=integer.toByte();encoded[position++]=(integer ushr 8).toByte();encoded[position++]=(integer ushr 16).toByte()
     }
     target.write(encoded,0,position);left-=count
    }
    if(length and 1L!=0L)target.write(0)
    WavIO.header(target,length,info.sampleRate,info.channels,24);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==captured.identity){"Source changed during PCM24 export"}
   if(cancelled())throw CancellationException("PCM24 export cancelled")
   Files.move(temp.toPath(),output.toPath())
  }finally{temp.delete()}
 }
}
