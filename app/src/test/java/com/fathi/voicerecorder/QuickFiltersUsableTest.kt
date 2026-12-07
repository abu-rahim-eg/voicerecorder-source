package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** The quick row must never offer a filter that refuses to run on the file in front of it. */
class QuickFiltersUsableTest {
 @Test fun defaultRowHasNoRateLockedNeuralFilter(){
  assertFalse(QuickFilters.DEFAULT.contains(OrderedAudioEffects.Kind.SILERO))
  assertEquals(8,QuickFilters.DEFAULT.size)
  QuickFilters.validate(QuickFilters.DEFAULT)
 }
 @Test fun defaultRowRunsOnTheAppOwnRecordingRate(){
  assertEquals(QuickFilters.DEFAULT,QuickFilters.usable(QuickFilters.DEFAULT,44100,1))
  assertEquals(QuickFilters.DEFAULT,QuickFilters.usable(QuickFilters.DEFAULT,44100,2))
 }
 @Test fun rowDropsWhatTheGateWouldRefuse(){
  assertFalse(QuickFilters.usable(QuickFilters.DEFAULT,48000,2).contains(OrderedAudioEffects.Kind.ROOM))
  val at8=QuickFilters.usable(QuickFilters.DEFAULT,8000,1)
  assertFalse(at8.contains(OrderedAudioEffects.Kind.ROOM))
  assertFalse(at8.contains(OrderedAudioEffects.Kind.MULTIBAND))
 }
 @Test fun everyShownKindPassesTheGateAtThatRateAndChannelCount(){
  for(rate in listOf(8000,16000,22050,44100,48000,96000))for(ch in 1..2){
   val shown=QuickFilters.usable(QuickFilters.DEFAULT,rate,ch)
   for(kind in shown){
    val issues=OrderedEffectsCompatibility.issues(OrderedAudioEffects(listOf(OrderedAudioEffects.Item("quick_test",kind))),rate,ch)
    assertTrue(kind.name+" at "+rate+" Hz, "+ch+" channels: "+issues,issues.isEmpty())
   }
  }
 }
 @Test fun unknownSizeLeavesTheRowUnchanged(){
  assertEquals(QuickFilters.DEFAULT,QuickFilters.usable(QuickFilters.DEFAULT,null,1))
  assertEquals(QuickFilters.DEFAULT,QuickFilters.usable(QuickFilters.DEFAULT,44100,null))
  assertEquals(QuickFilters.DEFAULT,QuickFilters.usable(QuickFilters.DEFAULT,0,1))
 }
}
