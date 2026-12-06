package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ResourceCleanupTest {
 @Test fun allReleasesRunAndFailuresKeepTheirOrder() {
  val seen=mutableListOf<Int>();val a=IllegalStateException("first");val b=java.io.IOException("second")
  try {ResourceCleanup.all({seen.add(1);throw a},{seen.add(2);throw b},{seen.add(3)});fail()} catch(t:Throwable) {assertSame(a,t);assertArrayEquals(arrayOf(b),t.suppressed)}
  assertEquals(listOf(1,2,3),seen)
 }
 @Test fun nestedPendingCleanupCannotPreventTrackCleanup() {
  val seen=mutableListOf<String>();val failure=IllegalStateException("retired callback")
  try {ResourceCleanup.all({ResourceCleanup.all({seen.add("retire");throw failure},{seen.add("lease")})},{seen.add("track")});fail()} catch(t:Throwable){assertSame(failure,t)}
  assertEquals(listOf("retire","lease","track"),seen)
 }
 @Test fun repeatedFailureInstanceDoesNotCauseSelfSuppressionOrSkipRelease() {
  val failure=IllegalStateException("shared");var done=false
  try {ResourceCleanup.all({throw failure},{throw failure},{done=true});fail()} catch(t:Throwable){assertSame(failure,t);assertTrue(t.suppressed.isEmpty())}
  assertTrue(done)
 }
 @Test fun failedReplacementKeepsOpenErrorAndReleasesEveryResource() {
  val primary=java.io.IOException("Pair open failed");val retire=IllegalStateException("Retire failed");val lease=IllegalStateException("Lease failed");var released=false
  ResourceCleanup.afterFailure(primary,{throw retire},{released=true;throw lease})
  assertTrue(released);assertSame(retire,primary.suppressed.single());assertSame(lease,retire.suppressed.single())
 }
 @Test fun cleanupRepeatingPrimaryStillAttemptsRemainingRelease() {
  val primary=IllegalStateException("shared");var released=false
  ResourceCleanup.afterFailure(primary,{throw primary},{released=true})
  assertTrue(released);assertTrue(primary.suppressed.isEmpty())
 }
}
