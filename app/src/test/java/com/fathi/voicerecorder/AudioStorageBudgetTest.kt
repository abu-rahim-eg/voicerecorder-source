package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class AudioStorageBudgetTest {
 @Test fun stereoFloatEstimateUsesEightBytesPerFrame(){assertEquals(48000L*8+44,AudioStorageBudget.floatWaveBytes(1000000,48000,2))}
 @Test fun fractionalFrameRoundsUpNotDown(){assertEquals(52L,AudioStorageBudget.floatWaveBytes(1,44100,2))}
 @Test(expected=IllegalArgumentException::class) fun enormousDurationFailsWithoutOverflow(){AudioStorageBudget.floatWaveBytes(Long.MAX_VALUE,192000,2)}
 @Test fun exactReserveBoundaryAndUnknownSpace(){AudioStorageBudget.requireFree(0,100);AudioStorageBudget.requireFree(AudioStorageBudget.RESERVE+100,100)}
 @Test(expected=IllegalArgumentException::class) fun lowSpaceRefused(){AudioStorageBudget.requireFree(AudioStorageBudget.RESERVE+99,100)}
 @Test(expected=IllegalArgumentException::class) fun checkedStorageSumCannotOverflow(){AudioStorageBudget.requireFree(Long.MAX_VALUE,Long.MAX_VALUE)}
 @Test(expected=IllegalArgumentException::class) fun noHiddenMultichannelDownmix(){AudioStorageBudget.floatWaveBytes(1000000,48000,6)}
}
