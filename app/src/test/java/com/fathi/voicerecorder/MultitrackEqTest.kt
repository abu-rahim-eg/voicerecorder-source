package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class MultitrackEqTest {
 private val source=MultitrackProject.Source("s","/voice.wav",5000,48000,1,MultitrackProject.ContentIdentity(20044,"a".repeat(64)))
 private fun project()=MultitrackProject("Session",48000,listOf(source),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("c","s",0,5000,0)))))
 private fun gain(db:Float)=EqSnapshot.capture(EqEngine().apply{outputGainDb=db})
 @Test fun clipThenTrackThenMasterEqHaveSeparateStateAndGain() {
  val session=MultitrackMixer.Session(project(),MultitrackMixer.Reader{_,_,n->FloatArray(n){.5f}},MultitrackEq(mapOf("c" to gain(-6.0206f)),mapOf("t" to gain(-6.0206f)),gain(-6.0206f)))
  assertTrue(session.read(0,100).all{abs(it-.0625f)<1e-6f})
 }
 @Test fun statefulFilterIsInvariantAcrossBlockBoundariesAndRejectsSeek() {
  val eq=EqSnapshot(0f,false,listOf(EqBand(1,freqHz=500f,q=.7071f,type=FilterType.HIGH_PASS)))
  val reader=MultitrackMixer.Reader{_,start,n->FloatArray(n){(.3*sin(2*PI*100*(start+it)/48000)).toFloat()}}
  val plan=MultitrackEq(clips=mapOf("c" to eq),tracks=mapOf("t" to eq),master=eq)
  val whole=MultitrackMixer.Session(project(),reader,plan).read(0,5000)
  val split=MultitrackMixer.Session(project(),reader,plan)
  assertArrayEquals(whole,split.read(0,123)+split.read(123,2048)+split.read(2171,2829),0f)
  try{split.read(0,1);fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun unknownTargetAndLatencyRegionMuteAreRefusedWithoutHiddenBypass() {
  val p=project();val reader=MultitrackMixer.Reader{_,_,n->FloatArray(n)}
  try{MultitrackMixer.Session(p,reader,MultitrackEq(clips=mapOf("missing" to gain(0f))));fail()}catch(_:IllegalArgumentException){}
  val mask=EqSnapshot(0f,false,listOf(EqBand(1,regionAudible=false)))
  try{MultitrackMixer.Session(p,reader,MultitrackEq(master=mask));fail()}catch(_:IllegalArgumentException){}
 }
}
