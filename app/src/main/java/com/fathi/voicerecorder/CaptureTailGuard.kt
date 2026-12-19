package com.fathi.voicerecorder

/** Never retry a failed sink: it may already have partially written bytes or applied DSP.
 * Capture failures can still drain accepted buffered audio exactly once. */
internal class CaptureTailGuard {
 var sinkFailed=false;private set
 private var drained=false
 fun write(block:()->Unit){check(!sinkFailed){"Capture sink already failed"};try{block()}catch(t:Throwable){sinkFailed=true;throw t}}
 fun drain(cancelled:Boolean,block:()->Unit){if(drained)return;drained=true;if(!cancelled && !sinkFailed)block()}
}

/** Automatic duration is a file-frame count, never a continuously running wall clock. */
internal object CaptureNotificationTiming {
 fun chronometer(automatic:Boolean,manualPaused:Boolean)=!automatic && !manualPaused
 fun text(automatic:Boolean,waiting:Boolean,manualPaused:Boolean,writtenMs:Long,shorteningOnly:Boolean=false):String {
  require(writtenMs>=0)
  val duration=SpokenTime.positionFromMilliseconds((writtenMs/1000)*1000)
  return when {
   manualPaused->"Paused at "+duration
   automatic && shorteningOnly->"Live silence shortening. Saved: "+duration
   automatic && waiting->"Automatic capture waiting for threshold. Saved: "+duration
   automatic->"Automatic capture. Saved: "+duration
   else->"Recording audio"
  }
 }
}
