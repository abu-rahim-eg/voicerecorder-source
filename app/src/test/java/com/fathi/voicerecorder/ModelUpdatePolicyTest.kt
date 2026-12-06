package com.fathi.voicerecorder

import java.io.*
import org.junit.Assert.*
import org.junit.Test

class ModelUpdatePolicyTest {
 @Test fun onlyReviewedOwnerEndpointsAndInstalledModelsAreWatched(){assertEquals(setOf("Silero VAD","GTCRN","Room dereverb"),ModelUpdatePolicy.watches.map{it.name}.toSet());assertTrue(ModelUpdatePolicy.watches.all{it.endpoint.startsWith("https://api.github.com/repos/") || it.endpoint=="https://huggingface.co/api/models/audiojs/dereverb-room"})}
 @Test fun unchangedObjectsPassAndChangedObjectIsOnlyReviewCandidate(){for(w in ModelUpdatePolicy.watches){assertEquals(ModelUpdatePolicy.Status.SAME_PINNED_OBJECT,ModelUpdatePolicy.compare(w,w.pinnedObject,w.pinnedBytes));assertEquals(ModelUpdatePolicy.Status.UPSTREAM_CHANGE_REQUIRES_REVIEW,ModelUpdatePolicy.compare(w,"f".repeat(40),w.pinnedBytes))}}
 @Test fun sizeChangeAndMalformedObjectCannotClaimSamePin(){val w=ModelUpdatePolicy.watches.first();assertEquals(ModelUpdatePolicy.Status.UPSTREAM_CHANGE_REQUIRES_REVIEW,ModelUpdatePolicy.compare(w,w.pinnedObject,w.pinnedBytes!!+1));for(id in listOf("","https://example.com","g".repeat(40))){try{ModelUpdatePolicy.compare(w,id,1);fail()}catch(_:IllegalArgumentException){}}}
 @Test fun atMostOneAttemptPerDayAndClockRollbackIsRecoverable(){assertTrue(ModelUpdatePolicy.due(100,0));assertFalse(ModelUpdatePolicy.due(100,100));assertFalse(ModelUpdatePolicy.due(100+ModelUpdatePolicy.INTERVAL-1,100));assertTrue(ModelUpdatePolicy.due(100+ModelUpdatePolicy.INTERVAL,100));assertTrue(ModelUpdatePolicy.due(99,100))}
 @Test fun boundedMetadataRefusesOversizeAndNoProgress(){try{ModelUpdatePolicy.bounded(ByteArray(2097153).inputStream());fail()}catch(_:IllegalArgumentException){};val stuck=object:InputStream(){override fun read()=0;override fun read(b:ByteArray,o:Int,n:Int)=0};try{ModelUpdatePolicy.bounded(stuck);fail()}catch(_:IllegalStateException){}}
 @Test fun eofCancellationNeverReturnsMetadata(){var stop=false;val input=object:ByteArrayInputStream("{}".toByteArray()){override fun read(b:ByteArray,o:Int,n:Int):Int {val v=super.read(b,o,n);if(v<0)stop=true;return v}};try{ModelUpdatePolicy.bounded(input){stop};fail()}catch(_:java.util.concurrent.CancellationException){}}
}
