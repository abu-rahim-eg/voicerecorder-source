package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class DeepFilterSettingsTest {
 @Test fun defaultsAndResetAreNativeValues(){val p=DeepFilterSettings();p.validate();assertEquals(100f,p.attenuationDb,0f);assertFalse(p.postFilter);assertEquals(.02f,p.beta,0f);assertEquals(listOf(-10f,30f,20f),listOf(p.minimumSnr,p.maximumErbSnr,p.maximumDfSnr))}
 @Test fun invalidAndNonfiniteSettingsAreRejected(){
  val p=DeepFilterSettings()
  for(bad in listOf(p.copy(attenuationDb=-1f),p.copy(beta=Float.NaN),p.copy(beta=1.01f),p.copy(minimumSnr=40f),p.copy(maximumDfSnr=31f),p.copy(maximumErbSnr=Float.POSITIVE_INFINITY))){try{bad.validate();fail()}catch(_:IllegalArgumentException){}}
 }
 @Test fun legacyV2UsesDefaultsAndV3PreservesSettings(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEEPFILTER));val bytes=OrderedEffectsFile.encode(c)
  val legacy=bytes.copyOf(bytes.size-44-245-13-4-9-16-9-21-48-205);legacy[7]=2
  assertEquals(c,OrderedEffectsFile.decode(legacy))
  val next=c.replace(c.items.single().copy(deepFilter=DeepFilterSettings(32f,true,.3f,-20f,40f,25f)))
  assertEquals(next,OrderedEffectsFile.decode(OrderedEffectsFile.encode(next)))
 }
}
