package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ListeningLevelMatchTest {
 private fun level(rms: Double)=WavAnalysis.Result(100,48000,listOf(WavAnalysis.Channel(rms,rms,0)))
 @Test fun louderSideAttenuatesAndQuieterNeverBoosts() {
  val gains=ListeningLevelMatch.gains(level(.2),level(.4));assertEquals(1f,gains.first,0f);assertEquals(.5f,gains.second,0f)
  val reverse=ListeningLevelMatch.gains(level(.4),level(.2));assertEquals(.5f,reverse.first,0f);assertEquals(1f,reverse.second,0f)
 }
 @Test fun silenceDoesNotCreateInfiniteGain() {assertEquals(1f to 1f,ListeningLevelMatch.gains(level(0.0),level(.4)))}
}
