package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class OrderedAudioEffectsTest {
 private fun rejected(action:()->Any){try{action();fail("Expected invalid chain")}catch(_:IllegalArgumentException){}}
 @Test fun additionsKeepRequestedOrderAndDistinctIds(){
  val kinds=listOf(OrderedAudioEffects.Kind.NORMALIZE,OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.NORMALIZE)
  val c=OrderedAudioEffects().add(kinds);assertEquals(kinds,c.items.map{it.kind});assertEquals(3,c.items.map{it.id}.distinct().size)
 }
 @Test fun movingAndRemovingPreserveOtherSettings(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.NORMALIZE));val item=c.items.first().copy(gainDb=12.0,bypass=true)
  val d=c.replace(item).move(item.id,1);assertEquals(item,d.items.last());assertEquals(OrderedAudioEffects.Kind.GAIN,c.items.first().kind)
  assertEquals(listOf(d.items.first()),d.remove(item.id).items)
  rejected{c.move(item.id,-1)};rejected{c.remove("missing")}
 }
 @Test fun dynamicsCannotDisagreeWithSelectedTool(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.LIMITER,OrderedAudioEffects.Kind.DEESSER,OrderedAudioEffects.Kind.SATURATION))
  assertEquals(listOf(DynamicsAudio.Kind.LIMITER,DynamicsAudio.Kind.DEESSER,DynamicsAudio.Kind.SATURATION),c.items.map{it.dynamics.kind})
  rejected{c.replace(c.items.first().copy(dynamics=DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR)))}
 }
 @Test fun unsupportedGenericMixIsRejectedRatherThanIgnored(){
  for(k in OrderedAudioEffects.Kind.values()) {
   val c=OrderedAudioEffects().add(listOf(k));val i=c.items.single()
   if(i.hasWetMix)assertEquals(50,c.replace(i.copy(mix=50)).items.single().mix)else rejected{c.replace(i.copy(mix=50))}
  }
 }
 @Test fun countsIdsAndFiniteValuesAreBounded(){
  val i=OrderedAudioEffects.Item("a",OrderedAudioEffects.Kind.GAIN)
  rejected{OrderedAudioEffects(listOf(i,i))};rejected{OrderedAudioEffects().add(List(65){OrderedAudioEffects.Kind.GAIN})}
  rejected{i.copy(id="../bad").validate()};rejected{i.copy(gainDb=Double.NaN).validate()}
  rejected{i.copy(interval=IntervalRepair.Parameters(startMs=100,endMs=50)).validate()}
  rejected{i.copy(eq=i.eq.copy(outputGainDb=Float.NaN)).validate()}
 }
 @Test fun actualSourceRateRemainsARenderValidation(){
  val i=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEESSER)).items.single()
  i.copy(dynamics=i.dynamics.copy(frequencyHz=16000.0)).validate()
  rejected{i.dynamics.copy(frequencyHz=16000.0).validate(16000)}
 }
}
