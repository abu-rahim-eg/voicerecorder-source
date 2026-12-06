package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.*

class AutomaticCaptureBufferTest {
 private fun pcm(n:Int,value:Float)=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(n){b.putFloat(value)}}.array()
 private fun output(s:List<AutomaticCaptureBuffer.Slice>)=s.fold(ByteArray(0)){a,b->a+b.pcm}
 private fun buffer(retain:Int=1)=AutomaticCaptureBuffer(AutomaticCaptureControl.Settings(-30,2,retain),8000,1,32)
 @Test fun initialSilenceDroppedButTriggerAndPartialTailKept(){val p=buffer();assertEquals(0,output(p.process(pcm(160,0f))).size);val input=pcm(171,.1f);assertArrayEquals(input,output(p.process(input))+output(p.finish()))}
 @Test fun rawDetectorCanTriggerDespiteMutedPayload(){val p=buffer();val payload=pcm(160,0f);assertArrayEquals(payload,output(p.process(payload,raw=pcm(160,.1f))));assertEquals(AutomaticCaptureControl.State.RECORDING,p.control.state)}
 @Test fun retentionAndPauseDelayAreIndependent(){val p=buffer();p.process(pcm(160,.1f));val slices=p.process(pcm(8000*3,0f));assertEquals(8000*4,output(slices).size);assertEquals(1,slices.count{it.transition==AutomaticCaptureControl.Transition.PAUSE});assertEquals(AutomaticCaptureControl.State.AUTO_PAUSED,p.control.state);val trigger=pcm(160,.1f);assertArrayEquals(trigger,output(p.process(trigger)))}
 @Test fun longerRetentionKeepsRealQuietFramesNotPadding(){val p=buffer(5);p.process(pcm(160,.1f));assertEquals(3*8000*4,output(p.process(pcm(3*8000,0f))).size);assertEquals(AutomaticCaptureControl.State.AUTO_PAUSED,p.control.state);assertEquals(0,output(p.finish()).size)}
 @Test fun fragmentationIsIndependent(){val data=pcm(160,0f)+pcm(160,.1f)+pcm(25000,0f)+pcm(201,.1f);val a=buffer();val expected=output(a.process(data))+output(a.finish());val b=buffer();val result=java.io.ByteArrayOutputStream();var at=0;while(at<data.size){val n=minOf(148,data.size-at);result.write(output(b.process(data.copyOfRange(at,at+n))));at+=n};result.write(output(b.finish()));assertArrayEquals(expected,result.toByteArray())}
 @Test fun manualPauseDrainsPartialThenCannotAutoResume(){val p=buffer();p.process(pcm(160,.1f));assertEquals(0,output(p.process(pcm(11,.1f))).size);assertEquals(44,output(p.manualPause()).size);assertEquals(0,output(p.process(pcm(160,.9f))).size);p.manualResume();assertEquals(640,output(p.process(pcm(160,.1f))).size)}
 @Test fun stereoDetectorIsLinkedAndNonFiniteRefused(){val data=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(.1f).putFloat(0f).array();assertEquals(-20.0,PcmRms.dbfs(data,8,32,2),.00001);try{PcmRms.dbfs(pcm(1,Float.NaN),4,32,1);fail()}catch(_:IllegalArgumentException){}}
}
