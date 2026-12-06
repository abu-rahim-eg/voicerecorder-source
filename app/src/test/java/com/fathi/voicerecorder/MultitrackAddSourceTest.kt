package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
class MultitrackAddSourceTest {
 private val identity=MultitrackProject.ContentIdentity(100,"a".repeat(64))
 private val resolver=MultitrackSources.Resolver{_,_->MultitrackSources.Observed(identity,10,48000,2)}
 @Test fun providerReferenceAndIdentityArePreserved(){val p=MultitrackAddSource.add(null,"content://provider/original","Source",resolver);assertEquals("content://provider/original",p.sources.single().reference);assertEquals(identity,p.sources.single().identity);assertEquals(10L,p.tracks.single().clips.single().frames)}
 @Test fun attachesWithoutChangingExistingSources(){val a=MultitrackAddSource.add(null,"/original.wav","A",resolver);val b=MultitrackAddSource.add(a,"/other.wav","B",resolver);assertEquals(a.sources.single(),b.sources.first());assertEquals(a.tracks.single(),b.tracks.first());assertEquals(2,b.tracks.size)}
 @Test fun differentRateIsNotResampled(){val p=MultitrackProject("P",44100,emptyList(),emptyList());try{MultitrackAddSource.add(p,"/original.wav","A",resolver);fail()}catch(_:IllegalArgumentException){};assertTrue(p.sources.isEmpty())}
 @Test fun cancellationDoesNotReturnAttachedProject(){try{MultitrackAddSource.add(null,"/original.wav","A",resolver){true};fail()}catch(_:CancellationException){}}
 @Test fun labelsCannotContainControlCharacters(){val p=MultitrackAddSource.add(null,"/original.wav","\n\t",resolver);assertEquals("Audio source",p.tracks.single().name)}
}
