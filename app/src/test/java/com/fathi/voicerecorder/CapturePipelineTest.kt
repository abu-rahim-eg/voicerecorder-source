package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.*

/** Pure pipeline tests exercise the same ordering as the Android service. Not device tests. */
class CapturePipelineTest {
 private fun pcm(n:Int,v:Float)=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(n){b.putFloat(v)}}.array()
 @Test fun rawTriggerSurvivesRangeMuteAndTimeRemainsLinked(){val a=AutomaticCaptureBuffer(AutomaticCaptureControl.Settings(-50,1,1),8000,1,32);val r=CaptureRange.Processor(CaptureRange.Parameters(lowerDb=-30,upperDb=-10),8000,1,32);val raw=pcm(160,.01f);val out=a.process(raw).fold(ByteArray(0)){b,s->b+r.process(s.pcm)}+r.finish();assertEquals(raw.size,out.size);assertTrue(out.all{it==0.toByte()});assertEquals(AutomaticCaptureControl.State.RECORDING,a.control.state)}
 @Test fun disabledRangeIgnoresStoredLargeFadeMemory(){val r=CaptureRange.Processor(CaptureRange.Parameters(enabled=false,fadesEnabled=true,fadeOutMs=60000),192000,2,32);val data=pcm(8,.00001f);assertArrayEquals(data,r.process(data))}
 @Test fun manualBoundaryDrainsBothBuffersWithoutCombiningAcrossGap(){val a=AutomaticCaptureBuffer(AutomaticCaptureControl.Settings(-40,1,1),8000,1,32);var r=CaptureRange.Processor(CaptureRange.Parameters(),8000,1,32);val first=pcm(171,.1f);var out=ByteArray(0);for(s in a.process(first))out+=r.process(s.pcm);for(s in a.manualPause())out+=r.process(s.pcm);out+=r.finish();assertArrayEquals(first,out);a.manualResume();r=CaptureRange.Processor(CaptureRange.Parameters(),8000,1,32);val second=pcm(11,.2f);out=ByteArray(0);for(s in a.process(second))out+=r.process(s.pcm);for(s in a.finish())out+=r.process(s.pcm);out+=r.finish();assertArrayEquals(second,out)}
 @Test fun continuationRetainsSessionProcessingWithoutChangingChoice(){val automatic=AutomaticCaptureControl.Settings(-40,2,5);val selected=CaptureConfig(Format.MP3,48000,16,128,false,Source.MIC_BOTTOM,automaticCapture=automatic,captureRange=CaptureRange.Parameters(lowerDb=-45,upperDb=-3));val result=selected.continuing(WavIO.Info(44100,2,24,1,44,12));assertEquals(automatic,result.automaticCapture);assertEquals(selected.captureRange,result.captureRange);assertEquals(Format.MP3,selected.format);assertEquals(Format.WAV,result.format)}
}
