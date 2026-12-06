package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TrackSendsTest {
 private fun project(n:Int=3):MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",1000,48000,1,MultitrackProject.ContentIdentity(1000,"a".repeat(64)))
  fun t(id:String)=MultitrackProject.Track(id,"Track "+id,listOf(MultitrackProject.Clip("c"+id,"s",0,100,0)))
  return MultitrackProject("P",48000,listOf(src),(1..n).map{t("t$it")})
 }
 private val flat=MultitrackMixer.Reader{_,_,count->FloatArray(count){0.5f}}
 private fun mix(p:MultitrackProject)=MultitrackMixer.block(p,0,10,flat)[0].toDouble()
 @Test fun sendKeepsMasterAndAddsBus(){
  val base=mix(project())
  val p=TrackSends.addSend(project(),"t1","t3",-6.0)
  assertEquals(base+0.5*TrackSends.dbToGain(-6.0),mix(p),1e-6)
 }
 @Test fun sendWithoutMasterMovesSignal(){
  val p=TrackSends.setToMaster(TrackSends.addSend(project(),"t1","t3",0.0),"t1",false)
  assertEquals(mix(project()),mix(p),1e-6)
  val bus=p.copy(tracks=p.tracks.map{if(it.id=="t3")it.copy(gainDb=-6.0) else it})
  assertEquals(0.5+1.0*TrackSends.dbToGain(-6.0),mix(bus),1e-6)
 }
 @Test fun busGainAppliesToSendsAndMutedSenderDoesNotSend(){
  var p=TrackSends.addSend(project(),"t1","t3",0.0)
  p=p.copy(tracks=p.tracks.map{if(it.id=="t3")it.copy(gainDb=-120.0) else it})
  assertEquals(1.0,mix(p),1e-4)
  p=TrackSends.setToMaster(p.copy(tracks=p.tracks.map{if(it.id=="t1")it.copy(muted=true) else it}),"t1",true)
  assertEquals(0.5,mix(p),1e-4)
 }
 @Test fun noBusToBusAndNoSelfAndNoDuplicates(){
  val p=TrackSends.addSend(project(4),"t1","t3")
  assertTrue(runCatching{TrackSends.addSend(p,"t3","t4")}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t2","t1")}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t2","t3")}.isSuccess)
  assertTrue(runCatching{TrackSends.addSend(p,"t4","t3")}.isSuccess)
  assertTrue(runCatching{TrackSends.addSend(p,"t1","t3")}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t1","t1")}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t1","t2",13.0)}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t1","t2",-61.0)}.isFailure)
 }
 @Test fun sixteenBusesMax(){
  var p=project(18)
  for(i in 1..16)p=TrackSends.addSend(p,"t17","t$i")
  assertEquals(16,TrackSends.busIds(p).size)
  assertTrue(runCatching{TrackSends.addSend(p,"t18","t17")}.isFailure)
  assertTrue(runCatching{TrackSends.addSend(p,"t1","t2")}.isFailure)
 }
 @Test fun removeTrackDropsSendsAndFileRoundTrips(){
  var p=TrackSends.addSend(TrackSends.addSend(project(),"t1","t3",-3.0),"t2","t3",2.5)
  p=TrackSends.setToMaster(p,"t2",false)
  assertEquals(p,MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream()))
  assertTrue(p.removeTrack("t3").tracks.all{it.sends.isEmpty()})
  assertTrue(TrackSends.summary(p).contains("1 of 16"))
  assertTrue(TrackSends.describe(p,"t3").contains("fed by"))
  assertEquals(listOf("t1","t2","t3"),TrackSends.processingOrder(p).map{it.id})
  val q=TrackSends.addSend(project(),"t3","t1");assertEquals(listOf("t2","t3","t1"),TrackSends.processingOrder(q).map{it.id})
 }
 @Test fun soloedSenderStillFeedsItsBus(){
  var p=TrackSends.addSend(project(),"t1","t3")
  p=p.copy(tracks=p.tracks.map{if(it.id=="t1")it.copy(solo=true) else it})
  assertTrue("t3" in TrackSends.audibleWithBuses(p));assertEquals(1.5,mix(p),1e-6)
 }
 @Test fun destinationListShowsOnlyValidTracks(){
  val p=TrackSends.addSend(project(4),"t1","t3")
  assertEquals(listOf("t3"),TrackSends.validDestinations(p,"t2").map{it.id}.filter{it=="t3"})
  assertEquals(listOf("t2","t3","t4"),TrackSends.validDestinations(project(4),"t1").map{it.id})
  assertEquals(listOf("t2","t4"),TrackSends.validDestinations(p,"t1").map{it.id}.filter{it!="t3"}.filter{it!="t1"})
  assertTrue(TrackSends.validDestinations(p,"t3").isEmpty());assertTrue(TrackSends.whyNoDestinations(p,"t3").contains("bus"))
  assertFalse("t1" in TrackSends.validDestinations(p,"t2").map{it.id})
  var q=project(18);for(i in 1..16)q=TrackSends.addSend(q,"t17","t$i")
  assertEquals(emptyList<String>(),TrackSends.validDestinations(q,"t18").map{it.id}.filter{it=="t17" || it=="t18"})
  assertEquals(16,TrackSends.validDestinations(q,"t18").size)
 }
}
