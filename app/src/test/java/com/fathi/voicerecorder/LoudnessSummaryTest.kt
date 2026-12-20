package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class LoudnessSummaryTest {
 @Test fun silentDoesNotPrintNumericInfinityOrNaN(){val s=LoudnessSummary.text(LoudnessWavAnalysis.Result(Double.NEGATIVE_INFINITY,0.0),8.0);assertFalse(s.contains("Infinity"));assertFalse(s.contains("NaN"));assertTrue(s.contains("Unavailable"))}
 @Test fun shortAudioHasExplicitWindowRequirements(){val s=LoudnessSummary.text(LoudnessWavAnalysis.Result(-20.0,.8),.1);assertTrue(s, s.contains("needs 400 ms"));assertTrue(s, s.contains("needs 3 seconds"));assertFalse(s, s.contains("needs400ms"));assertFalse(s, s.contains("needs3seconds"))}
 @Test fun completeSummaryKeepsDistinctUnits(){val s=LoudnessSummary.text(LoudnessWavAnalysis.Result(-18.0,1.0,-17.0,-15.0,-18.0,-16.0,4.5),10.0);assertTrue(s, s.contains("minus 18 LUFS"));assertTrue(s, s.contains("0 decibels"));assertTrue(s, s.contains("4 and a half LU"));assertTrue(s, s.contains("minus 15 LUFS"));assertTrue(s, s.contains("minus 16 LUFS"))}
 @Test fun rangeNotInventedForTooShortAudio(){val s=LoudnessSummary.text(LoudnessWavAnalysis.Result(-18.0,1.0,rangeLu=4.0),2.0);assertTrue(s.contains("Loudness range: Unavailable"))}
 @Test fun invalidDurationRefused(){try{LoudnessSummary.text(LoudnessWavAnalysis.Result(-18.0,1.0),Double.NaN);fail()}catch(_:IllegalArgumentException){}}
}
