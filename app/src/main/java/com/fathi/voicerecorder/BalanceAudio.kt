package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Left/right balance, -100 (full left) to +100 (full right), 0 = center.
 * Linear law, same as the multitrack track balance: the side you move toward keeps full level,
 * the opposite side falls linearly to silence at 100. Not a constant-power pan. Stereo only. */
internal object BalanceAudio {
 const val MIN=-100
 const val MAX=100
 fun leftGain(percent:Int):Double{require(percent in MIN..MAX);return if(percent>0)1.0-percent/100.0 else 1.0}
 fun rightGain(percent:Int):Double{require(percent in MIN..MAX);return if(percent<0)1.0+percent/100.0 else 1.0}
 /** Spoken form, for example "30 percent left". */
 fun describe(percent:Int):String=when{percent==0->"center";percent<0->(-percent).toString()+" percent left";else->percent.toString()+" percent right"}
 fun render(input:File,output:File,percent:Int,cancelled:()->Boolean={false}) {
  require(percent in MIN..MAX){"Balance must be between 100 left and 100 right"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Balance working input must be float WAV"}
  require(info.channels==2){"Balance needs a stereo file. This one has "+info.channels+" channel."}
  val identity=snapshot.identity;val left=leftGain(percent);val right=rightGain(percent)
  val temporary=File.createTempFile(".balance_render_",".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temporary,"rw").use{target->
    source.seek(info.dataOffset);target.write(ByteArray(44));val bytes=ByteArray(64*1024);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var remaining=info.dataSize
    while(remaining>0){
     if(cancelled())throw CancellationException("Balance render cancelled")
     val n=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,n)
     for(i in 0 until n step 8){
      val l=buffer.getFloat(i);val r=buffer.getFloat(i+4)
      require(l.isFinite() && r.isFinite()){"Balance input has non-finite samples"}
      buffer.putFloat(i,(l*left).toFloat());buffer.putFloat(i+4,(r*right).toFloat())
     }
     target.write(bytes,0,n);remaining-=n
    }
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity){"Balance input changed"}
   if(cancelled())throw CancellationException("Balance render cancelled")
   Files.move(temporary.toPath(),output.toPath())
  } finally { temporary.delete() }
 }
}
