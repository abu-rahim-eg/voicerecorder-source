package com.fathi.voicerecorder.ui
import org.junit.Assert.*
import org.junit.Test

/** Settings never dresses a failed read as a device that declares nothing, and clearing the log asks first. */
class SettingsCopyTest {
 @Test fun aFailedReadIsNotReportedAsNothingDeclared(){
  val withReason=SettingsCopy.declarationsUnreadable("SecurityException")
  assertTrue(withReason.startsWith("Could not read"))
  assertTrue(withReason.contains("Reason: SecurityException."))
  assertFalse(withReason.contains("No sample-rate candidates declared"))
  val withoutReason=SettingsCopy.declarationsUnreadable(null)
  assertTrue(withoutReason.contains("The device did not say why."))
  assertTrue(withoutReason.contains("Nothing was changed"))
 }
 @Test fun clearingTheLogSaysItCannotBeUndone(){
  assertTrue(SettingsCopy.CLEAR_LOG_QUESTION.contains("cannot be undone"))
  assertTrue(SettingsCopy.CLEAR_LOG_QUESTION.contains("whole log"))
 }
}
