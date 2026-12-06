package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class TrimChainTest {
 private val K=OrderedAudioEffects.Kind.TRIM
 @Test fun schemaRoundTripKeepsTrim(){val c=OrderedAudioEffects().add(listOf(K));val ch=c.replace(c.items.single().copy(trimStartMs=1234,trimEndMs=567));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))}
 @Test fun v6FileLoadsNoTrim(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val b=OrderedEffectsFile.encode(c);val old=b.copyOf(b.size-44-245-13-4-16-9);old[7]=6;assertEquals(c,OrderedEffectsFile.decode(old))}
 @Test fun trimIsInTimeEditsAndChangesTimeline(){assertEquals(OrderedAudioEffects.Category.TIME,K.category);val i=OrderedAudioEffects().add(listOf(K)).items.single();assertFalse(OrderedEffectsCompatibility.preservesTimeline(i));assertTrue(OrderedEffectsCompatibility.preservesTimeline(i.copy(bypass=true)))}
 @Test fun negativeOrHugeTrimRefused(){val c=OrderedAudioEffects().add(listOf(K));for(v in listOf(-1L,OrderedAudioEffects.MAX_TRIM_MS+1)){try{c.replace(c.items.single().copy(trimStartMs=v));fail()}catch(_:IllegalArgumentException){}}}
 @Test fun orderKept(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.FADE,K));assertEquals(listOf(OrderedAudioEffects.Kind.FADE,K),c.items.map{it.kind})}
}
