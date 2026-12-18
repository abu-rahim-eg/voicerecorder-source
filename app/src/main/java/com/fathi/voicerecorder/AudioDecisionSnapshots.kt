package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Named private checkpoints, not portable audio bundles or unlimited undo. Never prunes silently. */
internal object AudioDecisionSnapshots {
 val MAX_FILES:Int get()=AppLimits.get(AppLimits.Key.SNAPSHOT_FILES)
 val MAX_BYTES:Long get()=AppLimits.get(AppLimits.Key.SNAPSHOT_MB)*1024L*1024
 fun label(value:String):String {
  val clean=value.trim()
  require(clean.isNotEmpty() && clean.length<=80 && clean.none{it.isISOControl() || it=='/' || it=='\\'}){"Snapshot name must be 1 to 80 characters with no slashes or control characters"}
  require(clean!="." && clean!=".."){ "Choose a readable snapshot name" }
  return clean
 }
 fun save(folder:File,name:String,value:AudioEditListFile.Decisions):File=synchronized(this){
  val title=label(name)
  require(!Files.isSymbolicLink(folder.toPath())){"Snapshot folder cannot be a symbolic link"}
  check(folder.isDirectory || folder.mkdirs())
  val files=folder.listFiles() ?: error("Cannot inspect snapshot storage")
  val snapshots=files.filter{it.extension=="ved"}
  require(snapshots.size<MAX_FILES){"Snapshot limit reached. No saved decisions were deleted."}
  var used=0L
  snapshots.forEach{require(it.isFile && !Files.isSymbolicLink(it.toPath())){"Unexpected entry in snapshot storage"};used=Math.addExact(used,it.length())}
  val encoded=AudioEditListFile.encode(value)
  require(used<=MAX_BYTES && encoded.size<=MAX_BYTES-used){"Snapshot storage limit reached. No saved decisions were deleted."}
  val target=File(folder,title+"__"+System.currentTimeMillis()+"_"+UUID.randomUUID()+".ved")
  AudioEditListFile.saveNew(value,target)
  target
 }
 fun title(file:File)=file.nameWithoutExtension.substringBeforeLast("__",file.nameWithoutExtension)
}
