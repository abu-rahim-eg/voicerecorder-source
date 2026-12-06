package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class TruePeakGuardTest {
 @Test fun attenuationNeverBoostsAndReservesHeadroom() {
  assertEquals(1.0,TruePeakGuard.attenuation(.01,-1.0),0.0)
  assertEquals(1.0,TruePeakGuard.attenuation(0.0,-1.0),0.0)
  val gain=TruePeakGuard.attenuation(1.4,-1.0)
  assertTrue(gain<1);assertEquals(-1.5,20*kotlin.math.log10(1.4*gain),1e-10)
 }
}
