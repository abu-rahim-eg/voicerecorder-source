package com.fathi.voicerecorder

/** One monitor orders calibration claims and recording starts against the same session. */
internal class CaptureOwnership(private val session:RecordingSession) {
 private var calibration=false
 @Synchronized fun claimCalibration():Boolean {
  if(calibration || session.state!=RecordingSession.State.IDLE)return false
  calibration=true;return true
 }
 @Synchronized fun releaseCalibration(){calibration=false}
 @Synchronized fun startRecording():Boolean {
  check(!calibration){"Stop microphone calibration before recording"}
  return session.start()
 }
}

internal object CaptureCalibrationLease {
 private val owner=CaptureOwnership(RecorderService.session)
 fun claim()=owner.claimCalibration()
 fun release()=owner.releaseCalibration()
 fun startRecording()=owner.startRecording()
}
