package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

/** The ceiling and its headroom can stop a loudness target being reached. The plan must mark that,
 * because the ordered filter list speaks a sentence only when it is marked. Measuring loudness itself
 * needs the native meter, so these checks build the measurement instead of rendering audio. */
class NormalizeNoticeTest {
 private val quiet = LoudnessWavAnalysis.Result(-20.0, 0.25) // -20 LUFS, true peak 0.25

 @Test fun aTargetTheCeilingBlocksIsMarkedCapped() {
  val plan = Normalization.plan(Normalization.Request(Normalization.Mode.LUFS, 3.0, -1.0), 0.25, quiet)
  assertTrue("the plan has to mark the gain as capped", plan.capped)
  assertEquals(-1.0 - Normalization.HEADROOM_DB - quiet.truePeakDb, plan.appliedGainDb, 1e-9)
  assertTrue("the applied gain has to be below what the target asked for", plan.appliedGainDb < plan.requestedGainDb)
 }

 @Test fun aTargetThatIsReachableIsNotMarkedCapped() {
  val plan = Normalization.plan(Normalization.Request(Normalization.Mode.LUFS, -24.0, -1.0), 0.25, quiet)
  assertFalse(plan.capped)
  assertEquals(-24.0 - quiet.lufs, plan.appliedGainDb, 1e-9)
 }

 @Test fun aPeakTargetIsNeverCapped() {
  assertFalse(Normalization.plan(Normalization.Request(Normalization.Mode.PEAK, -12.0), 0.25).capped)
 }
}
