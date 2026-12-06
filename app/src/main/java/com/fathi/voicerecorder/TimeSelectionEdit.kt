package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException
import java.nio.file.Files

/** Separate non-destructive time selection edit, never changes an EQ band's meaning. */
internal object TimeSelectionEdit {
 enum class Mode { SILENCE, DELETE }
 fun render(input:File,output:File,startMs:Long,endMs:Long,mode:Mode,cancelled:()->Boolean={false}):Long {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val sourceSnapshot=VerifiedWavSource.capture(input,cancelled);val info=sourceSnapshot.info;require(info.encoding==3 && info.bits==32)
  val total=info.dataSize/info.frameSize;require(startMs>=0 && endMs>startMs && endMs<=total*1000/info.sampleRate) {"Time interval must fit file"}
  val start=startMs*info.sampleRate/1000;val end=endMs*info.sampleRate/1000
  val frames=if(mode==Mode.DELETE)total-(end-start) else total;require(frames>0) {"Cannot delete all audio"}
  val identity=sourceSnapshot.identity
  val temporary=File.createTempFile(".time_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {out ->
    out.write(ByteArray(44));source.seek(info.dataOffset);val bytes=ByteArray(2048*info.frameSize);var cursor=0L
    while(cursor<total) {
     if(cancelled())throw CancellationException("Time interval edit cancelled")
     val boundary=when {cursor<start ->start;cursor<end ->end;else ->total}
     val count=minOf(2048L,boundary-cursor).toInt();require(count>0)
     source.readFully(bytes,0,count*info.frameSize)
     val selected=cursor>=start && cursor<end
     if(selected && mode==Mode.SILENCE)java.util.Arrays.fill(bytes,0,count*info.frameSize,0.toByte())
     if(!selected || mode==Mode.SILENCE)out.write(bytes,0,count*info.frameSize)
     cursor+=count
    }
    WavIO.header(out,frames*info.frameSize,info.sampleRate,info.channels,32);out.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity);if(cancelled())throw CancellationException("Time edit cancelled")
   Files.move(temporary.toPath(),output.toPath());return frames
  } finally {temporary.delete()}
 }
}
