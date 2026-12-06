package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
class ContinuationPcmTest {
 private class Input(private val samples:ShortArray,override val format:ContinuationPcm.Format=ContinuationPcm.Format(48000,1),override val exactTimeline:Boolean=true):ContinuationPcm.Input {
  override val frames get()=samples.size/format.channels.toLong();var at=0;var verifications=0;var closed=false
  override fun read(requestedFrames:Int):ShortArray {val end=minOf(samples.size,at+minOf(requestedFrames,73)*format.channels);return samples.copyOfRange(at,end).also{at=end}}
  override fun verifyUnchanged(){verifications++}
  override fun close(){closed=true}
 }
 private class Sink:ContinuationPcm.Sink {
  val samples=mutableListOf<Short>();var finished:Long?=null
  override fun write(samples:ShortArray,frames:Int){this.samples.addAll(samples.toList())}
  override fun finish(totalFrames:Long){finished=totalFrames}
 }
 @Test fun beforeAndAfterPreserveExactSamplesAcrossUnevenStereoBlocks() {
  for(order in ContinuationPcm.Order.values()) {
   val a=ShortArray(10002){it.toShort()};val b=ShortArray(522){(-it).toShort()};val format=ContinuationPcm.Format(44100,2)
   val original=Input(a,format);val addition=Input(b,format);val sink=Sink()
   assertEquals(5262L,ContinuationPcm.join(original,addition,order,sink));assertEquals(5262L,sink.finished)
   assertArrayEquals(if(order==ContinuationPcm.Order.BEFORE)b+a else a+b,sink.samples.toShortArray())
   assertEquals(3,original.verifications);assertEquals(3,addition.verifications);assertFalse(original.closed);assertFalse(addition.closed)
  }
 }
 @Test fun formatAndUnverifiedGaplessTimelineFailBeforeWriting() {
  val a=Input(shortArrayOf(1));val sink=Sink()
  for(b in listOf(Input(shortArrayOf(2),ContinuationPcm.Format(16000,1)),Input(shortArrayOf(2),exactTimeline=false))) {
   try{ContinuationPcm.join(a,b,ContinuationPcm.Order.AFTER,sink);fail()}catch(_:IllegalArgumentException){}
   assertTrue(sink.samples.isEmpty());assertNull(sink.finished)
  }
 }
 @Test fun truncationExtraSamplesAndChangedInputsCannotFinish() {
  for(mode in 0..2) {
   val a=Input(shortArrayOf(1,2));val sink=Sink()
   val bad=object:ContinuationPcm.Input {
    override val format=a.format;override val frames=1L;override val exactTimeline=true;var reads=0;var verifies=0
    override fun read(requestedFrames:Int):ShortArray {reads++;return if(mode==0 || mode==2 && reads>1)ShortArray(0)else shortArrayOf(3)}
    override fun verifyUnchanged(){if(mode==2 && ++verifies>1)error("Changed source")}
    override fun close(){}
   }
   try{ContinuationPcm.join(a,bad,ContinuationPcm.Order.AFTER,sink);fail()}catch(_:IllegalStateException){}catch(_:IllegalArgumentException){}
   assertNull(sink.finished)
  }
 }
 @Test fun cancellationAndSinkFailureNeverFinishOrCloseCallerInputs() {
  val a=Input(shortArrayOf(1));val b=Input(shortArrayOf(2));val sink=Sink()
  try{ContinuationPcm.join(a,b,ContinuationPcm.Order.AFTER,sink){true};fail()}catch(_:CancellationException){}
  assertTrue(sink.samples.isEmpty());assertNull(sink.finished)
  val failure=java.io.IOException("Encoder failed")
  try{ContinuationPcm.join(a,b,ContinuationPcm.Order.AFTER,object:ContinuationPcm.Sink{override fun write(samples:ShortArray,frames:Int){throw failure};override fun finish(totalFrames:Long){fail()}});fail()}catch(e:java.io.IOException){assertSame(failure,e)}
  assertFalse(a.closed);assertFalse(b.closed)
 }
}
