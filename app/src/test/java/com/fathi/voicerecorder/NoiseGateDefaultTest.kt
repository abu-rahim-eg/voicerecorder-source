package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** Measured proof for the noise gate default: the old values left a real recording's pauses unchanged. */
class NoiseGateDefaultTest {
 private fun steadyRms(p:NoiseGateAudio.Parameters,amplitude:Double,rate:Int=44100):Double{
  val processor=NoiseGateAudio.Processor(p,rate,1)
  val frames=rate
  var sum=0.0
  var count=0
  for(i in 0 until frames){
   val frame=floatArrayOf((amplitude*sin(2*PI*220.0*i/rate)).toFloat())
   processor.process(frame)
   if(i>=frames/2){sum+=frame[0].toDouble()*frame[0].toDouble();count++}
  }
  return sqrt(sum/count)
 }
 private fun reductionDb(amplitude:Double,out:Double)=20.0*Math.log10(amplitude/sqrt(2.0)/out)

 @Test fun defaultsAreTheAudibleValuesAndTheGentlePresetKeepsTheOldOnes(){
  val d=NoiseGateAudio.Parameters()
  assertEquals(-30.0,d.thresholdDb,0.0)
  assertEquals(80.0,d.reductionDb,0.0)
  assertEquals(80.0,d.holdMs,0.0)
  assertEquals(120.0,d.releaseMs,0.0)
  val g=NoiseGateAudio.Parameters.GENTLE
  assertEquals(-40.0,g.thresholdDb,0.0)
  assertEquals(40.0,g.reductionDb,0.0)
  assertEquals(100.0,g.holdMs,0.0)
  assertEquals(150.0,g.releaseMs,0.0)
  assertNotEquals(d,g)
 }

 @Test fun aPauseJustBelowTheOldThresholdIsQuietedAtTheDefaultAndLeftAloneByTheGentlePreset(){
  // minus 34 dBFS: the band a real room sits in. The old default opened on it, which is why it was inaudible.
  val amplitude=0.02
  val gentleOut=steadyRms(NoiseGateAudio.Parameters.GENTLE,amplitude)
  assertTrue("gentle preset changed it by "+reductionDb(amplitude,gentleOut)+" dB",reductionDb(amplitude,gentleOut)<0.5)
  val defaultOut=steadyRms(NoiseGateAudio.Parameters(),amplitude)
  assertTrue("default only reached "+reductionDb(amplitude,defaultOut)+" dB",reductionDb(amplitude,defaultOut)>=40.0)
 }

 @Test fun aPauseNearTheMeasuredNoiseFloorIsQuietedAtTheDefault(){
  val amplitude=0.003
  val out=steadyRms(NoiseGateAudio.Parameters(),amplitude)
  assertTrue("default only reached "+reductionDb(amplitude,out)+" dB",reductionDb(amplitude,out)>=40.0)
 }

 @Test fun speechLevelSoundIsLeftAloneAtTheDefault(){
  val amplitude=0.3
  val out=steadyRms(NoiseGateAudio.Parameters(),amplitude)
  assertEquals(amplitude/sqrt(2.0),out,(amplitude/sqrt(2.0))*0.01)
 }

 @Test fun describeSaysWhatItWillDo(){
  assertEquals("I will quiet sound below minus 30 decibels by up to 80 decibels, open within 5 milliseconds, and close 120 milliseconds after the sound drops",NoiseGateAudio.describe(NoiseGateAudio.Parameters()))
  assertEquals("I will leave everything as it is, because the closed reduction is zero",NoiseGateAudio.describe(NoiseGateAudio.Parameters(reductionDb=0.0)))
 }
}
