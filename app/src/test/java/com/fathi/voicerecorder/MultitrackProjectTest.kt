package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackProjectTest {
 private fun project()=MultitrackProject("Session",48000,listOf(MultitrackProject.Source("s","/recordings/تسجيل.wav",1000,48000,1)),listOf(
  MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("c","s",100,600,50))),MultitrackProject.Track("b","Second",emptyList())))
 private fun rejected(action:()->Unit) {try {action();fail()}catch(_:IllegalArgumentException){}}
 @Test fun splitIsContiguousAndPreservesOriginalDecisions() {
  val p=project();val q=p.split("c",200,"right");val clips=q.tracks.first().clips
  assertEquals(listOf(100L,300L),clips.map{it.sourceStart});assertEquals(listOf(200L,400L),clips.map{it.frames});assertEquals(listOf(50L,250L),clips.map{it.position})
  assertEquals(650L,q.durationFrames);assertEquals(1,p.tracks.first().clips.size);assertEquals(p.sources,q.sources)
 }
 @Test fun trimMoveAndTransferAreNonDestructiveDecisions() {
  val p=project();val q=p.trim("c",100,500).move("c",0).transfer("c","b",1000)
  assertTrue(q.tracks.first().clips.isEmpty());val c=q.tracks[1].clips.single()
  assertEquals(200L,c.sourceStart);assertEquals(400L,c.frames);assertEquals(1400L,q.durationFrames);assertEquals(p.sources,q.sources);assertEquals(50L,p.tracks[0].clips[0].position)
 }
 @Test fun invalidRangesDuplicateIdsAndOverflowAreRejected() {
  val p=project();rejected{p.split("c",0,"right")};rejected{p.split("c",600,"right")};rejected{p.split("c",100,"c")}
  rejected{p.trim("c",-1,100)};rejected{p.trim("c",0,601)};rejected{p.move("c",Long.MAX_VALUE)};rejected{p.move("missing",0)};rejected{p.transfer("c","missing",0)}
 }
 @Test fun explicitReferencesFormatsAndSourcesFailClosed() {
  val p=project();val s=p.sources.single()
  rejected{p.copy(sources=listOf(s.copy(reference="https://example.invalid/audio")))};rejected{p.copy(sources=listOf(s.copy(rate=16000)))}
  rejected{p.copy(sources=emptyList())};rejected{p.copy(sources=listOf(s,s))};rejected{p.copy(tracks=listOf(p.tracks[0],p.tracks[0]))};rejected{p.copy(masterGainDb=Double.NaN)}
 }
 @Test fun muteAndSoloDoNotAlterTimelineOrSources() {
  val p=project();assertEquals(setOf("a","b"),p.audibleTrackIds())
  val q=p.copy(tracks=p.tracks.map{if(it.id=="b")it.copy(solo=true)else it})
  assertEquals(setOf("b"),q.audibleTrackIds());assertEquals(emptySet<String>(),q.copy(tracks=q.tracks.map{if(it.id=="b")it.copy(muted=true)else it}).audibleTrackIds())
  assertEquals(p.durationFrames,q.durationFrames);assertEquals(p.sources,q.sources)
 }
}
