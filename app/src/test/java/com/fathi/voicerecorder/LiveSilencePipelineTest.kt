package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.*
class LiveSilencePipelineTest {
 private fun pcm(n:Int,v:Float)=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(n){b.putFloat(v)}}.array()
 @Test fun automaticSlicesPreserveRawDetectorAndIndependentBudgets(){val a=AutomaticCaptureBuffer(AutomaticCaptureControl.Settings(-50,2,3),8000,1,32);val s=LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,1,32);val raw=pcm(160,.1f)+pcm(24000,.001f)+pcm(160,.1f);val muted=ByteArray(raw.size);val out=java.io.ByteArrayOutputStream();for(slice in a.process(muted,raw=raw))out.write(s.process(slice.pcm,detector=slice.raw));for(slice in a.finish())out.write(s.process(slice.pcm,detector=slice.raw));out.write(s.finish());assertEquals((160+8000+160)*4,out.size());assertTrue(out.toByteArray().all{it==0.toByte()})}
 @Test fun rangeMuteDoesNotChangeRawSilenceDecision(){val s=LiveSilenceShortener(LiveSilenceShortener.Settings(-50,1),8000,1,32);val r=CaptureRange.Processor(CaptureRange.Parameters(lowerDb=-30,upperDb=-10),8000,1,32);val input=pcm(16000,.01f);val out=r.process(s.process(input))+r.process(s.finish())+r.finish();assertEquals(input.size,out.size);assertTrue(out.all{it==0.toByte()});assertEquals(0L,s.omittedFrames)}
 @Test fun pauseResetDoesNotCarryOldQuietBudget(){val first=LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,1,32);assertEquals(32000,(first.process(pcm(16000,.001f))+first.finish()).size);val resumed=LiveSilenceShortener(first.settings,8000,1,32);assertEquals(32000,(resumed.process(pcm(16000,.001f))+resumed.finish()).size)}
 @Test fun frameTimedNotificationNamesTheRightMode(){assertEquals("Live silence shortening. Saved: 5 seconds",CaptureNotificationTiming.text(true,false,false,5000,true))}
}
