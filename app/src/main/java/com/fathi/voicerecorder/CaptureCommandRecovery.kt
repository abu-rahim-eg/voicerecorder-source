package com.fathi.voicerecorder

/** A failed command must not remove foreground ownership from an existing capture worker. */
internal object CaptureCommandRecovery {
 fun handle(workerActive:Boolean,report:()->Unit,leaveForeground:()->Unit){
  if(workerActive){report();return}
  try{report()}finally{leaveForeground()}
 }
}
