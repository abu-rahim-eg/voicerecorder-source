package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class NormalizationTest {
 @Test fun samplePeakTargetUsesOneGain() {val p=Normalization.plan(Normalization.Request(Normalization.Mode.PEAK,-6.0),.1);assertEquals(5.011872336,p.factor,1e-8);assertFalse(p.capped)}
 @Test fun lufsCeilingCapsWithExplicitHeadroom() {val p=Normalization.plan(Normalization.Request(Normalization.Mode.LUFS,-14.0,-1.0),.5,LoudnessWavAnalysis.Result(-24.0,.5));assertTrue(p.capped);assertEquals(4.520599913,p.appliedGainDb,1e-8)}
 @Test fun reachableLufsRetainsDesiredGain() {val p=Normalization.plan(Normalization.Request(Normalization.Mode.LUFS,-20.0,-1.0),.1,LoudnessWavAnalysis.Result(-24.0,.1));assertEquals(4.0,p.appliedGainDb,0.0);assertFalse(p.capped)}
 @Test fun noFabricatedLufsOrSilentPeak() {
  for(request in listOf(Normalization.Request(Normalization.Mode.PEAK,-1.0),Normalization.Request(Normalization.Mode.LUFS,-20.0,-1.0)))try {Normalization.plan(request,0.0,LoudnessWavAnalysis.Result(Double.NEGATIVE_INFINITY,0.0));fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun invalidNumericAndMissingCeilingRejected() {
  for(x in listOf(Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY))try {Normalization.Request(Normalization.Mode.PEAK,x);fail()}catch(_:IllegalArgumentException){}
  try {Normalization.Request(Normalization.Mode.LUFS,-20.0);fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun loudnessLimiterRequestsTargetGainRatherThanPreCappingIt() {val p=Normalization.plan(Normalization.Request(Normalization.Mode.LUFS_LIMITER,-14.0,-1.0),.5,LoudnessWavAnalysis.Result(-24.0,.5));assertEquals(10.0,p.appliedGainDb,0.0);assertFalse(p.capped)}
 @Test fun loudnessLimiterCeilingMatchesSupportedLimiterRange(){for(ceiling in listOf(-25.0,1.0))try{Normalization.Request(Normalization.Mode.LUFS_LIMITER,-14.0,ceiling);fail()}catch(_:IllegalArgumentException){}}
 @Test fun nonFiniteTruePeakCannotAuthorizeLoudnessPlan(){
  for(mode in listOf(Normalization.Mode.LUFS,Normalization.Mode.LUFS_LIMITER))for(peak in listOf(Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY)){
   try{Normalization.plan(Normalization.Request(mode,-14.0,-1.0),0.5,LoudnessWavAnalysis.Result(-24.0,peak));fail()}catch(_:IllegalArgumentException){}
  }
 }
}
