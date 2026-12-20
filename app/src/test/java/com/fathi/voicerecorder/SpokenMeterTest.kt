package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class SpokenMeterTest {
 @Test fun silence(){
  val l=SpokenMeter.measure(FloatArray(200));assertNull(l.peakDb);assertTrue(SpokenMeter.describe(l,2.0,"0:01").endsWith("Silence."))
  assertNull(SpokenMeter.measure(FloatArray(0)).rmsDb)
 }
 @Test fun halfScaleSquareIsAboutMinusSix(){
  val s=FloatArray(400){0.5f};val l=SpokenMeter.measure(s)
  assertEquals(-6.02,l.peakDb!!,0.05);assertEquals(-6.02,l.rmsDb!!,0.05);assertFalse(l.clipped)
  assertTrue(SpokenMeter.describe(l,2.0,"0:05").contains("No clipping"))
 }
 @Test fun channelsAndClipping(){
  val s=FloatArray(10);s[0]=1.0f;s[3]=0.1f
  val l=SpokenMeter.measure(s);assertTrue(l.clipped);assertEquals(0.0,l.leftPeakDb!!,0.001);assertEquals(-20.0,l.rightPeakDb!!,0.01)
  assertTrue(SpokenMeter.describe(l,2.0,"0:00").contains("Warning"))
 }
  @Test fun theWindowAheadIsSpokenInHundredths(){
   val l=SpokenMeter.measure(FloatArray(200){10000f})
   assertTrue(SpokenMeter.describe(l,2.0,"0:05").contains("next 2 seconds of audio"))
   assertTrue(SpokenMeter.describe(l,0.25,"0:05").contains("next 25 hundredths of audio"))
  }

 @Test fun theSpokenLevelIsWholeDecibelsAndSaysMinus(){
  val s=FloatArray(2*48000){if(it%2==0)0.5f else 0.25f}
  val line=SpokenMeter.describe(SpokenMeter.measure(s),1.0,"0 seconds")
  assertFalse(line,Regex("[0-9]\\.[0-9]").containsMatchIn(line))
  assertTrue(line,line.contains("Peak minus 6 decibels"))
 }
}
