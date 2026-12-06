package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class UriSaveAsNewPlanTest{
 private fun plan()=UriSaveAsNewPlan("content://source/a","أصل.wav",100,"a".repeat(64),"content://destination/tree","Separate.wav")
 @Test fun reviewedSeparateNameRetainsSourceAndNoEffects(){val p=plan();p.validate();assertTrue(p.review().contains("must remain unchanged"));assertTrue(p.review().contains("does not execute a copy"))}
 @Test fun replacementAndMalformedParametersRefused(){for(p in listOf(plan().copy(overwrite=true),plan().copy(destinationTree="content://source/a"),plan().copy(sourceSha="missing"),plan().copy(sourceBytes=0),plan().copy(destinationName="../original.wav"),plan().copy(destinationName=" name.wav "),plan().copy(sourceUri="file:///old.wav"))){try{p.validate();fail()}catch(_:IllegalArgumentException){}}}
}
