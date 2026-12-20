package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Bounded PCM adapter. Caller must supply independently qualified delay; no default guess. */
internal object DeepFilterPcm {
 data class QualifiedDelay(val samples:Int,val evidence:String) {
  init {require(samples in 0..48000 && evidence.isNotBlank())}
 }
 data class Report(val inputFrames:Long,val outputFrames:Long,val paddedFrames:Long,val compensatedFrames:Int)
 fun render(input:File,output:File,session:DeepFilterSession,delay:QualifiedDelay,cancelled:()->Boolean={false}):Report {
  require(!output.exists() && input.canonicalFile!=output.canonicalFile)
  val sourceSnapshot=VerifiedWavSource.capture(input,cancelled);val info=sourceSnapshot.info
  require(info.sampleRate==48000 && info.channels==1 && info.bits==16 && info.encoding==1 && info.dataSize>0 && info.dataSize%2==0L) {"DeepFilter mobile requires original mono PCM16 WAV at 48 kilohertz; no hidden conversion"}
  val total=info.dataSize/2;val identity=sourceSnapshot.identity
  val hop=480;val needed=total+delay.samples;val blocks=(needed+hop-1)/hop
  val bytes=ByteArray(960);val buffer=ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN)
  var read=0L;var processed=0L;var written=0L
  // Render only into our own sibling temporary. A late-created destination must survive.
  val temporary=File.createTempFile(".deepfilter_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {target ->
    source.seek(info.dataOffset);target.write(ByteArray(44))
    repeatLong(blocks) {
     if(cancelled())throw CancellationException("DeepFilter rendering cancelled")
     bytes.fill(0);val count=minOf(hop.toLong(),total-read).coerceAtLeast(0).toInt()
     if(count>0) {source.readFully(bytes,0,count*2);read+=count}
     buffer.clear();buffer.put(bytes);buffer.rewind();session.process(buffer);buffer.rewind();buffer.get(bytes)
     val from=maxOf(processed,delay.samples.toLong());val to=minOf(processed+hop,delay.samples+total)
     if(to>from) {target.write(bytes,((from-processed)*2).toInt(),((to-from)*2).toInt());written+=to-from}
     processed+=hop
    }
    check(read==total && written==total) {"DeepFilter tail/frame accounting failed"}
    WavIO.header(target,written*2,48000,1,16);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity) {"DeepFilter source changed"}
   if(cancelled())throw CancellationException("DeepFilter rendering cancelled")
   // No REPLACE_EXISTING: an existing destination, including a dangling symlink, wins.
   Files.move(temporary.toPath(),output.toPath())
   return Report(total,written,processed-total,delay.samples)
  } finally {temporary.delete()}
 }
 private inline fun repeatLong(count:Long,block:()->Unit) {var i=0L;while(i<count){block();i++}}
}
