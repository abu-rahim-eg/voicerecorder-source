package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class EqLayoutReplacementTest {
 @Test fun replacementPreservesOldSnapshotAndMetadata(){val e=EqEngine();e.outputGainDb=3f;e.bypass=true;val old=e.bands;val next=listOf(EqBand(1,freqHz=500f,q=2f));e.replaceLayout(next);assertEquals(EqEngine.DEFAULT_BANDS,old.size);assertEquals(1,e.bands.size);assertEquals(3f,e.outputGainDb,0f);assertTrue(e.bypass);next[0].freqHz=900f;assertEquals(500f,e.bands[0].freqHz,0f)}
 @Test fun unsupportedLayoutNeverReplacesCurrent(){val e=EqEngine();val old=e.bands;try{e.replaceLayout(listOf(EqBand(1,q=30f)));fail()}catch(_:IllegalArgumentException){};assertSame(old,e.bands)}
}
