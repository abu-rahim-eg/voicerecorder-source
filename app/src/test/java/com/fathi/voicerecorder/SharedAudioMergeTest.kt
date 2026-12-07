package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** A share that arrives while files are still waiting must be added, not swapped in. */
class SharedAudioMergeTest {
 private val first = "content://provider/first.mp3"
 private val second = "content://provider/second.wav"
 private val third = "content://provider/third.m4a"

 @Test fun aSecondShareAddsToTheFirstInsteadOfReplacingIt() {
  assertEquals(listOf(first, second), SharedAudio.merge(listOf(first), listOf(second)))
 }

 @Test fun theSameFileTwiceIsListedOnce() {
  assertEquals(listOf(first, second), SharedAudio.merge(listOf(first, second), listOf(first)))
 }

 @Test fun orderIsKeptAndAddressesThatCannotBeOpenedAreDropped() {
  assertEquals(listOf(first, second, third),
   SharedAudio.merge(listOf(first), listOf("https://example.com/x.mp3", second, third)))
 }

 @Test fun theListIsCappedAtTheShareLimit() {
  val many = (1..SharedAudio.MAX_FILES + 10).map { "content://provider/$it.mp3" }
  assertEquals(SharedAudio.MAX_FILES, SharedAudio.merge(many, emptyList()).size)
  assertEquals(SharedAudio.MAX_FILES, SharedAudio.merge(emptyList(), many).size)
 }
}
