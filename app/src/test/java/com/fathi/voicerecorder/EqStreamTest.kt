package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class EqStreamTest {
 private fun snapshot()=EqSnapshot(0f,false,listOf(EqBand(1,freqHz=1000f,q=2f,regionAudible=false)))
 @Test fun muteStreamKeepsExactTimelineAndTail(){val input=FloatArray(10001){sin(it*.2).toFloat()};val stream=EqStream(snapshot(),1,16000);var out=FloatArray(0);var at=0;while(at<input.size){val end=min(input.size,at+71);out+=stream.process(input.copyOfRange(at,end),EqAudition.INPUT);at=end};out+=stream.finish(EqAudition.INPUT);assertArrayEquals(input,out,0f);assertEquals(0,stream.finish().size)}
 @Test fun resultAndDifferenceUseSameDelayedDry(){val input=FloatArray(10001){sin(2*PI*1000*it/16000).toFloat()};fun render(mode:EqAudition):FloatArray{val s=EqStream(snapshot(),1,16000);return s.process(input,mode)+s.finish(mode)};val wet=render(EqAudition.RESULT);val diff=render(EqAudition.DIFFERENCE);assertEquals(input.size,wet.size);for(i in input.indices)assertEquals(input[i],wet[i]+diff[i],.000001f);assertTrue(wet.sliceArray(4096..8000).maxOf{abs(it)}<.001f)}
 @Test fun fullBypassSkipsMaskAndSnapshotDoesNotFollowMutations(){val snap=snapshot();val bypass=EqStream(snap.copy(bypass=true),1,16000);val input=floatArrayOf(.1f,-.2f);assertArrayEquals(input,bypass.process(input),0f);assertEquals(0,bypass.finish().size)}
}
