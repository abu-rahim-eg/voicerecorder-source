package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** The number he hears counts from the start box, and the same sentence says where that is in the file. */
class ClockPositionTest {
 @Test fun theNumberCountsFromTheStartBox() {
  val r = ClockPosition.of(2000, 1000, 3000, 10000)
  assertEquals(1000L, r.relativeMs)
  assertEquals(2000L, r.spanMs)
  assertEquals(2000L, r.absoluteMs)
  assertEquals(50, ClockPosition.percent(r))
 }

 @Test fun beforeTheStartBoxIsZeroAndTheFileStartIsTheStartBox() {
  val r = ClockPosition.of(500, 1000, 3000, 10000)
  assertEquals(0L, r.relativeMs); assertEquals(1000L, r.absoluteMs); assertEquals(0, ClockPosition.percent(r))
 }

 @Test fun pastTheEndBoxIsTheWholeSpan() {
  val r = ClockPosition.of(9000, 1000, 3000, 10000)
  assertEquals(2000L, r.relativeMs); assertEquals(3000L, r.absoluteMs); assertEquals(100, ClockPosition.percent(r))
 }

 @Test fun withNoEndBoxTheSpanIsTheWholeFile() {
  val r = ClockPosition.of(2500, 0, 0, 10000)
  assertEquals(2500L, r.relativeMs); assertEquals(10000L, r.spanMs); assertEquals(25, ClockPosition.percent(r))
  val started = ClockPosition.of(2500, 500, 0, 10000)
  assertEquals(2000L, started.relativeMs); assertEquals(9500L, started.spanMs); assertEquals(2500L, started.absoluteMs)
 }

 @Test fun theSpokenLineCarriesBothNumbers() {
  val r = ClockPosition.of(2000, 1000, 3000, 10000)
  assertEquals(ClockFields.speak(1000L) + " from the start box, that is " + ClockFields.speak(2000L) + " from the start of the file",
   ClockPosition.spoken(r))
  assertEquals(ClockFields.speak(500L) + " from the start box, that is " + ClockFields.speak(1500L) + " from the start of the file",
   ClockPosition.spokenAt(r, 500))
 }

 @Test fun aRelativeNumberPointsAtTheSamePlaceInTheFile() {
  assertEquals(1500L, ClockPosition.fileMs(1000, 500))
  assertEquals(1000L, ClockPosition.fileMs(1000, 0))
 }

 @Test fun anEmptyOrShortFileNeverDividesByZero() {
  val empty = ClockPosition.of(0, 0, 0, 0)
  assertEquals(0L, empty.relativeMs); assertEquals(1L, empty.spanMs); assertEquals(0, ClockPosition.percent(empty))
  val tiny = ClockPosition.of(0, 100, 100, 100)
  assertEquals(0L, tiny.relativeMs); assertEquals(0, ClockPosition.percent(tiny))
 }
}
