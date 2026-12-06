package com.fathi.voicerecorder

/** Pure rules for Exit and for spoken battery warnings. */
internal object AppExit {
 enum class Step { FINISH_RECORDING_FIRST, CLOSE_NOW }
 /** A recording, paused or not, is finished and saved before the app closes. */
 fun plan(recordingActive:Boolean):Step=if(recordingActive)Step.FINISH_RECORDING_FIRST else Step.CLOSE_NOW
 const val WAIT_MS=20000L
 /** Spoken wording for the exit steps. */
 fun spoken(step:Step)=if(step==Step.FINISH_RECORDING_FIRST)"Finishing and saving the recording, then closing" else "Closing Studio Pro"
}

/** Says a warning once when the level falls to a threshold. Charging or recovering 5 points re-arms it. */
internal class BatteryWatch(private val low:Int,private val critical:Int) {
 private var spokenLow=false;private var spokenCritical=false
 fun update(percent:Int,charging:Boolean):String? {
  if(percent<0)return null
  if(charging || percent>low+5){spokenLow=false;spokenCritical=false;return null}
  if(percent<=critical && !spokenCritical){spokenCritical=true;spokenLow=true;return "Battery is very low, "+percent+" percent. Save your work and charge the phone."}
  if(percent<=low && percent>critical && !spokenLow){spokenLow=true;return "Battery is low, "+percent+" percent."}
  return null
 }
}
