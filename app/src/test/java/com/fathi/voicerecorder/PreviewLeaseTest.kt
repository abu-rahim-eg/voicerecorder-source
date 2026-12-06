package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class PreviewLeaseTest {
 @Test fun retirementWaitsForAllPairReaders() {var closes=0;val owner=PreviewLease {closes++};val a=owner.acquire();val b=owner.acquire();owner.retire();assertEquals(0,closes);a();assertEquals(0,closes);b();assertEquals(1,closes);b();owner.retire();assertEquals(1,closes)}
 @Test fun unusedDraftCanRetireImmediately() {var closed=false;val owner=PreviewLease {closed=true};owner.retire();assertTrue(closed);try{owner.acquire();fail()}catch(_:IllegalStateException){}}
}
