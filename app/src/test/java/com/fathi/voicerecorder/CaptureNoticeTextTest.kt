package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** Every capture event that used to reach only the log must have one sentence a person can hear. */
class CaptureNoticeTextTest {

 @Test fun everyCaptureNoticeIsOneCompleteSentenceAndTheyAllDiffer() {
  val texts = SpokenProgress.CaptureNotice.values().map { SpokenProgress.notice(it) }
  assertEquals(SpokenProgress.CaptureNotice.values().size, texts.toSet().size)
  for (text in texts) {
   assertTrue(text, text.first().isUpperCase())
   assertTrue(text, text.endsWith("."))
   assertTrue(text, text.length > 20)
  }
 }

 @Test fun theNoticesThatMeanNoFileSaySoAndTheKeptAudioOneSaysItIsSaved() {
  assertTrue(SpokenProgress.notice(SpokenProgress.CaptureNotice.NOTHING_CAPTURED).contains("no file was saved"))
  assertTrue(SpokenProgress.notice(SpokenProgress.CaptureNotice.ENCODER_COULD_NOT_FINISH).contains("no file was saved"))
  assertTrue(SpokenProgress.notice(SpokenProgress.CaptureNotice.READ_ERROR_KEPT_AUDIO).contains("is saved"))
 }

 @Test fun theSystemAudioNoteNamesTheFormatItForces() {
  assertTrue(SpokenProgress.systemAudioNote().contains("WAV"))
  assertTrue(SpokenProgress.systemAudioNote().contains("16-bit"))
 }
}
