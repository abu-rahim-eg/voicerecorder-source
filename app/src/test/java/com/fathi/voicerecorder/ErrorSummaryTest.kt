package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ErrorSummaryTest {
 @Test fun genericFailureGetsLocationAndCause() {
  val inner=IllegalArgumentException("Failed requirement.")
  inner.stackTrace=arrayOf(StackTraceElement("com.fathi.voicerecorder.FlacWavExport","verify","FlacWavExport.kt",78))
  val text=ErrorSummary.describe(IllegalStateException("verification stage",inner))
  assertTrue(text.contains("FlacWavExport.kt:78"));assertTrue(text.contains("IllegalArgumentException"))
 }
 @Test fun hugeMessageIsBounded() { assertEquals(2000,ErrorSummary.describe(Exception("x".repeat(10000))).length);assertEquals("",ErrorSummary.describe(null)) }
 @Test fun cleanupFailuresRemainVisibleBesidePrimaryCause(){
  val cause=IllegalArgumentException("bad output");val primary=IllegalStateException("inference failed",cause)
  primary.addSuppressed(java.io.IOException("tensor close failed"))
  val text=ErrorSummary.describe(primary)
  assertTrue(text.contains("inference failed"));assertTrue(text.contains("caused by IllegalArgumentException: bad output"));assertTrue(text.contains("suppressed cleanup: IOException: tensor close failed"))
 }
 @Test fun causeAndSuppressedCyclesAreBounded(){
  val first=Exception("first");val second=Exception("second");first.addSuppressed(second);second.addSuppressed(first)
  val text=ErrorSummary.describe(first);assertEquals(1,Regex("first").findAll(text).count());assertEquals(1,Regex("second").findAll(text).count())
 }
 @Test fun diagnosticTreeVisitsAtMostEightUniqueFailures(){
  val root=Exception("root");var current=root
  repeat(20){val next=Exception("child$it");current.initCause(next);current=next}
  assertEquals(7,Regex("caused by").findAll(ErrorSummary.describe(root)).count())
 }

}
