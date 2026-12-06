package com.fathi.voicerecorder

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.util.UUID
import java.util.concurrent.CancellationException

/** Exact pin restoration only. Preserve an invalid regular file as a verified byte-for-byte backup.
 * Refuse links/directories. Same-directory moves are not a lock against arbitrary concurrent writers. */
internal class ModelRepairStore(private val directory:File) {
 data class Result(val bytes:ByteArray,val preserved:File?)
 @Synchronized fun restore(name:String,size:Int,sha:String,seed:()->InputStream,cancelled:()->Boolean={false}):Result {
  require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")));PinnedModelBytes.validateMetadata(size,sha)
  fun checkCancel(){if(cancelled())throw CancellationException("Model repair cancelled")}
  checkCancel();check(!Files.isSymbolicLink(directory.toPath()) && directory.parentFile?.let{!Files.isSymbolicLink(it.toPath())}!=false){"Linked model directory refused"}
  check(directory.isDirectory || directory.mkdirs()){"Model directory unavailable"}
  val target=File(directory,name);check(!Files.isSymbolicLink(target.toPath())){"Linked model file refused"}
  var previous:DraftJournal.Identity?=null
  if(!Files.notExists(target.toPath(),NOFOLLOW_LINKS)) {
   check(target.isFile){"Model target is not a regular file"}
   previous=DraftJournal.identity(target,cancelled)
   try{return Result(target.inputStream().use{PinnedModelBytes.read(it,size,sha,cancelled)},null)}catch(e:CancellationException){throw e}catch(_:IllegalStateException){}catch(_:java.io.EOFException){}
  }
  val bytes=seed().use{PinnedModelBytes.read(it,size,sha,cancelled)}
  val temp=File.createTempFile(".repair_",".part",directory);var preserved:File?=null
  try {
   FileOutputStream(temp).use{it.write(bytes);it.fd.sync()};temp.inputStream().use{PinnedModelBytes.read(it,size,sha,cancelled)}
   checkCancel()
   if(previous!=null) {
    check(DraftJournal.identity(target,cancelled)==previous && !Files.isSymbolicLink(target.toPath())){"Model changed before repair"}
    val backup=File(directory,name+".preserved_"+UUID.randomUUID())
    // No replacement of either target. Keep the old bytes, even if later publication fails.
    Files.move(target.toPath(),backup.toPath());preserved=backup
    check(DraftJournal.identity(backup,cancelled).let{it.length==previous.length && it.sha256==previous.sha256}){"Preserved model backup changed"}
   }
   checkCancel();Files.move(temp.toPath(),target.toPath())
   target.inputStream().use{PinnedModelBytes.read(it,size,sha,cancelled)}
   return Result(bytes,preserved)
  } finally {temp.delete()}
 }
}
