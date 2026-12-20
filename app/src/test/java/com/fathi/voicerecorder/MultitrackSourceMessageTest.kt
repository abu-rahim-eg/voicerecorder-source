package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** A missing or wrong source must be named by its file, counted once, and refused with the real reason. */
class MultitrackSourceMessageTest {
 private val observed=MultitrackSources.Observed(MultitrackProject.ContentIdentity(100,"a".repeat(64)),100,48000,1)
 @Test fun theMessageNamesTheFileNeverTheInternalId(){
  assertEquals("take 3.wav",MultitrackSources.nameOf("/storage/emulated/0/Studio Pro/Recordings/take 3.wav"))
  assertFalse(MultitrackSources.nameOf("/x/y/z.wav").contains("/"))
 }
 @Test fun aRefusedFileSaysExactlyWhatDiffers(){
  val rateSaid=MultitrackSources.mismatch(100,48000,1,observed.copy(rate=16000))!!
  assertTrue(rateSaid,rateSaid.contains("16 kilohertz")&&rateSaid.contains("48 kilohertz"))
  assertTrue(MultitrackSources.mismatch(100,48000,1,observed.copy(channels=2))!!.contains("channel"))
  assertTrue(MultitrackSources.mismatch(100,48000,1,observed.copy(frames=101))!!.contains("length"))
  assertNull(MultitrackSources.mismatch(100,48000,1,observed))
 }
 @Test fun everyNotReadySourceIsNamedOnceWithTheCount(){
  val p=MultitrackProject(name="S",rate=48000,tracks=emptyList(),sources=listOf(
   MultitrackProject.Source("s1","/a/one.wav",100,48000,1,observed.identity),
   MultitrackProject.Source("s2","/a/two.wav",100,48000,1,observed.identity),
   MultitrackProject.Source("s3","/a/three.wav",100,48000,1,observed.identity)))
  val text=MultitrackSources.summary(p,listOf(
   MultitrackSources.Inspection("s1",MultitrackSources.Status.MISSING),
   MultitrackSources.Inspection("s2",MultitrackSources.Status.MISSING),
   MultitrackSources.Inspection("s3",MultitrackSources.Status.READY)))!!
  assertTrue(text,text.contains("2 sources are not ready"))
  assertTrue(text,text.contains("one.wav")&&text.contains("two.wav")&&!text.contains("three.wav"))
  assertTrue(text,text.contains("Nothing was deleted"))
  assertNull(MultitrackSources.summary(p,listOf(MultitrackSources.Inspection("s1",MultitrackSources.Status.READY))))
 }
}
