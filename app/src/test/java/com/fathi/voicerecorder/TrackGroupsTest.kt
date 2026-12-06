package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TrackGroupsTest {
 private fun project():MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",1000,48000,1)
  fun t(id:String)=MultitrackProject.Track(id,"Track "+id,listOf(MultitrackProject.Clip("c"+id,"s",0,100,0)))
  return MultitrackProject("P",48000,listOf(src),listOf(t("a"),t("b"),t("c")))
 }
 @Test fun createKeepsTrackOrderAndValidates(){
  val p=TrackGroups.create(project(),"Voices",setOf("c","a"),"g1");assertEquals(listOf("a","c"),p.groups.single().trackIds)
  assertTrue(runCatching{TrackGroups.create(p,"voices",setOf("b"),"g2")}.isFailure)
  assertTrue(runCatching{TrackGroups.create(project(),"X",emptySet(),"g3")}.isFailure)
  assertEquals(setOf("a","c"),TrackGroups.select(p,"g1").tracks)
 }
 @Test fun groupMuteSoloGain(){
  var p=TrackGroups.create(project(),"G",setOf("a","b"),"g");p=TrackGroups.setMute(p,"g",true)
  assertEquals(listOf(true,true,false),p.tracks.map{it.muted});p=TrackGroups.setSolo(p,"g",true);assertEquals(listOf(true,true,false),p.tracks.map{it.solo})
  p=TrackGroups.nudgeGain(p,"g",-3.0);assertEquals(listOf(-3.0,-3.0,0.0),p.tracks.map{it.gainDb})
  p=TrackGroups.nudgeGain(p,"g",30.0);assertEquals(27.0,p.tracks[0].gainDb,0.0001)
  p=TrackGroups.nudgeGain(p,"g",60.0);assertEquals(30.0,p.tracks[0].gainDb,0.0001)
  assertTrue(runCatching{TrackGroups.nudgeGain(p,"g",61.0)}.isFailure)
 }
 @Test fun membershipRenameDelete(){
  var p=TrackGroups.create(project(),"G",setOf("a"),"g");p=TrackGroups.addTracks(p,"g",setOf("c"));assertEquals(listOf("a","c"),p.groups[0].trackIds)
  p=TrackGroups.rename(p,"g","Band");assertEquals("Band",p.groups[0].name)
  p=TrackGroups.removeTracks(p,"g",setOf("a"));assertEquals(listOf("c"),p.groups[0].trackIds)
  assertTrue(TrackGroups.removeTracks(p,"g",setOf("c")).groups.isEmpty())
  assertTrue(TrackGroups.delete(p,"g").groups.isEmpty());assertTrue(runCatching{TrackGroups.delete(p,"zzz")}.isFailure)
 }
 @Test fun removingATrackShrinksGroups(){
  var p=TrackGroups.create(project(),"G",setOf("a","b"),"g");p=TrackGroups.create(p,"H",setOf("b"),"h")
  val q=p.removeTrack("b");assertEquals(1,q.groups.size);assertEquals(listOf("a"),q.groups[0].trackIds)
 }
 @Test fun projectFileRoundTripKeepsGroups(){
  val p=TrackGroups.create(project(),"Voices",setOf("a","c"),"g1")
  val back=MultitrackProjectFile.decode(java.io.ByteArrayInputStream(MultitrackProjectFile.encode(p)))
  assertEquals(p.groups,back.groups)
  assertTrue(MultitrackProjectFile.decode(java.io.ByteArrayInputStream(MultitrackProjectFile.encode(project()))).groups.isEmpty())
 }
 @Test fun invalidGroupsRefused(){
  val p=project()
  assertTrue(runCatching{p.copy(groups=listOf(TrackGroup("g","G",listOf("zz"))))}.isFailure)
  assertTrue(runCatching{p.copy(groups=listOf(TrackGroup("g","G",listOf("a","a"))))}.isFailure)
 }
}
