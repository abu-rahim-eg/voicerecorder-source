package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class WorkingAudioNoticeTest {
 @Test fun pcmDepthsDescribeExactFloatRepresentationWithoutHiddenDownmix(){for(bits in listOf(16,24)){val s=WorkingAudioNotice.describe(WavIO.Info(44100,2,bits,1,44,200));assertTrue(s.contains("PCM$bits"));assertTrue(s.contains("represented exactly"));assertTrue(s.contains("44100 Hz,2 channels preserved"));assertTrue(s.contains("No sample-rate conversion or downmix"))}}
 @Test fun floatInputDoesNotClaimIntegerQuantization(){val s=WorkingAudioNotice.describe(WavIO.Info(48000,1,32,3,44,200));assertTrue(s.contains("already 32-bit float"));assertFalse(s.contains("quantiz"));assertTrue(s.contains("Original unchanged"))}
 @Test fun decodedNoticeDoesNotClaimLosslessOrOriginalHighDepth(){val s=WorkingAudioNotice.decoded(WavIO.Info(48000,2,32,3,44,200));assertTrue(s.contains("may supply 16-bit"));assertTrue(s.contains("cannot restore"));assertTrue(s.contains("guarantee original high-depth"));assertTrue(s.contains("no resampling or downmix"))}
 @Test fun unsupportedPcmContractRefused(){try{WorkingAudioNotice.describe(WavIO.Info(48000,2,32,1,44,200));fail()}catch(_:IllegalStateException){}}
}
