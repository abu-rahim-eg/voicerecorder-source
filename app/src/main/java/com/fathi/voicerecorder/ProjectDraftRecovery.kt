package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID

/** Private versioned decision checkpoints only. Explicit restore; no audio or automatic relink. */
internal class ProjectDraftRecovery(private val directory:File) {
 data class Entry(val filename:String,val projectName:String,val modified:Long)
 data class Inspection(val entries:List<Entry>,val unreadable:Int)
 private fun root(create:Boolean){
  if(create && !directory.exists())check(directory.mkdirs()) {"Draft directory unavailable"}
  require(directory.isDirectory && !Files.isSymbolicLink(directory.toPath())) {"Invalid draft directory"}
 }
 @Synchronized fun save(project:MultitrackProject):Entry {
  root(true)
  val bytes=MultitrackProjectFile.encode(project)
  val digest=MessageDigest.getInstance("SHA-256").digest(bytes)
  val destination=File(directory,"draft_"+System.currentTimeMillis()+"_"+UUID.randomUUID()+".vrd")
  TemporaryAudioFile.withFile(".draft_",".part",directory){temp->
   java.io.FileOutputStream(temp).use{file->val out=java.io.DataOutputStream(file);out.writeInt(0x56524431);out.writeInt(bytes.size);out.write(digest);out.write(bytes);out.flush();file.fd.sync()}
   check(readFile(temp)==project) {"Draft checkpoint verification failed"}
   Files.move(temp.toPath(),destination.toPath())
  }
  // Prune only recognizable owned checkpoints, never audio or unrelated directory contents.
  val own=files().filter{it.name!=destination.name}.sortedWith(compareByDescending<File>{it.lastModified()}.thenBy{it.name})
  own.drop(2).forEach{check(it.delete()) {"New draft saved, but old checkpoint cleanup failed"}}
  return Entry(destination.name,project.name,destination.lastModified())
 }
 @Synchronized fun inspect():Inspection {
  if(!directory.exists())return Inspection(emptyList(),0)
  root(false);var unreadable=0
  val entries=files().mapNotNull{file->try{val p=readFile(file);Entry(file.name,p.name,file.lastModified())}catch(_:Exception){unreadable++;null}}
  return Inspection(entries.sortedWith(compareByDescending<Entry>{it.modified}.thenBy{it.filename}),unreadable)
 }
 @Synchronized fun restore(filename:String):MultitrackProject {
  root(false);require(owned(filename)) {"Invalid draft filename"}
  val file=File(directory,filename)
  require(file.isFile && !Files.isSymbolicLink(file.toPath())) {"Draft unavailable"}
  return readFile(file)
 }
 private fun owned(name:String)=name.matches(Regex("draft_[0-9]+_[0-9a-f-]{36}[.]vrd"))
 private fun files():List<File> = requireNotNull(directory.listFiles()).filter{owned(it.name) && it.isFile && !Files.isSymbolicLink(it.toPath())}
 private fun readFile(file:File):MultitrackProject=file.inputStream().use{stream->
  val input=java.io.DataInputStream(stream)
  require(input.readInt()==0x56524431) {"Unsupported draft checkpoint"}
  val size=input.readInt();require(size in 1..16*1024*1024) {"Draft checkpoint too large"}
  val digest=ByteArray(32);input.readFully(digest);val bytes=ByteArray(size);input.readFully(bytes);require(input.read()==-1) {"Trailing draft bytes"}
  check(MessageDigest.isEqual(digest,MessageDigest.getInstance("SHA-256").digest(bytes))) {"Draft checksum mismatch"}
  MultitrackProjectFile.decode(bytes.inputStream())
 }
}
