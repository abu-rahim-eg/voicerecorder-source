package com.fathi.voicerecorder

/** Destruction stops capture but leaves audio recovery and terminal session reset to its worker. */
internal object CaptureDestruction {
 fun finish(stopTimer:()->Unit,finishSession:()->Unit,releasePower:()->Unit,destroyService:()->Unit,failure:(String,Throwable)->Unit){
  for((stage,action) in listOf("timer" to stopTimer,"session finish" to finishSession,"power" to releasePower,"service destruction" to destroyService)){
   try{action()}catch(problem:Throwable){try{failure(stage,problem)}catch(_:Throwable){}}
  }
 }
}
