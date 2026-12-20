package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** A format change must say what it changed; a saved setting must come back exactly as it was saved. */
class SettingsDefaultsTest {

 @Test fun switchingToACompressedFormatSaysWhatTheRateBecame() {
  val result = SettingsNormalization.normalize(Format.MP3, 96000, 16, 128, false)
  assertEquals(44100, result.sampleRate)
  assertEquals(1, result.changes.size)
  val line = result.changes.first()
  assertTrue(line, line.contains("Sample rate changed from"))
  assertTrue(line, line.contains("96 kilohertz"))
  assertTrue(line, line.contains("44100 hertz"))
  assertTrue(line, line.contains("MP3"))
 }

 @Test fun aCombinationTheFormatAcceptsChangesNothingAndSaysNothing() {
  val result = SettingsNormalization.normalize(Format.WAV, 48000, 16, 128, true)
  assertTrue(result.changes.isEmpty())
  assertEquals(48000, result.sampleRate)
  assertEquals(16, result.bitDepth)
  assertTrue(result.stereo)
 }

 @Test fun amrForcesMonoAndSaysSo() {
  val result = SettingsNormalization.normalize(Format.AMR, 48000, 16, 128, true)
  assertEquals(8000, result.sampleRate)
  assertFalse("AMR is mono", result.stereo)
  assertTrue(result.changes.any { it.contains("mono") })
 }

 @Test fun ratesAreNamedInKilohertz() {
  assertEquals("48 kilohertz", SettingsNormalization.rateText(48000))
  assertEquals("44100 hertz", SettingsNormalization.rateText(44100))
  assertEquals("8 kilohertz", SettingsNormalization.rateText(8000))
  assertEquals("22050 hertz", SettingsNormalization.rateText(22050))
 }

 @Test fun splitAtPausesSavesAndRestoresEveryFieldIncludingKeepPauses() {
  val saved = PauseSplit.Params(1200, -50.0, 600, 150, false)
  val back = PauseDefaults.decode(PauseDefaults.encode(saved))
  assertEquals(saved, back)
  assertFalse("keep pauses must survive a save", back.keepPauses)
 }

 @Test fun aMissingOrDamagedPauseValueFallsBackToTheDefaultInsteadOfThrowing() {
  val back = PauseDefaults.decode(mapOf(PauseDefaults.MS to "not a number", PauseDefaults.KEEP to "no"))
  assertEquals(PauseSplit.Params(), back)
 }
}
