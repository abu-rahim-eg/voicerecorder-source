package com.fathi.voicerecorder
import java.io.*
import java.nio.file.Files
import java.util.UUID

/** Durable append-only phase adapter for the source-only executor, no provider operations.
 * Directory is one transaction. A failed journal write aborts the coordinator. */
internal class UriTransactionJournal(private val directory:File,private val plan:UriSaveAsNewPlan){
 data class Record(val phase:UriSaveAsNewExecutor.Phase,val uri:String?)
 init{plan.validate()}
 @Synchronized fun append(phase:UriSaveAsNewExecutor.Phase,uri:String?){
  require(!Files.isSymbolicLink(directory.toPath()));val existing=list();val previous=existing.lastOrNull()
  val allowed=when(phase){
   UriSaveAsNewExecutor.Phase.PREPARED->previous==null && uri==null
   UriSaveAsNewExecutor.Phase.CREATED->previous?.phase==UriSaveAsNewExecutor.Phase.PREPARED
   UriSaveAsNewExecutor.Phase.WRITTEN->previous?.phase==UriSaveAsNewExecutor.Phase.CREATED
   UriSaveAsNewExecutor.Phase.VERIFIED->previous?.phase==UriSaveAsNewExecutor.Phase.WRITTEN
   UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN->previous!=null && previous.phase !in listOf(UriSaveAsNewExecutor.Phase.VERIFIED,UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN)
  };check(allowed){"Invalid transaction phase"}
  require(uri==null || uri.startsWith("content://") && uri.length<=8192 && uri!=plan.sourceUri && uri.none{it.code<32})
  if(phase !in listOf(UriSaveAsNewExecutor.Phase.PREPARED,UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN))require(uri!=null)
  if(previous?.uri!=null)require(uri==previous.uri){"Transaction URI changed"}
  check(directory.isDirectory || directory.mkdirs());val target=File(directory,"%03d.phase".format(java.util.Locale.US,existing.size));check(!target.exists());val temp=File(directory,"pending_"+UUID.randomUUID()+".tmp")
  try{FileOutputStream(temp).use{raw->DataOutputStream(raw).apply{writeInt(1);writeUTF(plan.sourceUri);writeUTF(plan.sourceName);writeLong(plan.sourceBytes);writeUTF(plan.sourceSha);writeUTF(plan.destinationTree);writeUTF(plan.destinationName);writeUTF(phase.name);writeUTF(uri ?: "");flush()};raw.fd.sync()};Files.move(temp.toPath(),target.toPath())}finally{temp.delete()}
 }
 @Synchronized fun list():List<Record>{require(!Files.isSymbolicLink(directory.toPath()));val files=StoredDirectoryFiles.list(directory).filter{it.extension=="phase"}.sortedBy{it.name};require(files.size<=8);return files.mapIndexed{i,f->require(f.name=="%03d.phase".format(java.util.Locale.US,i) && f.isFile && !Files.isSymbolicLink(f.toPath()) && f.length()<=65536);DataInputStream(f.inputStream()).use{d->require(d.readInt()==1 && d.readUTF()==plan.sourceUri && d.readUTF()==plan.sourceName && d.readLong()==plan.sourceBytes && d.readUTF()==plan.sourceSha && d.readUTF()==plan.destinationTree && d.readUTF()==plan.destinationName){"Transaction plan changed"};val r=Record(UriSaveAsNewExecutor.Phase.valueOf(d.readUTF()),d.readUTF().ifEmpty{null});require(d.read()== -1);r}}}
}
