package com.fathi.voicerecorder.ui
import org.junit.Assert.*
import org.junit.Test

/** Recording before or after a file never refuses silently: when a recording is running, it says so. */
class ContinueRecordingRefusalTest {
 @Test fun aRunningRecordingIsNamed(){
  val reason=continueRecordingRefusal(true)
  assertNotNull(reason)
  assertTrue(reason!!.contains("already running"))
  assertTrue(reason.contains("Stop it"))
 }
 @Test fun nothingIsSaidWhenItCanStart(){
  assertNull(continueRecordingRefusal(false))
 }
}
