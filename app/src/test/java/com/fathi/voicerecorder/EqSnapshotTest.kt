package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class EqSnapshotTest {
    @Test fun newFileSessionIsNeutralWithoutMutatingEarlierDraft() {
        val previous=EqEngine();previous.outputGainDb=8f;previous.bands[0].gainDb=12f
        previous.bands[0].solo=true;previous.addBand().gainDb=-7f
        val retained=EqSnapshot.capture(previous)
        val fresh=EqEngine()
        assertEquals(EqEngine.DEFAULT_BANDS,fresh.bands.size)
        assertEquals(0f,fresh.outputGainDb,0f)
        assertFalse(fresh.bypass)
        assertTrue(fresh.bands.all { it.gainDb==0f && it.enabled && !it.solo })
        assertEquals(retained,EqSnapshot.capture(previous))
        retained.applyTo(fresh)
        assertEquals(retained,EqSnapshot.capture(fresh))
    }

    @org.junit.Test fun thirtyDbEndpointsRoundTrip() {
        val engine=EqEngine();engine.outputGainDb=30f;engine.bands[0].gainDb=-30f
        val snapshot=EqSnapshot.decode(EqSnapshot.capture(engine).encode())
        org.junit.Assert.assertEquals(30f,snapshot.outputGainDb,0f)
        org.junit.Assert.assertEquals(-30f,snapshot.bands[0].gainDb,0f)
    }

    @Test fun roundtripRetainsAddedBandsEveryFlagAndEmptyBandList() {
        val engine=EqEngine();engine.addBand().apply {
            freqHz=1234f;gainDb=-7f;q=2f;type=FilterType.HIGH_PASS;enabled=false;solo=true;slopeDb=48
        };engine.outputGainDb=-2f;engine.bypass=true
        val snapshot=EqSnapshot.capture(engine);val restored=EqEngine()
        EqSnapshot.decode(snapshot.encode()).applyTo(restored)
        assertEquals(snapshot,EqSnapshot.capture(restored))
        restored.bands.clear()
        val empty=EqSnapshot.decode(EqSnapshot.capture(restored).encode())
        empty.applyTo(engine);assertTrue(engine.bands.isEmpty())
    }
    @Test fun legacySevenFieldRowsKeepDefaultSlope() {
        val decoded=EqSnapshot.decode("1,1000.0,0.0,4.3,BELL,true,false")
        assertEquals(12,decoded.bands.single().slopeDb);assertEquals(0f,decoded.outputGainDb)
    }
    @Test fun malformedTailCannotPartlyApplyMetadata() {
        val engine=EqEngine();engine.outputGainDb=3f;val before=EqSnapshot.capture(engine)
        try { EqSnapshot.decode("meta,-12.0,true;1,NaN,0.0,1.0,BELL,true,false").applyTo(engine);fail("must reject") }
        catch (_:IllegalArgumentException) {}
        assertEquals(before,EqSnapshot.capture(engine))
    }
    @Test fun duplicateIdsNonfiniteAndInvalidValuesRejected() {
        val row="1,1000.0,0.0,1.0,BELL,true,false,12"
        for (text in listOf("$row;$row","meta,NaN,false;$row",row.replace("1.0,BELL","0.0,BELL"),
            row.replace("true,false","invalid,false"),row.replace(",12",",13"),row.replace("1000.0","Infinity"))) {
            try { EqSnapshot.decode(text);fail("must reject invalid settings") }
            catch (_:IllegalArgumentException) {}
        }
    }
    @Test fun captureAndApplyDoNotAliasMutableBands() {
        val engine=EqEngine();val snapshot=EqSnapshot.capture(engine);engine.bands[0].gainDb=9f
        assertEquals(0f,snapshot.bands[0].gainDb)
        snapshot.applyTo(engine);engine.bands[0].gainDb=7f
        assertEquals(0f,snapshot.bands[0].gainDb)
    }
    @Test fun persistedNumbersIndependentOfArabicLocale() {
        val old=Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val original=EqSnapshot.capture(EqEngine())
            assertEquals(original,EqSnapshot.decode(original.encode()))
        } finally { Locale.setDefault(old) }
    }
    @Test fun neutralResetKeepsAddedBandsFrequenciesAndBandwidths() {
        val engine=EqEngine();engine.addBand().apply {
            freqHz=2378f;q=1.5f;gainDb=10f;type=FilterType.NOTCH;enabled=false;solo=true;regionAudible=false
        };engine.outputGainDb=6f;engine.bypass=true
        val positions=engine.bands.map { Triple(it.id,it.freqHz,it.q) }
        engine.resetNeutral()
        assertEquals(positions,engine.bands.map { Triple(it.id,it.freqHz,it.q) })
        assertEquals(EqEngine.DEFAULT_BANDS+1,engine.bands.size);assertEquals(0f,engine.outputGainDb);assertFalse(engine.bypass)
        engine.bands.forEach { assertEquals(0f,it.gainDb);assertEquals(FilterType.BELL,it.type);assertTrue(it.enabled);assertFalse(it.solo);assertTrue(it.regionAudible) }
    }
    @Test fun finiteButOutOfEditorRangeValuesCannotPoisonFilters() {
        val row="1,1000.0,0.0,1.0,BELL,true,false,12"
        for (text in listOf("meta,999999.0,false;$row",row.replace("1000.0","1.0e30"),
            row.replace("0.0,1.0","99999.0,1.0"),row.replace("1.0,BELL","1.0e30,BELL"))) {
            try { EqSnapshot.decode(text);fail("must reject unsafe values") }
            catch (_:IllegalArgumentException) {}
        }
    }
}
