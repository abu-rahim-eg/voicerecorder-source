package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
class EqAudioProcessorTest{
 @Test fun maskPlaybackDrainsExactlyOnceAndFlushDiscardsBufferedTail(){
  val e=EqEngine();e.replaceLayout(listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)))
  val p=EqAudioProcessor(e);val format=AudioProcessor.AudioFormat(16000,1,C.ENCODING_PCM_16BIT);p.configure(format);p.flush()
  val input=ByteBuffer.allocateDirect(10002).order(ByteOrder.nativeOrder());repeat(5001){input.putShort(1000)};input.flip();p.queueInput(input);var count=p.output.remaining();p.queueEndOfStream();count+=p.output.remaining();assertEquals(10002,count);assertTrue(p.isEnded)
  p.flush();val short=ByteBuffer.allocateDirect(2).order(ByteOrder.nativeOrder()).putShort(1000);short.flip();p.queueInput(short);assertEquals(0,p.output.remaining());p.flush();p.queueEndOfStream();assertEquals(0,p.output.remaining())
 }
 @Test fun repeatedMaskAndBypassChangesKeepStereoDryTimeline(){val e=EqEngine();e.replaceLayout(listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)));val p=EqAudioProcessor(e);p.audition=EqAudition.INPUT;p.configure(AudioProcessor.AudioFormat(48000,2,C.ENCODING_PCM_FLOAT));p.flush();val actual=ArrayList<Float>();val expected=ArrayList<Float>();fun collect(){val b=p.output.order(ByteOrder.nativeOrder());while(b.remaining()>=4)actual.add(b.float)};repeat(20){block->val b=ByteBuffer.allocateDirect(123*8).order(ByteOrder.nativeOrder());repeat(246){i->val x=(block*246+i)/10000f;expected.add(x);b.putFloat(x)};b.flip();p.queueInput(b);collect();e.bypass=block%3==0;e.bands[0].freqHz=1000f+block*10};p.queueEndOfStream();collect();assertEquals(expected,actual);assertTrue(p.isEnded)}
 @Test fun invalidReplacementDoesNotConsumeInputOrDrainExistingStream(){val e=EqEngine();e.replaceLayout(listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)));val p=EqAudioProcessor(e);p.audition=EqAudition.INPUT;p.configure(AudioProcessor.AudioFormat(16000,1,C.ENCODING_PCM_FLOAT));p.flush();val block={ByteBuffer.allocateDirect(40).order(ByteOrder.nativeOrder()).apply{repeat(10){putFloat(.2f)};flip()}};p.queueInput(block());assertEquals(0,p.output.remaining());e.bands[0].freqHz=10000f;e.bands[0].q=10f;val next=block();try{p.queueInput(next);fail()}catch(_:IllegalArgumentException){};assertEquals(40,next.remaining());e.bands[0].freqHz=1000f;e.bands[0].q=2f;p.queueInput(next);var bytes=p.output.remaining();p.queueEndOfStream();bytes+=p.output.remaining();assertEquals(80,bytes)}
 @Test fun settingChangeRetainsPendingTimeline(){val e=EqEngine();e.replaceLayout(listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)));val p=EqAudioProcessor(e);p.configure(AudioProcessor.AudioFormat(16000,1,C.ENCODING_PCM_FLOAT));p.flush();var count=0;repeat(2){val b=ByteBuffer.allocateDirect(400).order(ByteOrder.nativeOrder());repeat(100){b.putFloat(.1f)};b.flip();p.queueInput(b);count+=p.output.remaining();e.bypass=true};p.queueEndOfStream();count+=p.output.remaining();assertEquals(800,count)}
}
