package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CancellationException

/** One owned private decode lifetime. No decoded WAV is added to the user's library. */
internal object PrivateAudioEditing {
 class Session internal constructor(val source:DraftJournal.Identity,val directory:File,val input:File,val compressedCopy:File):AutoCloseable {
  private var closed=false
  fun verify(cancelled:()->Boolean={false}){
   check(!closed){"Editing session closed"}
   check(DraftJournal.identity(File(source.path),cancelled)==source){"Original changed while editing; save refused"}
  }
  /** Encoder writes only inside this session. Verify source/staged bytes before no-replace publish. */
  fun export(destination:File,cancelled:()->Boolean={false},encode:(File,()->Boolean)->Unit){
   verify(cancelled)
   require(!destination.exists() && !Files.isSymbolicLink(destination.toPath()) && destination.canonicalPath!=source.path)
   require(!destination.canonicalFile.toPath().startsWith(directory.canonicalFile.toPath())){"Export outside temporary workspace"}
   val staged=File(directory,"export_"+UUID.randomUUID()+"."+destination.extension)
   var publication:File?=null
   try{
    encode(staged,cancelled);verify(cancelled)
    require(staged.isFile && staged.length()>0){"Encoder produced no audio"}
    val identity=DraftJournal.identity(staged,cancelled)
    val parent=destination.absoluteFile.parentFile ?: error("Output directory unavailable")
    val temp=File.createTempFile(".audio_publish_",".part",parent);publication=temp
    staged.inputStream().use{input->temp.outputStream().use{out->val bytes=ByteArray(65536);while(true){if(cancelled())throw CancellationException("Export cancelled");val n=input.read(bytes);if(n<0)break;out.write(bytes,0,n)}}}
    RandomAccessFile(temp,"rw").use{it.fd.sync()}
    val copied=DraftJournal.identity(temp,cancelled)
    check(copied.length==identity.length && copied.sha256==identity.sha256){"Encoded output changed during publication"}
    verify(cancelled);if(cancelled())throw CancellationException("Export cancelled")
    Files.move(temp.toPath(),destination.toPath())
   }finally{staged.delete();publication?.delete()}
  }
  override fun close(){if(!closed){closed=true;DraftWorkspace.remove(directory)}}
 }
 fun open(original:File,root:File,cancelled:()->Boolean={false},decode:(File,File,()->Boolean)->Unit={a,b,c->RoomDecode.render(a,b,c)}):Session {
  val source=DraftJournal.identity(original,cancelled)
  val directory=File(root,"private_audio_edit_"+UUID.randomUUID()).apply{check(mkdirs())}
  try{
   val usable=root.usableSpace
   require(usable==0L || (source.length<=Long.MAX_VALUE-16L*1024*1024 && usable>=source.length+16L*1024*1024)){"Not enough free temporary storage to begin decoding"}
   val compressedCopy=File(directory,"source."+original.extension)
   original.inputStream().use{input->compressedCopy.outputStream().use{out->
    val buffer=ByteArray(65536)
    while(true){if(cancelled())throw CancellationException("Editing copy cancelled");val n=input.read(buffer);if(n<0)break;out.write(buffer,0,n)}
   }}
   RandomAccessFile(compressedCopy,"rw").use{it.fd.sync()}
   val copied=DraftJournal.identity(compressedCopy,cancelled)
   check(copied.length==source.length && copied.sha256==source.sha256){"Original changed while making private copy"}
   val decoded=File(directory,"decoded.wav");decode(compressedCopy,decoded,cancelled)
   WavIO.read(decoded).let{require(it.dataSize>0)}
   check(DraftJournal.identity(original,cancelled)==source){"Original changed while decoding"}
   if(cancelled())throw CancellationException("Editing preparation cancelled")
   return Session(source,directory,decoded,compressedCopy)
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{DraftWorkspace.remove(directory)});throw t}
 }
}
