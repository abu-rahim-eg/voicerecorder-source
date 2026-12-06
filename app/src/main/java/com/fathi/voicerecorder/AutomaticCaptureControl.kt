package com.fathi.voicerecorder

/** Raw-level controller, independent of range muting and the manual RecordingSession pause.
 * Arming is explicit. No file IO or microphone access. Equality counts as reaching threshold.
 * A2 source has a strict-greater comparison and a zero-fill compatibility mode; this controller
 * follows the later requested threshold-reaching and actual auto-pause semantics instead. */
class AutomaticCaptureControl(val settings:Settings,val rate:Int) {
 data class Settings(val thresholdDb:Int,val quietSeconds:Int,val retainedSilenceSeconds:Int) {
  init {require(thresholdDb in -90..0 && quietSeconds in 1..60 && retainedSilenceSeconds in 1..60)}
 }
 enum class State { DISARMED, WAITING, RECORDING, AUTO_PAUSED, MANUAL_PAUSED }
 enum class Transition { NONE, RESUME, PAUSE }
 var state=State.DISARMED;private set
 private var quietFrames=0L
 init {require(rate in 8000..192000)}
 fun arm(){check(state==State.DISARMED);quietFrames=0;state=State.WAITING}
 fun disarm(){quietFrames=0;state=State.DISARMED}
 fun manualPause(){check(state!=State.DISARMED);quietFrames=0;state=State.MANUAL_PAUSED}
 fun manualResume(){check(state==State.MANUAL_PAUSED);quietFrames=0;state=State.RECORDING}
 fun observe(dbfs:Double,frames:Int):Transition {
  require((dbfs.isFinite() || dbfs==Double.NEGATIVE_INFINITY) && frames>0)
  if(state==State.DISARMED || state==State.MANUAL_PAUSED)return Transition.NONE
  val loud=dbfs>=settings.thresholdDb
  if(state==State.WAITING || state==State.AUTO_PAUSED){if(!loud)return Transition.NONE;quietFrames=0;state=State.RECORDING;return Transition.RESUME}
  if(loud){quietFrames=0;return Transition.NONE}
  val limit=rate.toLong()*settings.quietSeconds;quietFrames=minOf(limit,quietFrames+frames)
  if(quietFrames==limit){quietFrames=0;state=State.AUTO_PAUSED;return Transition.PAUSE}
  return Transition.NONE
 }
}
