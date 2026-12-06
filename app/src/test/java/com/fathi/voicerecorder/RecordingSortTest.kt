package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RecordingSortTest {
 private fun r(name: String, modified: Long, dur: Long) = Recording(File("/x/$name"), name, 1L, modified, "wav", dur)
 private val list = listOf(r("b.wav", 20, 5000), r("A.wav", 10, 9000), r("c.wav", 30, 1000))
 @Test fun newestIsOriginalOrder() { assertEquals(listOf("c.wav","b.wav","A.wav"), RecordingSort.NEWEST.sort(list).map { it.name }) }
 @Test fun oldest() { assertEquals(listOf("A.wav","b.wav","c.wav"), RecordingSort.OLDEST.sort(list).map { it.name }) }
 @Test fun nameIgnoresCase() { assertEquals(listOf("A.wav","b.wav","c.wav"), RecordingSort.NAME_AZ.sort(list).map { it.name }); assertEquals(listOf("c.wav","b.wav","A.wav"), RecordingSort.NAME_ZA.sort(list).map { it.name }) }
 @Test fun length() { assertEquals(listOf("A.wav","b.wav","c.wav"), RecordingSort.LONGEST.sort(list).map { it.name }); assertEquals(listOf("c.wav","b.wav","A.wav"), RecordingSort.SHORTEST.sort(list).map { it.name }) }
 @Test fun unknownNameFallsBackToNewest() { assertEquals(RecordingSort.NEWEST, RecordingSort.fromName(null)); assertEquals(RecordingSort.NEWEST, RecordingSort.fromName("junk")); assertEquals(RecordingSort.LONGEST, RecordingSort.fromName("LONGEST")) }
 @Test fun nextCycles() { assertEquals(RecordingSort.OLDEST, RecordingSort.NEWEST.next()); assertEquals(RecordingSort.NEWEST, RecordingSort.SHORTEST.next()) }
 @Test fun saveLine() {
  assertEquals("Saved a.wav, 1 minute 5 seconds, in folder Rec.", SpokenProgress.saveLine("a.wav", 65_000, "Rec"))
  assertEquals("Saved a.wav, 1 hour 0 minutes 1 second, in folder Rec.", SpokenProgress.saveLine("a.wav", 3_601_000, "Rec"))
  assertEquals("Saved a.wav, 12 seconds, in folder Rec.", SpokenProgress.saveLine("a.wav", 12_000, "Rec"))
  assertEquals("Saved a.wav, length unknown, in folder Rec.", SpokenProgress.saveLine("a.wav", 0, "Rec"))
 }
}
