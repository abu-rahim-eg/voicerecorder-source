package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.*
class CaptureRangeMeasurementTest {
 private fun pcm(n:Int,v:Float)=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(n){b.putFloat(v)}}.array()
 @Test fun boundsUseAllWindowExtremesPlusThreeDb(){val p=CaptureRangeMeasurement(8000,1,32);p.add(pcm(4000,.1f));p.add(pcm(4000,.2f));val r=p.finish()!!;assertEquals(-23,r.lower);assertEquals(-10,r.upper)}
 @Test fun silenceAndTooShortIntervalsRefused(){val a=CaptureRangeMeasurement(8000,1,32);a.add(pcm(8000,0f));assertNull(a.finish());val b=CaptureRangeMeasurement(8000,1,32);b.add(pcm(7999,.1f));assertNull(b.finish())}
 @Test fun silenceWindowsRemainPartOfRangeRatherThanSpeechDetection(){val p=CaptureRangeMeasurement(8000,1,32);p.add(pcm(4000,0f)+pcm(4000,.1f));val r=p.finish()!!;assertEquals(-60,r.lower);assertEquals(-16,r.upper)}
 @Test fun fragmentedReadsAndPartialWindowMatch(){val data=pcm(8001,.1f);val a=CaptureRangeMeasurement(8000,1,32);a.add(data);val b=CaptureRangeMeasurement(8000,1,32);var at=0;while(at<data.size){val n=minOf(148,data.size-at);b.add(data.copyOfRange(at,at+n));at+=n};assertEquals(a.finish(),b.finish())}
}
