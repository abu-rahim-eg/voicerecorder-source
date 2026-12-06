package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException

class MultitrackInspectionCancellationTest {
 private val identity=MultitrackProject.ContentIdentity(100,"a".repeat(64))
 private val observed=MultitrackSources.Observed(identity,100,48000,1)
 private fun project()=MultitrackProject("Test",48000,listOf(MultitrackProject.Source("s","/audio.wav",100,48000,1,identity)),emptyList())
 @Test fun finalSourceCancellationCannotReturnReady(){var stop=false
  try{MultitrackSources.inspect(project(),MultitrackSources.Resolver{_,_->stop=true;observed}){stop};fail("Canceled inspection must not return READY")}catch(_:CancellationException){}
 }
 @Test fun alreadyCanceledAttachmentNeverOpensSource(){var calls=0
  try{MultitrackAddSource.add(null,"/audio.wav","Audio",MultitrackSources.Resolver{_,_->calls++;observed}){true};fail()}catch(_:CancellationException){}
  assertEquals(0,calls)
 }
 @Test fun cancellationAfterAttachmentInspectionWinsOverInvalidObservedFormat(){var stop=false
  try{MultitrackAddSource.add(null,"/audio.wav","Audio",MultitrackSources.Resolver{_,_->stop=true;observed.copy(rate=1)}){stop};fail()}catch(_:CancellationException){}
 }
 @Test fun finalBatchCancellationWinsOverInvalidObservedFormat(){var stop=false
  try{MultitrackBatchOpen.prepare(listOf(MultitrackBatchOpen.Selection("/audio.wav","Audio")),MultitrackSources.Resolver{_,_->stop=true;observed.copy(rate=1)}){stop};fail()}catch(_:CancellationException){}
 }
}
