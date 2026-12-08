package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Durable publication breadcrumbs, not instructions to retry/create/delete provider objects.
 * A process can die between provider creation and URI persistence. Pending means uncertain.
 * All recovery is inspection-only; no automatic provider mutation. */
internal class PrimaryPublicationJournal(private val directory:File){
 enum class Phase{PENDING,CREATED,VERIFIED,REGISTERED}
 companion object {
  /** The publication step said in words, so no enum name reaches the user. */
  fun spoken(phase:Phase):String=when(phase){Phase.PENDING->"pending, nothing written yet";Phase.CREATED->"created, not verified yet";Phase.VERIFIED->"verified, not registered yet";Phase.REGISTERED->"registered"}
 }
 data class Entry(val id:String,val phase:Phase,val tree:String,val source:String,val name:String,val bytes:Long,val sha:String,val created:Long,val uri:String=""){
  fun validate(){require(runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false));require(tree.startsWith("content://") && tree.length<=8192);require(source.startsWith('/') && source.length<=8192);require(name.isNotBlank() && name.length<=1024 && name.none{it=='/' || it=='\\' || it.code<32});require(bytes>0 && sha.matches(Regex("[0-9a-f]{64}")) && created>0);require(uri.length<=8192 && (uri.isEmpty() || uri.startsWith("content://")));require(phase==Phase.PENDING || uri.isNotEmpty());require(listOf(tree,source,uri).none{s->s.any{it.code<32}})}
 }
 data class Page(val entries:List<Entry>,val unreadable:Int)
 private fun target(id:String):File{require(runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false));require(!Files.isSymbolicLink(directory.toPath()));return File(directory,id+".publication").also{require(!Files.isSymbolicLink(it.toPath()))}}
 @Synchronized fun start(e:Entry){e.validate();require(e.phase==Phase.PENDING && e.uri.isEmpty());val f=target(e.id);check(!f.exists());write(e,f,false)}
 @Synchronized fun advance(id:String,phase:Phase,uri:String):Entry{val f=target(id);val previous=read(f);require(phase.ordinal==previous.phase.ordinal+1);require(previous.uri.isEmpty() || previous.uri==uri);val next=previous.copy(phase=phase,uri=uri);next.validate();write(next,f,true);return next}
 @Synchronized fun list():Page{require(!Files.isSymbolicLink(directory.toPath()));val files=StoredDirectoryFiles.list(directory).filter{it.extension=="publication"};require(files.size<=10000);var bad=0;val entries=files.mapNotNull{try{read(it)}catch(_:Exception){bad++;null}};return Page(entries.sortedByDescending{it.created},bad)}
 private fun read(f:File):Entry{require(f.isFile && !Files.isSymbolicLink(f.toPath()) && f.length()<=65536);return DataInputStream(f.inputStream()).use{d->require(d.readInt()==1);val e=Entry(d.readUTF(),Phase.valueOf(d.readUTF()),d.readUTF(),d.readUTF(),d.readUTF(),d.readLong(),d.readUTF(),d.readLong(),d.readUTF());e.validate();require(f.name==e.id+".publication" && d.read()== -1);e}}
 private fun write(e:Entry,f:File,replace:Boolean){check(directory.isDirectory || directory.mkdirs());val temp=File.createTempFile("pending_",".tmp",directory);try{FileOutputStream(temp).use{raw->DataOutputStream(raw).apply{writeInt(1);writeUTF(e.id);writeUTF(e.phase.name);writeUTF(e.tree);writeUTF(e.source);writeUTF(e.name);writeLong(e.bytes);writeUTF(e.sha);writeLong(e.created);writeUTF(e.uri);flush()};raw.fd.sync()};if(replace)Files.move(temp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)else Files.move(temp.toPath(),f.toPath())}finally{temp.delete()}}
}
