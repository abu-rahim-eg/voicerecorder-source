package com.fathi.voicerecorder

/** Single operation/disposal ownership, independent of Compose and coroutine scheduling.
 * Caller registers completion before starting work. Dispose cancels, then waits for completion
 * callback before cleanup. A result from a disposed/old operation may not update UI state. */
internal class ProjectOperationOwner(private val cleanup:()->Unit,private val failure:(Throwable)->Unit) {
 private val lock=Any()
 private var next=0L
 private var active:Long?=null
 private var cancel:(()->Unit)?=null
 private var disposed=false
 private var cleaned=false
 fun begin():Long?=synchronized(lock){if(disposed || active!=null)null else (++next).also{active=it}}
 fun attach(token:Long,cancellation:()->Unit){
  val stop=synchronized(lock){
   if(active!=token)true else {cancel=cancellation;disposed}
  }
  if(stop)attempt(cancellation)
 }
 fun current(token:Long):Boolean=synchronized(lock){!disposed && active==token}
 fun complete(token:Long){
  val remove=synchronized(lock){if(active==token){active=null;cancel=null};takeCleanup()}
  if(remove)attempt(cleanup)
 }
 fun dispose(){
  val action: (() -> Unit)?;val remove:Boolean
  synchronized(lock){disposed=true;action=cancel;remove=takeCleanup()}
  action?.let{attempt(it)}
  if(remove)attempt(cleanup)
 }
 private fun takeCleanup():Boolean {if(disposed && active==null && !cleaned){cleaned=true;return true};return false}
 private fun attempt(action:()->Unit){try{action()}catch(e:Throwable){try{failure(e)}catch(_:Throwable){}}}
}
