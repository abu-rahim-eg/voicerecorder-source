package com.fathi.voicerecorder

/** Bounded diagnostic cause/cleanup/location chain, without speech or full runtime state. */
internal object ErrorSummary {
 fun describe(error:Throwable?):String {
  if(error==null)return ""
  val seen=java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable,Boolean>())
  val parts=mutableListOf<String>()
  fun visit(current:Throwable,relation:String){
   if(parts.size>=8 || !seen.add(current))return
   val location=current.stackTrace.firstOrNull{it.className.startsWith("com.fathi.voicerecorder.")}
   parts+=relation+current.javaClass.simpleName+": "+(current.message ?: "No detail")+(location?.let{" at "+it.fileName+":"+it.lineNumber} ?: "")
   current.cause?.let{visit(it,"caused by ")}
   for(suppressed in current.suppressed.take(4))visit(suppressed,"suppressed cleanup: ")
  }
  visit(error,"")
  return parts.joinToString("; ").take(2000)
 }
}
