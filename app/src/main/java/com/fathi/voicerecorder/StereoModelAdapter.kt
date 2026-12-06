package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Independent fresh model state per channel. Never averages or crossfeeds stereo samples.
 * Same frame count/rate is mandatory; independently estimated masks can still alter stereo image. */
internal object StereoModelAdapter {
 fun render(input:File,output:File,cancelled:()->Boolean={false},mono:(File,File,()->Boolean)->Unit){
  val source=VerifiedWavSource.capture(input,cancelled);val info=source.info
  require(info.encoding==3 && info.bits==32 && info.channels in 1..2 && info.dataSize>0){"Model adapter needs mono/stereo float workspace"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile!=input.canonicalFile)
  if(info.channels==1){mono(input,output,cancelled);return}
  val frames=info.dataSize/info.frameSize
  val root=Files.createTempDirectory(output.absoluteFile.parentFile.toPath(),".stereo_model_").toFile()
  try{
   val channels=(0..1).map{File(root,"input_$it.wav")}
   RandomAccessFile(input,"r").use{audio->RandomAccessFile(channels[0],"rw").use{left->RandomAccessFile(channels[1],"rw").use{right->
    audio.seek(info.dataOffset);left.write(ByteArray(44));right.write(ByteArray(44))
    val bytes=ByteArray(4096*8);val data=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val outL=ByteBuffer.allocate(4096*4).order(ByteOrder.LITTLE_ENDIAN);val outR=ByteBuffer.allocate(4096*4).order(ByteOrder.LITTLE_ENDIAN)
    var at=0L
    while(at<frames){if(cancelled())throw CancellationException("Stereo preparation cancelled")
     val n=minOf(4096L,frames-at).toInt();audio.readFully(bytes,0,n*8);outL.clear();outR.clear()
     repeat(n){i->val l=data.getFloat(i*8);val r=data.getFloat(i*8+4);require(l.isFinite() && r.isFinite());outL.putFloat(l);outR.putFloat(r)}
     left.write(outL.array(),0,n*4);right.write(outR.array(),0,n*4);at+=n
    }
    listOf(left,right).forEach{WavIO.header(it,frames*4,info.sampleRate,1,32);it.fd.sync()}
   }}}
   val processed=channels.mapIndexed{i,file->File(root,"output_$i.wav").also{out->mono(file,out,cancelled);val actual=WavIO.read(out);require(actual.sampleRate==info.sampleRate && actual.channels==1 && actual.bits==32 && actual.encoding==3 && actual.dataSize==frames*4){"Channel model changed format or duration; stereo output refused"}}}
   val result=File(root,"joined.wav")
   RandomAccessFile(processed[0],"r").use{left->RandomAccessFile(processed[1],"r").use{right->RandomAccessFile(result,"rw").use{out->
    left.seek(WavIO.read(processed[0]).dataOffset);right.seek(WavIO.read(processed[1]).dataOffset);out.write(ByteArray(44))
    val l=ByteArray(4096*4);val r=ByteArray(4096*4);val joined=ByteArray(4096*8);var at=0L
    while(at<frames){if(cancelled())throw CancellationException("Stereo join cancelled");val n=minOf(4096L,frames-at).toInt();left.readFully(l,0,n*4);right.readFully(r,0,n*4)
     repeat(n){i->System.arraycopy(l,i*4,joined,i*8,4);System.arraycopy(r,i*4,joined,i*8+4,4)}
     // Validate model output before publishing, without changing finite values.
     val values=ByteBuffer.wrap(joined).order(ByteOrder.LITTLE_ENDIAN);repeat(n*2){require(values.getFloat(it*4).isFinite()){ "Channel model returned nonfinite audio" }}
     out.write(joined,0,n*8);at+=n
    }
    WavIO.header(out,frames*8,info.sampleRate,2,32);out.fd.sync()
   }}}
   check(DraftJournal.identity(input,cancelled)==source.identity){"Stereo source changed during processing"}
   if(cancelled())throw CancellationException("Stereo processing cancelled")
   Files.move(result.toPath(),output.toPath())
  }finally{DraftWorkspace.remove(root)}
 }
}
