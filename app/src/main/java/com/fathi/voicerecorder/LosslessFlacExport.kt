package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CancellationException

/** Compressing integer FLAC16/24, native verify compares decoded samples before accepting frames. */
internal object LosslessFlacExport {
 fun render(input:File,output:File,level:Int,cancelled:()->Boolean={false}){
  val captured=VerifiedWavSource.capture(input,cancelled);val info=captured.info
  require(info.encoding==1 && info.bits in listOf(16,24) && info.dataSize>0 && level in 0..8)
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val temporary=File(output.absoluteFile.parentFile,".flac_"+UUID.randomUUID()+".part")
  try{
   LibFlacRuntime(temporary.absolutePath,info.sampleRate,info.channels,info.bits,level,info.dataSize/info.frameSize).use{encoder->
    RandomAccessFile(input,"r").use{source->source.seek(info.dataOffset);var left=info.dataSize/info.frameSize
     val samples=IntArray(4096*info.channels)
     while(left>0){if(cancelled())throw CancellationException("FLAC encoding cancelled");val frames=minOf(4096L,left).toInt()
      repeat(frames*info.channels){i->samples[i]=if(info.bits==16)(source.readUnsignedByte() or (source.readByte().toInt() shl 8)) else source.readUnsignedByte() or (source.readUnsignedByte() shl 8) or (source.readByte().toInt() shl 16)}
      encoder.encode(samples,frames);left-=frames
     }
    };if(cancelled())throw CancellationException("FLAC encoding cancelled");encoder.finish()
   }
   RandomAccessFile(temporary,"rw").use{it.fd.sync()}
   val metadata=temporary.inputStream().use{FlacStreamInfo.read(it)}
   check(metadata.rate==info.sampleRate && metadata.channels==info.channels && metadata.bits==info.bits && metadata.declaredFrames==info.dataSize/info.frameSize){"FLAC metadata changed integer format"}
   check(DraftJournal.identity(input,cancelled)==captured.identity){"FLAC source changed"}
   if(cancelled())throw CancellationException("FLAC encoding cancelled")
   Files.move(temporary.toPath(),output.toPath())
  }finally{temporary.delete()}
 }
}
