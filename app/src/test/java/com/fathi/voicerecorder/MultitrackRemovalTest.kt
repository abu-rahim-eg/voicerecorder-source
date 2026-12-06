package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackRemovalTest {
 private val neutral=EqSnapshot(0f,false,emptyList())
 private fun project()=MultitrackProject("P",48000,listOf(MultitrackProject.Source("s","/untouched.wav",100,48000,1)),listOf(
  MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,100,0))),
  MultitrackProject.Track("b","B",listOf(MultitrackProject.Clip("d","s",0,100,0)))),eq=MultitrackEq(mapOf("c" to neutral,"d" to neutral),mapOf("a" to neutral,"b" to neutral),neutral))
 @Test fun removesClipRouteButKeepsSharedSourceAndTracks(){val p=project();val q=p.removeClip("c");assertEquals(2,q.tracks.size);assertTrue(q.tracks[0].clips.isEmpty());assertEquals(p.sources,q.sources);assertEquals(setOf("d"),q.eq.clips.keys);assertEquals(p.eq.tracks,q.eq.tracks);assertEquals(1,p.tracks[0].clips.size)}
 @Test fun removesTrackAndItsRoutesButPreservesOtherTrack(){val p=project();val q=p.removeTrack("a");assertEquals(listOf(p.tracks[1]),q.tracks);assertEquals(p.sources,q.sources);assertEquals(setOf("b"),q.eq.tracks.keys);assertEquals(setOf("d"),q.eq.clips.keys);assertEquals(neutral,q.eq.master)}
 @Test fun lastRemovalPrunesOnlyReferencesAndPreservesMaster(){val q=project().removeTrack("a").removeTrack("b");assertTrue(q.sources.isEmpty());assertTrue(q.tracks.isEmpty());assertTrue(q.eq.clips.isEmpty());assertTrue(q.eq.tracks.isEmpty());assertEquals(neutral,q.eq.master);assertEquals(0L,q.durationFrames)}
 @Test fun unknownTargetsFailWithoutChangingDecisions(){val p=project();try{p.removeClip("missing");fail()}catch(_:IllegalArgumentException){};try{p.removeTrack("missing");fail()}catch(_:IllegalArgumentException){};assertEquals(2,p.tracks.size);assertEquals(1,p.sources.size)}
}
