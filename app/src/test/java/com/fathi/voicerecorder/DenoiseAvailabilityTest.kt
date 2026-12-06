package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class DenoiseAvailabilityTest {
 @Test fun disabledEnginesAreNotSelectableAndRejectHiddenActivation() {
  for(name in listOf("SpeexDSP","WebRTC NSx","Spectral profile")) {
   assertFalse(DenoiseAvailability.available(name));try{DenoiseAvailability.requireAvailable(name);fail()}catch(_:IllegalStateException){}
  }
  for(name in listOf("GTCRN"))DenoiseAvailability.requireAvailable(name)
  assertFalse(DenoiseAvailability.liveEnabled)
  assertFalse(DenoiseAvailability.available("NSNet2 16k"));assertFalse(DenoiseAvailability.available("NSNet2 48k"))
 }
 @Test fun staleEnabledLiveSettingsCannotActivateButKeepStoredParameters() {
  for(engine in LiveDenoise.Engine.values()) {
   val stored=LiveDenoise(true,false,47,-32,engine,3)
   val effective=DenoiseAvailability.effectiveLive(stored)
   assertFalse(effective.enabled);assertFalse(effective.active);assertTrue(stored.enabled)
   assertEquals(stored.copy(enabled=false),effective)
  }
 }
}
