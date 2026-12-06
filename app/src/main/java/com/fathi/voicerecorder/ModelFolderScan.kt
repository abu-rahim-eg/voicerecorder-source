package com.fathi.voicerecorder

import java.io.IOException
import java.util.concurrent.CancellationException

/** Bounded read-only document discovery. No early return before duplicates can be ruled out. */
internal object ModelFolderScan {
 data class Entry(val id:String,val name:String)
 data class Result(val ids:Set<String>,val match:String?)
 fun scan(targetName:String,next:()->Entry?,cancelled:()->Boolean={false},limit:Int=4096):Result {
  require(targetName.isNotBlank() && limit in 1..4096)
  val ids=mutableSetOf<String>();var found:String?=null;var count=0
  fun checkCancel(){if(cancelled())throw CancellationException("Model folder scan cancelled")}
  while(true){
   checkCancel();val entry=next();checkCancel();if(entry==null)break
   if(++count>limit)throw IOException("Selected model folder exceeds scan limit")
   if(entry.id.isBlank() || !ids.add(entry.id))throw IOException("Invalid or repeated model document identity")
   if(entry.name==targetName){if(found!=null)throw IOException("Duplicate room model filenames; no file chosen");found=entry.id}
  }
  checkCancel();return Result(ids,found)
 }
}
