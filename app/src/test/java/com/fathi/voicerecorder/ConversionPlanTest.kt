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
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("48 kilohertz"))
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("44100 hertz"))
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("not changed"))
  assertTrue(plan.shortExplanation(), plan.shortExplanation().contains("48 kilohertz"))
 }
 @Test fun twoFiltersAreCountedAsTwo(){
  val plan = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.GTCRN, OrderedAudioEffects.Kind.FULLSUBNET), 44100, 2)
  assertEquals(2, plan.converted.size)
  assertTrue(plan.fullExplanation(), plan.fullExplanation().contains("2 filters"))
  assertTrue(plan.afterExplanation(), plan.afterExplanation().contains("44100 hertz"))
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
 @Test fun twoFiltersAtOneRateShareASingleConversion(){
  val stages=ConversionPlan.stages(chain(OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.FULLSUBNET),44100,2)
  assertEquals(4,stages.size)
  assertEquals(ConversionPlan.Stage.Convert(16000),stages[0])
  assertTrue(stages[1] is ConversionPlan.Stage.Filter)
  assertTrue(stages[2] is ConversionPlan.Stage.Filter)
  assertEquals(ConversionPlan.Stage.Convert(44100),stages[3])
 }
 @Test fun aFilterAtTheFileRateIsTheWholeChain(){
  val stages=ConversionPlan.stages(chain(OrderedAudioEffects.Kind.EQ),44100,2)
  assertEquals(1,stages.size)
  assertTrue(stages.single() is ConversionPlan.Stage.Filter)
 }
 @Test fun theAudioComesBackBeforeTheNextFilterThatRunsAtTheFileRate(){
  val stages=ConversionPlan.stages(chain(OrderedAudioEffects.Kind.DEEPFILTER,OrderedAudioEffects.Kind.EQ),44100,2)
  assertEquals(listOf("Convert48000","Filter","Convert44100","Filter"),stages.map{
   when(it){is ConversionPlan.Stage.Convert->"Convert"+it.toRate;is ConversionPlan.Stage.Filter->"Filter"}
  })
 }
 @Test fun aLowRateFileGivesSileroEightThousandWhichCanBePrepared(){
  val plan=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.SILERO),11025,2)
  assertTrue(plan.skipped.isEmpty())
  assertEquals(8000,plan.converted.single().runRate)
  assertEquals(3,ConversionPlan.stages(chain(OrderedAudioEffects.Kind.SILERO),11025,2).size)
 }
 @Test fun aFilterThatCannotRunAddsNoStages(){
  val started=chain(OrderedAudioEffects.Kind.BALANCE)
  val mono=started.copy(items=listOf(started.items.single().copy(balancePercent=30)))
  assertTrue(ConversionPlan.stages(mono,44100,1).isEmpty())
 }
 @Test fun aFailureSaysNothingWasWritten(){
  val text = ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER), 44100, 2).failureExplanation("the device ran out of space")
  assertTrue(text, text.contains("nothing was written"))
  assertTrue(text, text.contains("the device ran out of space"))
 }

 @Test fun theFullExplanationIsSpokenOnceAndTheShortLineAfterThat(){
  ConversionPlan.forgetSpokenSession()
  val plan=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER),44100,2)
  assertEquals(plan.fullExplanation(),ConversionPlan.spokenBefore(plan))
  assertEquals(plan.shortExplanation(),ConversionPlan.spokenBefore(plan))
  assertEquals(plan.fullExplanation(),ConversionPlan.spokenAgain(plan))
  assertTrue(ConversionPlan.spokenAfter(plan).contains("Conversion finished"))
  ConversionPlan.forgetSpokenSession()
 }
 @Test fun aListWithNothingToConvertSpeaksOnlyWhatWasLeftOut(){
  ConversionPlan.forgetSpokenSession()
  val eq=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.EQ),44100,2)
  assertEquals("",ConversionPlan.spokenBefore(eq))
  assertEquals("",ConversionPlan.spokenAfter(eq))
  val started=chain(OrderedAudioEffects.Kind.BALANCE)
  val mono=started.copy(items=listOf(started.items.single().copy(balancePercent=30)))
  val skipped=ConversionPlan.plan(mono,44100,1)
  assertEquals(skipped.skippedSentence(),ConversionPlan.spokenBefore(skipped))
  // Hearing only a skip is not the same as hearing the conversion explanation: the next real conversion is full.
  val plan=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER),44100,2)
  assertEquals(plan.fullExplanation(),ConversionPlan.spokenBefore(plan))
  ConversionPlan.forgetSpokenSession()
 }

 @Test fun aProjectSaysWhatItConvertsOnceAndThenShort(){
  ConversionPlan.forgetSpokenSession()
  val clip=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER),44100,2)
  val track=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.GTCRN),44100,2)
  val full=ConversionPlan.projectSpokenBefore(listOf(clip,track),44100)
  assertTrue(full,full.contains("2 filters"))
  assertTrue(full,full.contains("48 kilohertz"))
  assertTrue(full,full.contains("16 kilohertz"))
  assertTrue(full,full.contains("project is not changed"))
  val short=ConversionPlan.projectSpokenBefore(listOf(clip,track),44100)
  assertTrue(short,short.contains("I will convert to"))
  assertEquals("",ConversionPlan.projectSpokenBefore(listOf(ConversionPlan.plan(chain(OrderedAudioEffects.Kind.EQ),44100,2)),44100))
  ConversionPlan.forgetSpokenSession()
 }
 @Test fun oneFilterIsSaidInTheSingular(){
  val plan=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER),44100,2)
  assertTrue(plan.fullExplanation(),plan.fullExplanation().contains("1 filter runs at"))
 }

 @Test fun twoDifferentRatesAreNotSaidAsOneConversion(){
  val text=ConversionPlan.plan(chain(OrderedAudioEffects.Kind.DEEPFILTER,OrderedAudioEffects.Kind.GTCRN),44100,2).fullExplanation()
  assertTrue(text,text.contains("the rate each one needs"))
  assertFalse(text,text.contains("to 16 kilohertz and 48 kilohertz"))
 }
}
