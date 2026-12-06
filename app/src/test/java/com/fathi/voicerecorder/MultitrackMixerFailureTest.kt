package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
class MultitrackMixerFailureTest {
 private fun project():MultitrackProject {
  val identity=MultitrackProject.ContentIdentity(100,"a".repeat(64))
  val source=MultitrackProject.Source("s","/original.wav",100,48000,1,identity)
  return MultitrackProject("P",48000,listOf(source),listOf(MultitrackProject.Track("t","T",listOf(MultitrackProject.Clip("c","s",0,100,0)))),eq=MultitrackEq(master=EqSnapshot(0f,false,listOf(EqBand(1,gainDb=6f)))))
 }
 @Test fun readerFailurePreventsReuseOfPartiallyAdvancedEqState(){var calls=0;val session=MultitrackMixer.Session(project(),MultitrackMixer.Reader{_,_,n->calls++;if(calls==2)throw IllegalStateException("read failure");FloatArray(n){.5f}});session.read(0,10);try{session.read(10,10);fail()}catch(_:IllegalStateException){};try{session.read(10,10);fail()}catch(_:IllegalStateException){};assertEquals(2,calls)}
 @Test fun cancellationAfterProcessingPreventsRetryOnChangedState(){var checks=0;var reads=0;val session=MultitrackMixer.Session(project(),MultitrackMixer.Reader{_,_,n->reads++;FloatArray(n){.5f}});try{session.read(0,10){++checks>=3};fail()}catch(_:CancellationException){};assertEquals(1,reads);try{session.read(0,10);fail()}catch(_:IllegalStateException){};assertEquals(1,reads)}
 @Test fun rejectedPreflightSeekDoesNotPoisonUntouchedSession(){val session=MultitrackMixer.Session(project(),MultitrackMixer.Reader{_,_,n->FloatArray(n)});try{session.read(1,1);fail()}catch(_:IllegalArgumentException){};assertEquals(2,session.read(0,1).size)}
}
