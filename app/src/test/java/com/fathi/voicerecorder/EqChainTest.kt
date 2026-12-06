package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class EqChainTest {
    @Test fun changingOneBandKeepsOtherSettingsIndependent() {
        val engine=EqEngine();val original=engine.bands[1].copy()
        engine.bands[0].apply {freqHz=500f;gainDb=8f;q=2f;type=FilterType.HIGH_SHELF;enabled=false;solo=true;slopeDb=48}
        assertEquals(original,engine.bands[1]);val copy=EqSnapshot.decode(EqSnapshot.capture(engine).encode())
        assertEquals(engine.bands[0],copy.bands[0]);assertEquals(original,copy.bands[1])
    }
    @Test fun neutralAndBypassPreservePcm16EverySignedValueExactly() {
        val original=ByteArray(65536*2)
        for (v in 0..65535) { original[v*2]=v.toByte();original[v*2+1]=(v ushr 8).toByte() }
        val engine=EqEngine();val chain=EqChain(engine);chain.prepare(1,48000)
        val neutral=original.copyOf();chain.processPcm16(neutral,neutral.size,1);assertArrayEquals(original,neutral)
        engine.bands[0].gainDb=10f;engine.outputGainDb=-6f;engine.bypass=true;chain.prepare(1,48000)
        val bypass=original.copyOf();chain.processPcm16(bypass,bypass.size,1);assertArrayEquals(original,bypass)
    }
    @Test fun activeOutputGainUsesCorrectSignedScaleWithoutWrapping() {
        val engine=EqEngine().apply { bands.clear();outputGainDb=6.0206f }
        val chain=EqChain(engine);chain.prepare(1,48000)
        val data=byteArrayOf(0,64,0,-64,-1,127,0,-128)
        chain.processPcm16(data,data.size,1)
        fun sample(i: Int)=((data[i].toInt() and 255) or (data[i+1].toInt() shl 8)).toShort().toInt()
        assertEquals(32767,sample(0));assertEquals(-32768,sample(2))
        assertEquals(32767,sample(4));assertEquals(-32768,sample(6))
    }
    @Test fun reconfigureChannelsRebuildsStateInsteadOfIndexingOldArray() {
        val engine=EqEngine().apply { bands[0].gainDb=3f };val chain=EqChain(engine)
        chain.prepare(1,48000);assertTrue(chain.process(0.2f,0).isFinite())
        chain.prepare(2,44100);assertTrue(chain.process(0.2f,1).isFinite())
    }
    @Test fun invalidPcmBlockIsRejectedWithoutChangingBytes() {
        val chain=EqChain(EqEngine());chain.prepare(2,48000);val data=byteArrayOf(1,2,3,4);val before=data.copyOf()
        for (length in listOf(-1,3,5)) {
            try { chain.processPcm16(data,length,2);fail("must reject") } catch (_:IllegalArgumentException) {}
            assertArrayEquals(before,data)
        }
    }
    @Test fun flushResetCannotLeakPreviousFilterTailIntoNewStream() {
        val engine=EqEngine().apply { bands.clear();addBand().apply { freqHz=1000f;gainDb=12f;q=2f } }
        val chain=EqChain(engine);chain.prepare(1,48000);chain.process(1f,0)
        assertTrue(kotlin.math.abs(chain.process(0f,0)) > 0f)
        chain.reset();chain.prepare(1,48000)
        repeat(100) { assertEquals(0f,chain.process(0f,0)) }
    }
    @Test fun preparedBlockKeepsStableBandSnapshotUntilNextPrepare() {
        val engine=EqEngine().apply { bands.clear();addBand().apply { gainDb=6f } }
        val chain=EqChain(engine);chain.prepare(1,48000)
        engine.bands[0].gainDb=Float.NaN
        repeat(100) { assertTrue(chain.process(0.2f,0).isFinite()) }
        engine.bands.clear();chain.prepare(1,48000)
        assertEquals(0.2f,chain.process(0.2f,0))
    }
}
