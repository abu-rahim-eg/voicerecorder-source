package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** A spoken slope is the slope that is applied: a pass filter builds 6, 12, 24, 36 or 48 decibels per octave. */
class EqSlopeDeliveryTest {
 @Test fun typedSlopesSnapToTheOnesTheChainBuilds(){
  assertEquals(6,EqSpeech.parseSlope("6"))
  assertEquals(12,EqSpeech.parseSlope("12"))
  assertEquals(12,EqSpeech.parseSlope("18"))
  assertEquals(24,EqSpeech.parseSlope("30"))
  assertEquals(36,EqSpeech.parseSlope("42"))
  assertEquals(48,EqSpeech.parseSlope("48"))
  assertNull(EqSpeech.parseSlope("9"))
  assertNull(EqSpeech.parseSlope("54"))
 }
 @Test fun aSavedSlopeIsTheOneThatGetsApplied(){
  val band=EqBand(1,freqHz=1000f,q=4.32f,type=FilterType.LOW_PASS,slopeDb=18)
  val restored=EqSnapshot.decode(EqSnapshot(0f,false,listOf(band)).encode())!!
  assertEquals(12,restored.bands[0].slopeDb)
  assertTrue(EqSpeech.sentence(restored.bands[0]).contains("slope 12 decibels per octave"))
 }
}
