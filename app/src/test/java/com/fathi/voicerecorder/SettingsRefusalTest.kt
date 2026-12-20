package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Test

/** Every settings refusal names the setting that is wrong and the range it may take, and says nothing was changed.
 * The processors used to answer with one lumped sentence that named no field, which told a blind user nothing about which
 * setting to fix and left him unsure whether his file had been touched. */
class SettingsRefusalTest {
 private fun heard(block:()->Unit):String {
  try { block() } catch (e:IllegalArgumentException) { return e.message ?: "" }
  throw AssertionError("the setting was accepted, so no refusal was heard")
 }
 private fun expect(setting:String,range:String,block:()->Unit) {
  assertEquals("The "+setting+" has to be "+range+". Nothing was changed.",heard(block))
 }
 @Test fun everyRefusalNamesTheSettingAndItsRange() {
  expect("click repair threshold", "from minus 80 to 0 decibels") { ClickRepair.Parameters(thresholdDb=-90.0).validate() }
  expect("contrast", "from 1 to 30") { ClickRepair.Parameters(contrast=0.5).validate() }
  expect("radius", "from 2 to 32 samples") { ClickRepair.Parameters(radius=1).validate() }
  expect("amount", "from 0 to 100 percent") { ClickRepair.Parameters(amount=101).validate() }
  expect("gap threshold", "from minus 100 to 0 decibels") { GapShortening.Parameters(thresholdDb=-101.0).validate() }
  expect("shortest gap", "from 20 milliseconds to 1 minute") { GapShortening.Parameters(minimumMs=10).validate() }
  expect("retained length", "from 0 to 1 minute") { GapShortening.Parameters(retainedMs=60001).validate() }
  expect("amount", "from 0 to 100 percent") { GapShortening.Parameters(amount=-1).validate() }
  expect("fade", "from 0 to 1 second") { GapShortening.Parameters(fadeMs=1001).validate() }
  expect("retained length", "no longer than the shortest gap") { GapShortening.Parameters(minimumMs=800,retainedMs=900).validate() }
  expect("hum fundamental", "from 20 to 200 hertz") { HumRepair.Parameters(fundamentalHz=10.0).validate() }
  expect("harmonics", "from 1 to 20") { HumRepair.Parameters(harmonics=0).validate() }
  expect("Q", "from 1 to 100") { HumRepair.Parameters(q=0.5).validate() }
  expect("amount", "from 0 to 100 percent") { HumRepair.Parameters(amount=200).validate() }
  expect("oversampling", "off or eight times") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,oversampling=2).validate(48000) }
  expect("compressor threshold", "from minus 80 to 0 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,thresholdDb=1.0).validate(48000) }
  expect("ratio", "from 1 to 40") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,ratio=0.5).validate(48000) }
  expect("attack", "from 0 to 200 milliseconds") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,attackMs=201.0).validate(48000) }
  expect("release", "from 1 to 3 seconds") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,releaseMs=0.5).validate(48000) }
  expect("knee", "from 0 to 24 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,kneeDb=25.0).validate(48000) }
  expect("makeup gain", "from minus 24 to 24 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,makeupDb=25.0).validate(48000) }
  expect("drive", "from 0 to 30 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,driveDb=31.0).validate(48000) }
  expect("maximum reduction", "from 0 to 40 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,maximumReductionDb=41.0).validate(48000) }
  expect("ceiling", "from minus 24 to 0 decibels") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,ceilingDb=1.0).validate(48000) }
  expect("lookahead", "from 0 to 50 milliseconds") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,lookaheadMs=51.0).validate(48000) }
  expect("RMS window", "from 1 to 200 milliseconds") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,rmsWindowMs=0.5).validate(48000) }
  expect("wet mix", "from 0 to 100 percent") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR,mix=1.5).validate(48000) }
  expect("de-esser centre frequency", "from 1000 hertz to 45 percent of this file's sample rate, and no more than 16000 hertz") { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.DEESSER,frequencyHz=500.0).validate(48000) }
 }

 @Test fun aSampleRateItCannotWorkWithSaysSo() {
  assertEquals("This file's sample rate is not one Studio Pro can work with. Nothing was changed.",
   heard { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR).validate(4000) })
 }

 @Test fun aSettingThatIsNotARealNumberSaysSo() {
  assertEquals("Every dynamics setting has to be a real number. Nothing was changed.",
   heard { DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR, thresholdDb=Double.NaN).validate(48000) })
 }

 @Test fun theSpeechGateRefusalsNameTheSetting() {
  expect("speech threshold", "from 0 to 100 percent") { SileroAudio.Parameters(threshold=1.5f).validate() }
  expect("release threshold", "no higher than the speech threshold") { SileroAudio.Parameters(releaseThreshold=0.9f).validate() }
  expect("shortest speech", "from 0 to 10 seconds") { SileroAudio.Parameters(minimumSpeechMs=10001).validate() }
  expect("shortest silence", "from 0 to 10 seconds") { SileroAudio.Parameters(minimumSilenceMs=-1).validate() }
  expect("padding", "from 0 to 2 seconds") { SileroAudio.Parameters(paddingMs=2001).validate() }
  expect("attenuation", "from minus 100 to 0 decibels") { SileroAudio.Parameters(attenuationDb=1.0).validate() }
  expect("wet mix", "from 0 to 100 percent") { SileroAudio.Parameters(mix=101).validate() }
  expect("attack", "from 0 to 500 milliseconds") { SileroAudio.Parameters(attackMs=501).validate() }
  expect("release", "from 0 to 2 seconds") { SileroAudio.Parameters(releaseMs=2001).validate() }
 }

 @Test fun theSpectralRegionRefusalsNameTheSetting() {
  expect("lower edge", "0 hertz or above") { SpectralRegion.Settings(fromHz=-1).validate(48000) }
  expect("upper edge", "above the lower edge") { SpectralRegion.Settings(toHz=500).validate(48000) }
  expect("upper edge", "no higher than half this file's sample rate") { SpectralRegion.Settings(toHz=30000).validate(48000) }
  expect("amount", "from 0 to 100 percent") { SpectralRegion.Settings(amount=101).validate(48000) }
  expect("lower level", "from minus 120 to 0 decibels") { SpectralRegion.Settings(lowerDb=-121.0).validate(48000) }
  expect("threshold", "from minus 120 to 0 decibels") { SpectralRegion.Settings(thresholdDb=-121.0).validate(48000) }
  expect("ratio", "from 1 to 40") { SpectralRegion.Settings(ratio=0.5).validate(48000) }
  expect("attack", "from 0 to 2 seconds") { SpectralRegion.Settings(attackMs=2001.0).validate(48000) }
  expect("release", "from 1 millisecond to 5 seconds") { SpectralRegion.Settings(releaseMs=0.5).validate(48000) }
 }

 @Test fun theLimiterRefusalsNameTheSetting() {
  expect("limiter algorithm", "one of the eight it offers") { Limiter.Parameters(algorithm=8).validate() }
  expect("output ceiling", "from minus 30 to 0 decibels") { Limiter.Parameters(ceilingDb=-31.0).validate() }
  expect("look-ahead", "from 0 to 10 milliseconds") { Limiter.Parameters(lookaheadMs=11.0).validate() }
  expect("attack", "from 0 to 10 milliseconds") { Limiter.Parameters(attackMs=11.0).validate() }
  expect("release", "from 10 milliseconds to 1 second") { Limiter.Parameters(releaseMs=5.0).validate() }
  expect("channel link", "from 0 to 100 percent") { Limiter.Parameters(linkPct=101).validate() }
  expect("oversampling", "off or 2 to 32 times") { Limiter.Parameters(oversample=6).validate() }
  expect("input gain", "from minus 24 to 24 decibels") { Limiter.Parameters(inputGainDb=25.0).validate() }
  expect("dither", "off, 16 bit or 24 bit") { Limiter.Parameters(dither=3).validate() }
  expect("mix", "from 0 to 100 percent") { Limiter.Parameters(mixPct=101).validate() }
 }

 @Test fun theDeEsserRefusalsNameTheSetting() {
  expect("Sibilant S centre frequency", "from 3000 hertz to 12 kilohertz") { Deesser.Target(freqHz=2000.0).validate("Sibilant S") }
  expect("Sibilant S threshold", "from minus 60 to 0 decibels") { Deesser.Target(thresholdDb=-61.0).validate("Sibilant S") }
  expect("Sibilant S ratio", "from 1 to 20") { Deesser.Target(ratio=21.0).validate("Sibilant S") }
  expect("Sibilant S most reduction", "from 0 to 30 decibels") { Deesser.Target(maxReductionDb=31.0).validate("Sibilant S") }
  expect("Sibilant S attack", "from a tenth of a millisecond to 50 milliseconds") { Deesser.Target(attackMs=0.05).validate("Sibilant S") }
  expect("Sibilant S release", "from 10 milliseconds to 1 second") { Deesser.Target(releaseMs=5000.0).validate("Sibilant S") }
  expect("Sibilant S mix", "from 0 to 100 percent") { Deesser.Target(mixPct=-1).validate("Sibilant S") }
  expect("Sibilant S hold", "from 0 to 500 milliseconds") { Deesser.Target(holdMs=501.0).validate("Sibilant S") }
  expect("Sibilant S knee", "from 0 to 24 decibels") { Deesser.Target(kneeDb=25.0).validate("Sibilant S") }
 }
}
