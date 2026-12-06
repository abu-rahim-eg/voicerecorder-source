package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class MicrophoneEqAnalysisTest {
 private fun sound()=FloatArray(32000){(.2*sin(2*PI*500*it/16000)+.1*sin(2*PI*2000*it/16000)).toFloat()}
 @Test fun proposesOrderedZeroGainBandsWithoutInferringCorrection(){val a=MicrophoneEqAnalysis(16000,16000);a.add(sound());val p=a.proposal(12);assertEquals(12,p.bands.size);assertTrue(p.bands.all{it.gainDb==0.0 && it.q in .1..30.0});assertTrue(p.bands.zipWithNext().all{it.first.frequencyHz<it.second.frequencyHz});assertTrue(p.activeLowHz<500 && p.activeHighHz>2000);assertFalse(p.clipped)}
 @Test fun fragmentsAreEquivalentAndTargetNyquistIsRespected(){val input=sound();val a=MicrophoneEqAnalysis(16000,8000);a.add(input);val b=MicrophoneEqAnalysis(16000,8000);var at=0;while(at<input.size){val n=min(37,input.size-at);b.add(input.copyOfRange(at,at+n));at+=n};assertEquals(a.proposal(8),b.proposal(8));assertTrue(a.proposal(8).activeHighHz<4000)}
 @Test fun silenceAndTooShortSpeechRefusedAndClippingReported(){val a=MicrophoneEqAnalysis(16000,16000);a.add(FloatArray(32000));try{a.proposal(8);fail()}catch(_:IllegalArgumentException){};val b=MicrophoneEqAnalysis(16000,16000);b.add(FloatArray(1000){.1f});try{b.proposal(8);fail()}catch(_:IllegalArgumentException){};val c=MicrophoneEqAnalysis(16000,16000);c.add(FloatArray(32000){sin(2*PI*500*it/16000).toFloat()});assertTrue(c.proposal(8).clipped)}
}
