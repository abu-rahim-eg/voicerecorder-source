package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class LiveDenoiseDesignTest {
 @Test fun designCannotReenableDisabledEngines() {
  for(engine in listOf(LiveDenoiseDesign.Engine.SPEEX,LiveDenoiseDesign.Engine.WEBRTC_NSX)) {
   val p=LiveDenoiseDesign.assess(engine,16000,16,1);assertFalse(p.permitted);assertTrue(p.issues.any{it.contains("user-disabled")})
  }
  assertFalse(DenoiseAvailability.liveEnabled)
 }
 @Test fun candidatesStayUnavailableEvenWithClaimedQualification() {
  val q=LiveDenoiseDesign.Qualification(true,true,true,true)
  for(engine in listOf(LiveDenoiseDesign.Engine.GTCRN,LiveDenoiseDesign.Engine.DEEP_FILTER)) {
   val contract=LiveDenoiseDesign.contract(engine);val p=LiveDenoiseDesign.assess(engine,contract.rate!!,16,1,q)
   assertFalse(p.permitted);assertEquals(1,p.issues.size);assertTrue(p.issues.single().contains("no approved live capture adapter"))
  }
 }
 @Test fun wrongFormatAndUnqualifiedDeviceWorkAreExplicit() {
  val p=LiveDenoiseDesign.assess(LiveDenoiseDesign.Engine.DEEP_FILTER,44100,24,2)
  assertFalse(p.permitted);assertEquals(6,p.issues.size);assertEquals(480,p.contract.frameSamples)
  assertEquals(256,LiveDenoiseDesign.contract(LiveDenoiseDesign.Engine.GTCRN).frameSamples)
 }
}
