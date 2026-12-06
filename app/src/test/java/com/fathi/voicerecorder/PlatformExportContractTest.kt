package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class PlatformExportContractTest {
 @Test fun aacStereoAndCommonRatesAccepted(){for(rate in listOf(8000,16000,44100,48000))PlatformExportContract.validate(PlatformExportContract.Codec.AAC,rate,2,128)}
 @Test fun opusRoutePreserves48kStereo(){PlatformExportContract.validate(PlatformExportContract.Codec.OPUS,48000,2,192)}
 @Test(expected=IllegalArgumentException::class) fun noHiddenOpusResample(){PlatformExportContract.validate(PlatformExportContract.Codec.OPUS,44100,2,128)}
 @Test(expected=IllegalArgumentException::class) fun noHiddenDownmix(){PlatformExportContract.validate(PlatformExportContract.Codec.AAC,48000,6,128)}
 @Test(expected=IllegalArgumentException::class) fun unsupportedBitrateRefused(){PlatformExportContract.validate(PlatformExportContract.Codec.AAC,48000,2,3)}
 @Test fun timestampsUseExactFrameCountWithoutProductOverflow(){assertEquals(1000000L,PlatformExportContract.timestampUs(48000,48000));assertEquals(333333L,PlatformExportContract.timestampUs(16000,48000));assertEquals(1000000000000000L,PlatformExportContract.timestampUs(48000000000000L,48000))}
}
