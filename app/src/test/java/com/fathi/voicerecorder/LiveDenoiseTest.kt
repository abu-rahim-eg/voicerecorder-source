package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class LiveDenoiseTest {
 @Test fun supportedFormatsAndBypassPolicyAreExplicit() {
  assertFalse(LiveDenoise().active);assertFalse(LiveDenoise(enabled=true,bypass=true).active);assertFalse(LiveDenoise(enabled=true,amount=0).active)
  for(rate in SpeexAudio.rates)for(ch in 1..2)LiveDenoise(enabled=true).requireFormat(rate,16,ch)
  for(bits in listOf(24,32))try{LiveDenoise(enabled=true).requireFormat(48000,bits,2);fail()}catch(_:IllegalArgumentException){}
  try{LiveDenoise(enabled=true).requireFormat(96000,16,1);fail()}catch(_:IllegalArgumentException){}
  LiveDenoise().requireFormat(96000,32,2)
 }
 @Test fun continuationRetainsSessionDenoiseSettingsRatherThanMutatingTheirMeaning() {
  val c=CaptureConfig(Format.WAV,16000,16,128000,false,Source.MIC_BOTTOM,liveDenoise=LiveDenoise(true,false,50,-30))
  assertEquals(50,c.liveDenoise.amount);assertTrue(c.liveDenoise.active)
 }
 @Test fun webRtcExplicitRatesPoliciesAndExistingDefaults() {
  assertEquals(LiveDenoise.Engine.SPEEX,LiveDenoise().engine)
  for(policy in 0..3)for(rate in listOf(8000,16000))for(ch in 1..2)LiveDenoise(true,engine=LiveDenoise.Engine.WEBRTC_NSX,policy=policy).requireFormat(rate,16,ch)
  for(rate in listOf(32000,44100,48000))try{LiveDenoise(true,engine=LiveDenoise.Engine.WEBRTC_NSX).requireFormat(rate,16,1);fail()}catch(_:IllegalArgumentException){}
  for(policy in listOf(-1,4))try{LiveDenoise(engine=LiveDenoise.Engine.WEBRTC_NSX,policy=policy).validate();fail()}catch(_:IllegalArgumentException){}
  LiveDenoise(true,true,engine=LiveDenoise.Engine.WEBRTC_NSX).requireFormat(48000,32,2)
 }
}
