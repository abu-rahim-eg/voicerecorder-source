package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.util.UUID

/** Private append-only evidence, not a capability grant or automatic format selector.
 * DataOutputStream framing avoids delimiter ambiguities. One synced atomic file per entry.
 * Read limits/corruption counts are explicit. No recordings or secrets are stored here. */
internal class CaptureEvidenceHistory(private val directory:File) {
 enum class Kind { DECLARATION, CAPTURE_OBSERVATION, USER_LISTENING_REVIEW }
 data class Entry(val time:Long,val kind:Kind,val environment:String,val configuration:String,val summary:String) {
  fun validate(){require(time>0 && environment.length in 1..4096 && configuration.length in 1..8192 && summary.length in 1..16384)}
 }
 data class Page(val entries:List<Entry>,val corruptFiles:Int,val totalFiles:Int,val truncated:Boolean)
 @Synchronized fun append(entry:Entry){entry.validate();check(!Files.isSymbolicLink(directory.toPath())){"Linked evidence directory is not supported"};check(directory.isDirectory || directory.mkdirs());val file=File(directory,entry.time.toString()+"_"+UUID.randomUUID()+".evidence");val temp=File.createTempFile("pending_",".tmp",directory)
  try {FileOutputStream(temp).use{raw->val out=DataOutputStream(raw);out.writeInt(1);out.writeLong(entry.time);out.writeUTF(entry.kind.name);out.writeUTF(entry.environment);out.writeUTF(entry.configuration);out.writeUTF(entry.summary);out.flush();raw.fd.sync()};Files.move(temp.toPath(),file.toPath())}finally{temp.delete()}}
 @Synchronized fun list(limit:Int=200):Page {require(limit in 1..1000);val files=StoredDirectoryFiles.list(directory).filter{it.extension=="evidence"}.sortedWith(compareByDescending<File>{it.name.substringBefore('_').toLongOrNull() ?: Long.MAX_VALUE}.thenByDescending{it.name});var corrupt=0
  val entries=files.take(limit).mapNotNull{file->try{require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length()<=131072);DataInputStream(file.inputStream()).use{input->require(input.readInt()==1);val e=Entry(input.readLong(),Kind.valueOf(input.readUTF()),input.readUTF(),input.readUTF(),input.readUTF());e.validate();require(input.read()== -1);e}}catch(_:Exception){corrupt++;null}}
  return Page(entries.sortedByDescending{it.time},corrupt,files.size,files.size>limit)
 }
}
