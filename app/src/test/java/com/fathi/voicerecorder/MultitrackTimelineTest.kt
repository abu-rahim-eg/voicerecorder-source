package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackTimelineTest {
 private fun project()=MultitrackProject("P",48000,listOf(MultitrackProject.Source("s","/original.wav",100,48000,1)),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("b","s",0,50,100),MultitrackProject.Clip("a","s",0,100,0),MultitrackProject.Clip("c","s",0,50,120)))))
 @Test fun timelineIsSortedAndIncludesExactOffsets(){val page=MultitrackTimeline.page(project(),0);assertTrue(page.rows[0].contains(", a."));assertTrue(page.rows[1].contains(", b."));assertTrue(page.rows[0].contains("offset 0 seconds and 0 milliseconds"));assertTrue(page.rows[2].contains("Overlaps earlier audio"))}
 @Test fun mutedTrackIsDescribedAsSilent(){val p=project();val q=p.copy(tracks=p.tracks.map{it.copy(muted=true)});assertTrue(MultitrackTimeline.page(q,0).rows.all{it.contains("Silent under current")})}
 @Test fun pageBoundariesDoNotSkipClips(){val p=project();val a=MultitrackTimeline.page(p,0,2);val b=MultitrackTimeline.page(p,1,2);assertEquals(2,a.rows.size);assertEquals(1,b.rows.size);assertEquals(2,b.pages);assertTrue(b.rows[0].startsWith("Clip 3 of 3"))}
 @Test fun emptyProjectHasOneReadablePage(){val p=MultitrackProject("Empty",48000,emptyList(),emptyList());val page=MultitrackTimeline.page(p,0);assertEquals(1,page.pages);assertTrue(page.rows.isEmpty())}
 @Test fun extremeFrameTimeDoesNotMultiplyOverflow(){assertEquals("${Long.MAX_VALUE/8000} seconds and ${(Long.MAX_VALUE%8000)*1000/8000} milliseconds",MultitrackTimeline.time(Long.MAX_VALUE,8000))}
 @Test fun overlapCannotExceedShorterClipDuration(){val p=project();val t=p.tracks.single();val q=p.copy(tracks=listOf(t.copy(clips=listOf(t.clips[1],t.clips[0].copy(position=10,frames=5)))));assertTrue(MultitrackTimeline.page(q,0).rows[1].contains("by 0 seconds and 0 milliseconds"))}
 @Test fun equalStartsAreExplicitOverlaps(){val p=project();val t=p.tracks.single();val q=p.copy(tracks=listOf(t.copy(clips=t.clips.take(2).map{it.copy(position=0)})));assertTrue(MultitrackTimeline.page(q,0).rows.all{it.contains("same start")})}
 @Test fun routeBypassIsDistinctFromAbsentEq(){val p=project();val q=p.copy(eq=MultitrackEq(clips=mapOf("a" to EqSnapshot(0f,true,emptyList())),master=EqSnapshot(0f,false,emptyList())));assertTrue(MultitrackTimeline.page(q,0).rows[0].contains("clip bypassed, track not assigned, master active"))}

 @Test fun sameStartOverlapStillReportsLeadingGap(){val p=project();val t=p.tracks.single();val q=p.copy(tracks=listOf(t.copy(clips=t.clips.take(2).map{it.copy(position=100)})));val rows=MultitrackTimeline.page(q,0).rows;assertTrue(rows.all{it.contains("same start") && it.contains("Gap before this clip on this track: 0 seconds and 2 milliseconds")} )}

}
