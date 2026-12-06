package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class OrderedEffectsFileTest {
 @Test fun everyKindAndParameterRoundTripsInOrder(){
  val original=OrderedAudioEffects().add(OrderedAudioEffects.Kind.values().toList())
  val enriched=original.copy(items=original.items.map{it.copy(bypass=true,
   click=ClickRepair.Parameters(-30.0,8.0,7,63),hum=HumRepair.Parameters(60.0,8,45.0,82),
   interval=IntervalRepair.Parameters(31,421,IntervalRepair.Mode.PLOSIVE,-18,240,23,74),
   silero=SileroAudio.Parameters(.7f,.4f,100,240,80,-35.0,73,14,83),
   gaps=GapShortening.Parameters(-39.0,500,170,63,18),gainDb=-6.5,deepFilter=DeepFilterSettings(35f,true,.23f,-18f,34f,26f),
   normalization=Normalization.Request(Normalization.Mode.LUFS_LIMITER,-16.0,-1.5),startMs=100,endMs=300)})
  assertEquals(enriched,OrderedEffectsFile.decode(OrderedEffectsFile.encode(enriched)))
 }
 @Test fun dynamicsSettingsAndEqAreNotDropped(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEESSER));val i=c.items.single()
  val p=c.replace(i.copy(dynamics=i.dynamics.copy(thresholdDb=-31.0,frequencyHz=7500.0,ratio=8.0,deessMode=DynamicsAudio.DeessMode.WIDEBAND,detector=DynamicsAudio.Detector.RMS,mix=.7),eq=EqSnapshot.capture(EqEngine().apply{outputGainDb=-7f;bands.first().q=2f})))
  assertEquals(p,OrderedEffectsFile.decode(OrderedEffectsFile.encode(p)))
 }
 @Test fun truncatedTrailingCorruptAndOversizedPayloadsFailClosed(){
  val bytes=OrderedEffectsFile.encode(OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN)))
  for(bad in listOf(bytes.copyOf(5),bytes+byteArrayOf(1),bytes.copyOf().also{it[0]=0},ByteArray(8*1024*1024+1))){
   try{OrderedEffectsFile.decode(bad);fail("Accepted invalid payload")}catch(_:Exception){}
  }
 }
 @Test fun hugeCountDoesNotAllocateAnUnboundedList(){
  val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{it.writeInt(0x56465831);it.writeInt(1);it.writeInt(Int.MAX_VALUE)}
  try{OrderedEffectsFile.decode(bytes.toByteArray());fail()}catch(_:IllegalArgumentException){}
 }
}
