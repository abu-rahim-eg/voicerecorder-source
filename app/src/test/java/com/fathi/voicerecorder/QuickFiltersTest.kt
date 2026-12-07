package com.fathi.voicerecorder
import com.fathi.voicerecorder.OrderedAudioEffects.Kind as K
import org.junit.Assert.*
import org.junit.Test
class QuickFiltersTest {
 @Test fun defaultRowIsTheEightThatAlwaysRunInFixedOrder(){assertEquals(listOf(K.MULTIBAND,K.NOISE_GATE,K.NORMALIZE,K.GAPS,K.ROOM,K.EQ,K.SATURATION,K.LIMITER),QuickFilters.DEFAULT);assertEquals(8,QuickFilters.DEFAULT.size)}
 @Test fun addRemoveMove(){var l=QuickFilters.DEFAULT;l=QuickFilters.add(l,K.BALANCE);assertEquals(K.BALANCE,l.last());l=QuickFilters.remove(l,K.GAPS);assertFalse(K.GAPS in l)
  val i=l.indexOf(K.EQ);l=QuickFilters.move(l,K.EQ,-1);assertEquals(i-1,l.indexOf(K.EQ));l=QuickFilters.move(l,K.EQ,1);assertEquals(i,l.indexOf(K.EQ))}
 @Test fun refusals(){try{QuickFilters.add(QuickFilters.DEFAULT,K.EQ);fail()}catch(_:IllegalArgumentException){}
  try{QuickFilters.move(QuickFilters.DEFAULT,K.MULTIBAND,-1);fail()}catch(_:IllegalArgumentException){}
  try{QuickFilters.move(QuickFilters.DEFAULT,K.LIMITER,1);fail()}catch(_:IllegalArgumentException){}
  try{QuickFilters.validate(K.values().take(13));fail()}catch(_:IllegalArgumentException){}
  try{QuickFilters.validate(listOf(K.EQ,K.EQ));fail()}catch(_:IllegalArgumentException){}}
 @Test fun roundTripAndDamagedValues(){val l=listOf(K.BALANCE,K.EQ,K.TRIM);assertEquals(l,QuickFilters.decode(QuickFilters.encode(l)))
  assertEquals(QuickFilters.DEFAULT,QuickFilters.decode(null));assertEquals(listOf(K.EQ),QuickFilters.decode("NOPE,EQ,EQ, "));assertEquals(emptyList<OrderedAudioEffects.Kind>(),QuickFilters.decode(""))
  assertEquals(12,QuickFilters.decode(K.values().joinToString(","){it.name}).size)}
 @Test fun searchMatchesNameAndGroup(){assertTrue(QuickFilters.matches(K.BALANCE,"balance"));assertTrue(QuickFilters.matches(K.BALANCE,"LEVEL bal"));assertFalse(QuickFilters.matches(K.EQ,"balance"));assertTrue(QuickFilters.matches(K.EQ,""))
  assertTrue(K.values().all{QuickFilters.matches(it,it.label)})}
 @Test fun everyFilterIsReachableByNameInTheAddWindow(){OrderedAudioEffects.Category.values().forEach{c->assertTrue(K.values().any{it.category==c})}
  assertEquals(K.values().size,K.values().filter{QuickFilters.matches(it,"")}.size);assertEquals(K.values().map{it.label}.distinct().size,K.values().size)}
 @Test fun lengthChangingKindsAreFlagged(){assertTrue(QuickFilters.changesLength(K.TRIM));assertTrue(QuickFilters.changesLength(K.TEMPO_PITCH));assertFalse(QuickFilters.changesLength(K.EQ))
  K.values().forEach{k->val i=OrderedAudioEffects().add(listOf(k)).items.single();assertEquals(k.name,!QuickFilters.changesLength(k),OrderedEffectsCompatibility.preservesTimeline(i))}}
}
