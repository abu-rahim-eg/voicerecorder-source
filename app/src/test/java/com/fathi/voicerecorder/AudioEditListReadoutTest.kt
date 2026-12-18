package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class AudioEditListReadoutTest {
 @Test fun reorderedSourceOffsetsHaveIndependentArrangementPositions(){
  val rows=AudioEditListReadout.rows(AudioEditList(1000,listOf(AudioEditList.Segment(800,100),AudioEditList.Segment(20,200))))
  assertEquals(AudioEditListReadout.Row(0,800,900,0,100,100),rows[0]);assertEquals(AudioEditListReadout.Row(1,20,220,100,300,200),rows[1])
 }
 @Test fun exactFramesRemainAlongsideTheSpokenForm(){val text=AudioEditListReadout.rows(AudioEditList.whole(44101))[0].describe(44100);assertTrue(text,text.contains("Duration 1 second, 44101 samples"));assertTrue(text,text.contains("sample 44101"));assertFalse(text,text.contains("1.000023"))}
 @Test fun readoutDoesNotOverflowLargeValidFrameCounts(){val row=AudioEditListReadout.rows(AudioEditList.whole(Long.MAX_VALUE))[0];assertTrue(row.describe(8000).contains("9223372036854775807 samples"))}
 @Test fun duplicateAndMoveReadoutFollowsOutputTimeline(){val plan=AudioEditList.whole(100).split(0,40).duplicate(0).move(2,-1);val rows=AudioEditListReadout.rows(plan);assertEquals(listOf(0L,40L,100L),rows.map{it.outputStart});assertEquals(listOf(40L,100L,140L),rows.map{it.outputEnd});assertEquals(140L,plan.frames)}
 @Test(expected=IllegalArgumentException::class) fun invalidDisplayRateRefused(){AudioEditListReadout.rows(AudioEditList.whole(1))[0].describe(0)}
}
