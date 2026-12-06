package com.fathi.voicerecorder

/** Reviewable source-only contract. Constructing a plan never reads/copies/writes audio.
 * Runtime execution is intentionally absent until explicit user copy/save approval. */
internal data class UriSaveAsNewPlan(
 val sourceUri:String,val sourceName:String,val sourceBytes:Long,val sourceSha:String,
 val destinationTree:String,val destinationName:String,val overwrite:Boolean=false
){
 fun validate(){
  require(sourceUri.startsWith("content://") && sourceUri.length<=8192 && destinationTree.startsWith("content://") && destinationTree.length<=8192)
  require(sourceUri!=destinationTree && !overwrite){"Save-as-new cannot replace its source or overwrite"}
  require(sourceBytes>0 && sourceSha.matches(Regex("[0-9a-f]{64}")))
  for(name in listOf(sourceName,destinationName))require(name.isNotBlank() && name==name.trim() && name.length<=1024 && name !in listOf(".","..") && name.none{it=='/' || it=='\\' || it.code<32})
  require(listOf(sourceUri,destinationTree).none{s->s.any{it.code<32}})
 }
 fun review():String{validate();return "Save a separate new document named "+destinationName+". Original "+sourceName+" must remain unchanged. Exact source byte count and SHA256 must be rechecked before and after. Destination must be newly created, with exact reviewed name and no collision. No automatic overwrite, numbered name, source deletion or hidden local staging. This plan does not execute a copy."}
}
