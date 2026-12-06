package com.fathi.voicerecorder

/** Setup owns terminal cleanup until the worker has successfully started. */
internal object CaptureStartup {
 fun run(setup:()->Unit,rollback:()->Unit){
  try{setup()}catch(problem:Throwable){ResourceCleanup.afterFailure(problem,rollback);throw problem}
 }
}
