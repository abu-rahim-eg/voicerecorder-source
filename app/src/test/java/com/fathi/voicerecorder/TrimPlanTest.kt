package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class TrimPlanTest {
 private fun p(total:Long=48000*60L,rate:Int=48000)=TrimPlan(total,rate)
 @Test fun untouchedShowsFullFile(){val t=p();assertEquals("00.00,00,00",t.startText);assertEquals("00.01,00,00",t.endText);assertEquals(0L,t.cutStartMs);assertEquals(0L,t.cutEndMs);assertTrue(t.isUntouched);assertNull(t.loopRange())}
 @Test fun plusCutsMoreMinusGivesBackBothSides(){var t=p().moveStart(250);assertEquals(250L,t.cutStartMs);assertEquals("00.00,00,25",t.startText);t=t.moveStart(-100);assertEquals(150L,t.cutStartMs);t=t.moveEnd(500);assertEquals(500L,t.cutEndMs);assertEquals("00.00,59,50",t.endText);t=t.moveEnd(-200);assertEquals(300L,t.cutEndMs)}
 @Test fun cannotGiveBackMoreThanOriginal(){val t=p().moveStart(-5000);assertEquals(0L,t.startFrame);val e=p().moveEnd(-5000);assertEquals(e.totalFrames,e.endFrame)}
 @Test fun keptPartStaysAtLeast100ms(){val t=p().withStart(48000L*60).withEnd(0);assertTrue(t.keptMs>=100);val u=p().moveStart(10_000_000);assertEquals(100L,u.keptMs)}
 @Test fun typedTextSetsStartAndEndAndTracksLast(){var t=p().setStartText("0:00:01.25")!!;assertEquals(1250L,t.cutStartMs);assertEquals(TrimPlan.Side.START,t.last);t=t.setEndText("0:00:58.00")!!;assertEquals(2000L,t.cutEndMs);assertEquals(TrimPlan.Side.END,t.last);assertEquals(56750L,t.keptMs)}
 @Test fun typedFormats(){val r=48000;assertEquals(48000L*75,TrimPlan.parseTime("1:15",r));assertEquals(48000L*3725,TrimPlan.parseTime("1:02:05",r));assertEquals(60000L,TrimPlan.parseTime("1.25",r));assertEquals(72L*1000/60*0+TrimPlan.parseTime("0:00:01.25",r)!!,60000L);assertNull(TrimPlan.parseTime("0:00:01.250",r));assertEquals(1000L*48,TrimPlan.parseTime("1",r))}
 @Test fun badTextIsRefused(){for(s in listOf("","abc","-1","1:75:00","::","1..2","1.2345","0:0:x","1:2:3:4:5"))assertNull(s,TrimPlan.parseTime(s,48000));assertEquals(48000L*3723+48000L*4/100,TrimPlan.parseTime("1:2:3:4",48000))}
 @Test fun aSecondsPlaceOverFiftyNineIsRefusedNotCarried(){for(s in listOf("1:75","0:00:75","0:59:60","00.00,75,00"))assertNull(s,TrimPlan.parseTime(s,48000));assertEquals(48000L*75,TrimPlan.parseTime("1:15",48000))}
 @Test fun theWrittenFormRoundTrips(){val r=48000;for(ms in listOf(0L,10L,1230L,5550L,59999L,3723450L)){val f=(ms*r+500)/1000;val text=TrimPlan.format(f,r);val back=TrimPlan.parseTime(text,r);assertNotNull(text,back);assertTrue(text+" -> "+back,(back!!-f).let{if(it<0)-it else it}<=r/100)}}
 @Test fun outsideTextSnapsToAllowedValue(){val t=p().setStartText("5:00:00")!!;assertEquals(100L,t.keptMs);val e=p().setEndText("9:00:00")!!;assertEquals(e.totalFrames,e.endFrame)}
 @Test fun msFieldsAndBoxesAgreeNoDrift(){val r=44100;val t=TrimPlan(44100L*37,r).setCutStartMs(1230).setCutEndMs(770);assertEquals(1230L,t.cutStartMs);assertEquals(770L,t.cutEndMs);assertEquals("00.00,01,23",t.startText);val again=t.setStartText(t.startText)!!;assertEquals(t.startFrame,again.startFrame);val e2=t.setEndText(t.endText)!!;assertEquals(t.endFrame,e2.endFrame);val moved=t.setEndText("0:00:36.40")!!;assertTrue(moved.endFrame!=t.endFrame);assertEquals(t.startFrame,moved.startFrame)}
 @Test fun loopIsThreeSecondsAroundLastEditedEdge(){val t=p().moveStart(10000);val l=t.loopRange()!!;assertEquals(48000L*10-72000,l.first);assertEquals(48000L*10+72000-1,l.last);val e=t.moveEnd(10000).loopRange()!!;assertEquals(48000L*50-72000,e.first)}
 @Test fun loopClipsAtFileEdges(){val t=p().moveStart(200);val l=t.loopRange()!!;assertEquals(0L,l.first);val e=p().moveEnd(200).loopRange()!!;assertEquals(p().totalFrames-1,e.last)}
 @Test fun keptAndDeletedRangesPartitionTheFile(){val t=p().moveStart(1000).moveEnd(2000);assertEquals(t.totalFrames,t.deletedStart.count().toLong()+t.keptRange.count()+t.deletedEnd.count())}
 @Test fun resetReturnsToOriginal(){assertTrue(p().moveStart(500).moveEnd(500).reset().isUntouched)}
 @Test fun shortFileKeepsWholeFileAsMinimum(){val t=TrimPlan(1000,48000);assertEquals(1000L,t.keptFrames);assertEquals(0L,t.moveStart(500).startFrame)}
}
