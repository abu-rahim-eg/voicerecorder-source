package com.fathi.voicerecorder

/** Attempt every independent release, then surface the first failure with later failures attached. */
internal object ResourceCleanup {
 fun afterFailure(primary:Throwable,vararg actions:()->Unit) {
  try {all(*actions)} catch(cleanup:Throwable) {if(primary!==cleanup) primary.addSuppressed(cleanup)}
 }
 fun all(vararg actions:()->Unit) {
  var failure:Throwable?=null
  for(action in actions) try {action()} catch(t:Throwable) {
   if(failure==null) failure=t else if(failure!==t) failure.addSuppressed(t)
  }
  failure?.let {throw it}
 }
}
