package com.fathi.voicerecorder
import com.fathi.voicerecorder.OrderedAudioEffects.Kind as K
import org.junit.Assert.*
import org.junit.Test

/** The order rule: an added filter lands in its logical place, a wrong place is reported in words, and a move is never blocked. */
class OrderRuleTest {
 @Test fun ranksFollowTheOrderTheEnhancementWindowAlreadyUses(){
  val order=listOf(K.DEEPFILTER,K.ROOM,K.GAPS,K.CLICK,K.HUM,K.SILERO,K.EQ,K.COMPRESSOR,K.SATURATION,K.DEESSER,K.GAIN,K.PEAK_MATCH,K.LIMITER)
  order.zipWithNext().forEach{(a,b)->assertTrue(a.name+" should rank before "+b.name,OrderedAudioEffects.rank(a)<OrderedAudioEffects.rank(b))}
 }
 @Test fun everyKindHasARankAndNormalizeSitsBetweenPeakMatchAndTheLimiter(){
  K.values().forEach{k->assertTrue(k.name,OrderedAudioEffects.rank(k)>0)}
  assertTrue(OrderedAudioEffects.rank(K.PEAK_MATCH)<OrderedAudioEffects.rank(K.NORMALIZE))
  assertTrue(OrderedAudioEffects.rank(K.NORMALIZE)<OrderedAudioEffects.rank(K.LIMITER))
 }
 @Test fun anAddedFilterLandsInItsPlace(){
  val chain=OrderedAudioEffects().addInPlace(listOf(K.LIMITER)).addInPlace(listOf(K.EQ))
  assertEquals(listOf(K.EQ,K.LIMITER),chain.items.map{it.kind})
 }
 @Test fun addingNeverReordersWhatIsAlreadyThere(){
  val start=OrderedAudioEffects().add(listOf(K.LIMITER,K.EQ))
  val next=start.addInPlace(listOf(K.NORMALIZE))
  // The two that were already there keep their order; the new one lands at its own rank, before the limiter.
  assertEquals(listOf(K.NORMALIZE,K.LIMITER,K.EQ),next.items.map{it.kind})
  assertEquals(listOf(K.LIMITER,K.EQ),next.items.filter{it.kind!=K.NORMALIZE}.map{it.kind})
 }
 @Test fun duplicatesLandBesideTheirTwinAndKeepTheirOwnIdentity(){
  val chain=OrderedAudioEffects().addInPlace(listOf(K.EQ)).addInPlace(listOf(K.EQ))
  assertEquals(2,chain.items.count{it.kind==K.EQ})
  assertEquals(2,chain.items.map{it.id}.distinct().size)
  val removed=chain.remove(chain.items.first().id)
  assertEquals(1,removed.items.count{it.kind==K.EQ})
  assertEquals(chain.items.last().id,removed.items.single().id)
 }
 @Test fun aWrongPlaceIsReportedInWordsAndMovingBackClearsIt(){
  val chain=OrderedAudioEffects().add(listOf(K.EQ,K.CLICK))
  assertEquals(1,chain.misplaced().size)
  assertTrue(chain.misplaced().single(),chain.misplaced().single().contains(K.CLICK.label))
  assertTrue(chain.misplaced().single(),chain.misplaced().single().contains(K.EQ.label))
  assertTrue(chain.move(chain.items.last().id,-1).misplaced().isEmpty())
 }
 @Test fun aChainBuiltByTheRuleReportsNothing(){
  assertTrue(OrderedAudioEffects().addInPlace(listOf(K.DEEPFILTER,K.EQ,K.COMPRESSOR,K.LIMITER)).misplaced().isEmpty())
 }
 @Test fun aMoveOutOfOrderIsAllowedAndOnlyReported(){
  val chain=OrderedAudioEffects().addInPlace(listOf(K.EQ,K.LIMITER))
  val moved=chain.move(chain.items.first().id,1)
  assertEquals(listOf(K.LIMITER,K.EQ),moved.items.map{it.kind})
  assertEquals(1,moved.misplaced().size)
 }
}
