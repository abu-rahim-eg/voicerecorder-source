package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class EqRegionMaskTest {
 @Test fun unityKeepsLengthStereoAndTail(){for(n in listOf(1,2047,2048,4097,10000)){val input=FloatArray(n*2){sin(it*.13).toFloat()};val m=EqRegionMask(2,DoubleArray(4096){1.0});val out=m.process(input)+m.finish();assertEquals(input.size,out.size);assertArrayEquals(input,out,.000001f);assertEquals(0,m.finish().size)}}
 @Test fun muteAndGainAreSeparateAndRegionHasZeroBins(){val b=EqBand(1,freqHz=1000f,q=2f,enabled=false,regionAudible=false);val g=EqRegionMask.gains(listOf(b),16000);assertEquals(0.0,g[256],0.0);assertEquals(1.0,g[1024],0.0);b.gainDb=20f;assertArrayEquals(g,EqRegionMask.gains(listOf(b),16000),0.0)}
 @Test fun toneInsideRegionIsSuppressedWithoutRemovingTime(){val input=FloatArray(32000){sin(2*PI*1000*it/16000).toFloat()};val m=EqRegionMask(1,EqRegionMask.gains(listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)),16000));val out=m.process(input)+m.finish();assertEquals(input.size,out.size);assertTrue(out.sliceArray(4096 until 28000).maxOf{abs(it)}<.001f)}
 @Test fun fragmentsMatchAndImpossibleNarrowRegionRefused(){val input=FloatArray(10001){sin(it*.3).toFloat()};val gains=EqRegionMask.gains(listOf(EqBand(1,freqHz=1000f,regionAudible=false)),16000);val a=EqRegionMask(1,gains);val expected=a.process(input)+a.finish();val b=EqRegionMask(1,gains);var out=FloatArray(0);var at=0;while(at<input.size){val n=min(37,input.size-at);out+=b.process(input.copyOfRange(at,at+n));at+=n};out+=b.finish();assertArrayEquals(expected,out,0f);try{EqRegionMask.gains(listOf(EqBand(1,freqHz=20f,q=10f,regionAudible=false)),192000);fail()}catch(_:IllegalArgumentException){}}
 @Test fun snapshotRetainsMuteAndOldRowsRemainAudible(){val e=EqEngine();e.bands[0].regionAudible=false;val saved=EqSnapshot.capture(e).encode();assertFalse(EqSnapshot.decode(saved).bands[0].regionAudible);val legacy="meta,0.0,false;1,1000.0,0.0,2.0,BELL,true,false,12";assertTrue(EqSnapshot.decode(legacy).bands[0].regionAudible)}
 @Test fun realtimeRefusesMuteRatherThanIgnoringIt(){val e=EqEngine();e.bands[0].regionAudible=false;try{EqChain(e).prepare(1,16000);fail()}catch(_:IllegalArgumentException){};e.bypass=true;EqChain(e).prepare(1,16000)}
}
