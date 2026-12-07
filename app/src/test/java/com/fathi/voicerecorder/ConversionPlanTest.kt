package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** The conversion pass says what it will do, counts what it will convert, and names what it cannot run. */
class ConversionPlanTest {
 private fun chain(vararg kinds: OrderedAudioEffects.Kind) = OrderedAudioEffects().add(kinds.toList())
 @Test fun aFilterWithAFixedRateIsConvertedThereAndBack(){
  val plan = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER), 44100, 2)
  assertTrue(plan.needsConversion)
  assertEquals(48000, plan.converted.single().runRate)
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("48 kHz"))
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("44.1 kHz"))
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("not changed"))
  assertTrue(plan.shortExplanation(), plan.shortExplanation().contains("48000"))
 }
 @Test fun twoFiltersAreCountedAsTwo(){
  val plan = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.GTCRN, OrderedAudioEffects.Kind.FULLSUBNET), 44100, 2)
  assertEquals(2, plan.converted.size)
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("2 filters"))
  assertTrue(plan.afterExplanation(), plan.afterExplanation().contains("44.1 kHz"))
 }
 @Test fun aFilterThatAdaptsNeedsNoConversion(){
  val plan = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.EQ), 44100, 2)
  assertFalse(plan.needsConversion)
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("no conversion is needed"))
  assertEquals("", plan.shortExplanation())
 }
 @Test fun aFilterThatCannotRunIsNamedWithItsReason(){
  val started = chain(OrderedAudioEffects.Kind.BALANCE)
  val mono = started.copy(items = listOf(started.items.single().copy(balancePercent = 30)))
  val plan = ConversionPlan.plan(mono, 44100, 1)
  assertEquals(1, plan.skipped.size)
  val sentence = plan.skippedSentence()
  assertTrue(sentence, sentence.contains("1 filter"))
  assertTrue(sentence, sentence.contains("Balance left and right"))
 }
 @Test fun aBypassedFilterIsNotReportedAsSkipped(){
  val started = chain(OrderedAudioEffects.Kind.DEEPFILTER)
  val bypassed = started.copy(items = started.items.map { it.copy(bypass = true) })
  val plan = ConversionPlan.plan(bypassed, 44100, 2)
  assertFalse(plan.needsConversion)
  assertTrue(plan.skipped.isEmpty())
  assertEquals("", plan.skippedSentence())
 }
 @Test fun aFailureSaysNothingWasWritten(){
  val text = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER), 44100, 2).failureExplanation("the device ran out of space")
  assertTrue(text, text.contains("nothing was written"))
  assertTrue(text, text.contains("the device ran out of space"))
 }
}
