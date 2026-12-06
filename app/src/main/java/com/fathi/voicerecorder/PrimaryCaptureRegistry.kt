package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.util.UUID

/** New-capture primary URI registry core only. No migration or automatic source deletion.
 * URI capabilities are deliberately read/share only until provider edits are implemented.
 * This registry does not grant access or establish that a provider URI still exists. */
internal class PrimaryCaptureRegistry(private val directory:File){
 data class Entry(val id:String,val uri:String,val name:String,val bytes:Long,val sha256:String,val created:Long,val recoveryPath:String){
  fun validate(){require(runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false));require(uri.startsWith("content://") && uri.length<=8192 && uri.none{it.code<32});require(name.isNotBlank() && name.length<=1024 && name.none{it=='/' || it=='\\' || it.code<32});require(bytes>0 && sha256.matches(Regex("[0-9a-f]{64}")) && created>0);require(recoveryPath.startsWith('/') && recoveryPath.length<=8192 && recoveryPath.none{it.code<32})}
 }
 data class Page(val entries:List<Entry>,val unreadable:Int)
 @Synchronized fun append(entry:Entry){entry.validate();require(!Files.isSymbolicLink(directory.toPath()));check(directory.isDirectory || directory.mkdirs());val target=File(directory,entry.id+".primary");check(!target.exists() && !Files.isSymbolicLink(target.toPath())){"Primary capture ID already exists"};val temp=File.createTempFile("pending_",".tmp",directory)
  try{FileOutputStream(temp).use{raw->DataOutputStream(raw).apply{writeInt(1);writeUTF(entry.id);writeUTF(entry.uri);writeUTF(entry.name);writeLong(entry.bytes);writeUTF(entry.sha256);writeLong(entry.created);writeUTF(entry.recoveryPath);flush()};raw.fd.sync()};Files.move(temp.toPath(),target.toPath())}finally{temp.delete()}
 }
 @Synchronized fun list():Page{require(!Files.isSymbolicLink(directory.toPath()));val files=StoredDirectoryFiles.list(directory).filter{it.extension=="primary"};require(files.size<=10000){"Primary registry exceeds safe listing bound"};var bad=0;val entries=files.mapNotNull{f->try{require(f.isFile && !Files.isSymbolicLink(f.toPath()) && f.length()<=65536);DataInputStream(f.inputStream()).use{input->require(input.readInt()==1);val e=Entry(input.readUTF(),input.readUTF(),input.readUTF(),input.readLong(),input.readUTF(),input.readLong(),input.readUTF());e.validate();require(f.name==e.id+".primary" && input.read()== -1);e}}catch(_:Exception){bad++;null}};return Page(entries.sortedByDescending{it.created},bad)}
}
