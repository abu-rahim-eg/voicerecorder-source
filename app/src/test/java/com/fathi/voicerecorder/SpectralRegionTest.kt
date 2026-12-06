package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class SpectralRegionTest {
 @Test fun muteLowerAndAmountHaveIndependentMeaning() {
  assertEquals(0.0,SpectralRegion.Envelope(SpectralRegion.Settings(),10.0).gain(.1),0.0)
  assertEquals(.5,SpectralRegion.Envelope(SpectralRegion.Settings(amount=50),10.0).gain(.1),0.0)
  assertEquals(1.0,SpectralRegion.Envelope(SpectralRegion.Settings(amount=0),10.0).gain(.1),0.0)
  val gain=SpectralRegion.Envelope(SpectralRegion.Settings(mode=SpectralRegion.Mode.LOWER,lowerDb=-6.020599913),10.0).gain(.1)
  assertEquals(.5,gain,1e-9)
 }
 @Test fun compressionActsOnlyAboveThresholdAndReleases() {
  val envelope=SpectralRegion.Envelope(SpectralRegion.Settings(mode=SpectralRegion.Mode.COMPRESS,thresholdDb=-40.0,ratio=4.0,attackMs=0.0,releaseMs=100.0),10.0)
  assertEquals(1.0,envelope.gain(.001),1e-12)
  val compressed=envelope.gain(.1);assertEquals(Math.pow(10.0,-15.0/20),compressed,1e-12)
  val released=envelope.gain(.001);assertTrue(released>compressed && released<1.0)
  repeat(1000) {envelope.gain(.001)};assertEquals(1.0,envelope.gain(.001),1e-9)
 }
 @Test fun ratioOneAndDisabledAreNeutral() {
  assertEquals(1.0,SpectralRegion.Envelope(SpectralRegion.Settings(mode=SpectralRegion.Mode.COMPRESS,ratio=1.0),10.0).gain(1.0),0.0)
  assertEquals(1.0,SpectralRegion.Envelope(SpectralRegion.Settings(enabled=false),10.0).gain(1.0),0.0)
 }
}
