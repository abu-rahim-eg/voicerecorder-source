package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Crossfade at a point for a 32-bit float WAV stage. The last lengthMs before the point fade out while the first
 * lengthMs after it fade in, overlapped, so the stage output is lengthMs shorter. Float math, no 16-bit step, stereo kept. */
internal object CrossfadeAudio {
 const val MAX_MS=2000
 data class Params(val pointMs:Long=1000,val lengthMs:Int=100,val equalPower:Boolean=true) {
  fun validate(){require(pointMs>=0 && pointMs<=3_600_000L && lengthMs in 1..MAX_MS){"Crossfade point must be 0 or more and length 1 to "+MAX_MS+" ms"}}
 }
 fun frames(ms:Long,rate:Int)=(ms*rate+500)/1000
 fun gains(i:Long,length:Long,equalPower:Boolean):Pair<Float,Float>{
  val t=(i+1.0)/(length+1.0)
  return if(equalPower)Math.cos(t*Math.PI/2).toFloat() to Math.sin(t*Math.PI/2).toFloat() else (1-t).toFloat() to t.toFloat()
 }
 fun render(input:File,output:File,params:Params,cancelled:()->Boolean={false}) {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  params.validate()
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0)
  val total=info.dataSize/info.frameSize;val fs=info.frameSize
  val len=frames(params.lengthMs.toLong(),info.sampleRate);val point=frames(params.pointMs,info.sampleRate)
  require(len>=1 && len<=point && point+len<=total){"Not enough audio on both sides of the crossfade point for this length"}
  val temp=File.createTempFile(".xfade_",".part",output.absoluteFile.parentFile)
  try{
   RandomAccessFile(input,"r").use{src->RandomAccessFile(temp,"rw").use{dst->
    dst.write(ByteArray(44))
    fun copy(from:Long,until:Long){
     src.seek(info.dataOffset+from*fs);val buf=ByteArray(4096*fs);var left=(until-from)*fs
     while(left>0){if(cancelled())throw CancellationException("Crossfade cancelled");val n=minOf(left,buf.size.toLong()).toInt();src.readFully(buf,0,n);dst.write(buf,0,n);left-=n}
    }
    copy(0,point-len)
    val ch=info.channels;val a=ByteArray(len.toInt()*fs);val b=ByteArray(len.toInt()*fs)
    // Crossfade block is at most 2 s of audio, small enough to hold in memory.
    src.seek(info.dataOffset+(point-len)*fs);src.readFully(a);src.seek(info.dataOffset+point*fs);src.readFully(b)
    val ab=ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);val bb=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    val out=ByteBuffer.allocate(a.size).order(ByteOrder.LITTLE_ENDIAN)
    for(f in 0 until len.toInt()){val (go,gi)=gains(f.toLong(),len,params.equalPower)
     for(c in 0 until ch){val k=(f*ch+c)*4;out.putFloat(k,ab.getFloat(k)*go+bb.getFloat(k)*gi)}}
    dst.write(out.array())
    copy(point+len,total)
    WavIO.header(dst,(total-len)*fs,info.sampleRate,info.channels,32);dst.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==snapshot.identity){"Crossfade input changed"}
   if(cancelled())throw CancellationException("Crossfade cancelled")
   Files.move(temp.toPath(),output.toPath())
  }finally{temp.delete()}
 }
}
