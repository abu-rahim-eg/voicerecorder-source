package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import com.fathi.voicerecorder.DuckingEngine.Params

class DuckingEngineTest {
 private fun trig(vararg runs:Pair<Int,Boolean>):DoubleArray=runs.flatMap{(w,on)->List(w){if(on)-20.0 else -100.0}}.toDoubleArray()
 @Test fun defaultsMatchTheDesign(){
  val p=Params();assertEquals(12.0,p.amountDb,0.0);assertEquals(-40.0,p.thresholdDb,0.0);assertEquals(150,p.attackMs);assertEquals(400,p.holdMs);assertEquals(700,p.releaseMs)
  assertEquals(50,p.lookAheadMs);assertEquals(120,p.ignoreShortMs);assertEquals(900,p.sentenceHoldMs);assertEquals(-40.0,p.musicFloorDb,0.0)
 }
 @Test fun rangesRefused(){
  for(bad in listOf({Params(amountDb=2.0)},{Params(amountDb=31.0)},{Params(attackMs=0)},{Params(thresholdDb=1.0)},{Params(ratio=1.0)}))assertTrue(runCatching{bad()}.isFailure)
 }
 @Test fun shortNoiseIsIgnoredLongSpeechDucks(){
  val t=trig(100 to false,5 to true,100 to false,100 to true,300 to false)
  val r=DuckingEngine.reduction(t,Params(sentenceHoldMs=0,holdMs=0))
  assertEquals(0.0,r.slice(100..110).max(),0.0001)
  assertEquals(12.0,r.slice(260..300).max(),0.0001)
 }
 @Test fun attackAndReleaseAreGradual(){
  val t=trig(100 to false,100 to true,300 to false);val p=Params(lookAheadMs=0,holdMs=0,sentenceHoldMs=0,ignoreShortMs=0)
  val r=DuckingEngine.reduction(t,p)
  assertTrue(r[100]>0 && r[100]<12.0);assertEquals(12.0,r[100+15],0.0001)
  assertTrue(r[200]>0);assertEquals(0.0,r[200+75],0.0001)
 }
 @Test fun lookAheadStartsEarly(){
  val t=trig(100 to false,100 to true,100 to false);val a=DuckingEngine.reduction(t,Params(lookAheadMs=0,ignoreShortMs=0));val b=DuckingEngine.reduction(t,Params(lookAheadMs=50,ignoreShortMs=0))
  assertEquals(0.0,a[99],0.0);assertTrue(b[99]>0.0)
 }
 @Test fun gapsShorterThanSentenceHoldAreBridged(){
  val t=trig(50 to false,100 to true,60 to false,100 to true,300 to false)
  val bridged=DuckingEngine.activity(t,Params(holdMs=0,sentenceHoldMs=900));assertTrue(bridged[180])
  val open=DuckingEngine.activity(t,Params(holdMs=0,sentenceHoldMs=0));assertFalse(open[180])
 }
 @Test fun musicFloorLimitsReduction(){
  val t=trig(10 to true,200 to true);val target=DoubleArray(t.size){-35.0}
  val r=DuckingEngine.reduction(t,Params(musicFloorDb=-40.0),target);assertEquals(5.0,r.max(),0.0001)
 }
 @Test fun gainAtAppliesCurveAndInterpolates(){
  val p=Params(curve=DuckingEngine.Curve.LINEAR);val red=doubleArrayOf(0.0,12.0,12.0)
  assertEquals(1.0,DuckingEngine.gainAt(red,0,48000,p),0.001)
  assertEquals(Math.pow(10.0,-12.0/20),DuckingEngine.gainAt(red,48000L*25/1000,48000,p),0.001)
  assertEquals(1.0,DuckingEngine.gainAt(DoubleArray(0),10,48000,p),0.0)
 }
 @Test fun levelsAndReportAndVoiceThreshold(){
  val s=FloatArray(48000*2){0.1f};val l=DuckingEngine.levels(s,2,48000);assertEquals(100,l.size);assertEquals(-20.0,l[0],0.1)
  assertEquals(-100.0.coerceAtLeast(-120.0),DuckingEngine.levels(FloatArray(960),2,48000)[0],20.0)
  assertEquals(-32.0,DuckingEngine.measureVoiceThreshold(l)!!,0.2);assertNull(DuckingEngine.measureVoiceThreshold(DoubleArray(5){-20.0}))
  assertTrue(DuckingEngine.report(DoubleArray(10),Params()).contains("never acted"))
  assertTrue(DuckingEngine.report(DoubleArray(100){if(it in 10..50)12.0 else 0.0},Params()).contains("1 times"))
 }
}

class DuckRulesTest {
 private val id=MultitrackProject.ContentIdentity(100,"a".repeat(64))
 private fun project():MultitrackProject{
  val voice=MultitrackProject.Source("v","/v.wav",48000*4,48000,1,id);val music=MultitrackProject.Source("m","/m.wav",48000*4,48000,1,id)
  return MultitrackProject("P",48000,listOf(voice,music),listOf(
   MultitrackProject.Track("tv","Voice",listOf(MultitrackProject.Clip("cv","v",0,48000,48000))),
   MultitrackProject.Track("tm","Music",listOf(MultitrackProject.Clip("cm","m",0,48000*4,0)))))
 }
 private fun mixAll(p:MultitrackProject,start:Int,n:Int,r:MultitrackMixer.Reader):FloatArray{val s=MultitrackMixer.Session(p,r);val out=ArrayList<Float>(n*2);var at=0;while(at<n){val c=minOf(8192,n-at);s.read(at.toLong(),c).forEach{out.add(it)};at+=c};return out.toFloatArray()}
 private val reader=MultitrackMixer.Reader{s,_,n->FloatArray(n){if(s.id=="v")0.3f else 0.1f}}
 @Test fun ducksTargetWhileTriggerSpeaksAndNotElse(){
  val p=TrackGroups.let{DuckRules.create(project(),"Duck",setOf("tv"),setOf("tm"),DuckingEngine.Params(lookAheadMs=0,holdMs=0,sentenceHoldMs=0,attackMs=20,releaseMs=20,curve=DuckingEngine.Curve.LINEAR),"r1")}
  val mix=mixAll(p,0,48000*4,reader)
  fun at(sec:Double)=mix[(sec*48000).toInt()*2]
  assertEquals(0.1f,at(0.3),0.001f)
  assertEquals(0.1f*Math.pow(10.0,-12.0/20).toFloat()+0.3f,at(1.5),0.01f)
  assertEquals(0.1f,at(3.5),0.001f)
 }
 @Test fun bypassedRuleDoesNothingAndPerTargetAmountWorks(){
  var p=DuckRules.create(project(),"Duck",setOf("tv"),setOf("tm"),DuckingEngine.Params(lookAheadMs=0,attackMs=20,releaseMs=20,curve=DuckingEngine.Curve.LINEAR),"r1")
  val off=mixAll(DuckRules.setEnabled(p,"r1",false),0,48000*4,reader);assertEquals(0.4f,off[(1.5*48000).toInt()*2],0.001f)
  p=DuckRules.setTargetAmount(p,"r1","tm",6.0);val six=mixAll(p,0,48000*4,reader)
  assertEquals(0.1f*Math.pow(10.0,-6.0/20).toFloat()+0.3f,six[(1.5*48000).toInt()*2],0.01f)
 }
 @Test fun validationAndLifecycle(){
  val p=project()
  assertTrue(runCatching{DuckRules.create(p,"x",setOf("tv"),emptySet(),DuckingEngine.Params(),"r")}.isFailure)
  assertTrue(runCatching{p.copy(duckRules=listOf(DuckRule("r","x",listOf("tv"),listOf(DuckTarget("tv"))))) }.isFailure)
  val q=DuckRules.create(p,"Duck",setOf("tv"),setOf("tm"),DuckingEngine.Params(),"r1")
  assertEquals(1,q.duckRules.size);assertTrue(q.removeTrack("tm").duckRules.isEmpty());assertTrue(DuckRules.delete(q,"r1").duckRules.isEmpty())
  assertEquals(DuckingEngine.Params(),DuckRules.reset(DuckRules.setParams(q,"r1",DuckingEngine.VIDEO),"r1").duckRules[0].params)
  assertTrue(DuckRules.describe(q).contains("lower Music by 12 decibels"))
 }
 @Test fun projectFileRoundTrip(){
  val q=DuckRules.create(project(),"Duck",setOf("tv"),setOf("tm"),DuckingEngine.GENTLE.copy(ratioMode=true,curve=DuckingEngine.Curve.EXPONENTIAL),"r1")
  val back=MultitrackProjectFile.decode(java.io.ByteArrayInputStream(MultitrackProjectFile.encode(q)));assertEquals(q.duckRules,back.duckRules)
  assertTrue(MultitrackProjectFile.decode(java.io.ByteArrayInputStream(MultitrackProjectFile.encode(project()))).duckRules.isEmpty())
 }
 @Test fun detectsVoiceByPauses(){
  val music=DoubleArray(100){-20.0};val voice=DoubleArray(100){if(it<40)-20.0 else -100.0}
  assertEquals("v",DuckRules.detectVoiceTrack(mapOf("m" to music,"v" to voice)));assertNull(DuckRules.detectVoiceTrack(mapOf("x" to DoubleArray(5){-100.0})))
 }

 private fun fastRule()=DuckRules.create(project(),"Duck",setOf("tv"),setOf("tm"),DuckingEngine.Params(lookAheadMs=0,attackMs=20,releaseMs=20,curve=DuckingEngine.Curve.LINEAR),"r1")
 @Test fun dryWetMixScalesTheDucking(){
  val p=fastRule();val at=(1.5*48000).toInt()*2
  val full=mixAll(p,0,48000*4,reader)[at]
  val dry=mixAll(DuckRules.setWet(p,"r1",0.0),0,48000*4,reader)[at];assertEquals(0.4f,dry,0.001f)
  val half=mixAll(DuckRules.setWet(p,"r1",50.0),0,48000*4,reader)[at];assertTrue(half>full && half<dry)
  assertTrue(runCatching{DuckRules.setWet(p,"r1",101.0)}.isFailure)
 }
 @Test fun manualPointsMakeAnEnvelopeAndValidate(){
  val pts=listOf(ManualPoint(1000,0.0),ManualPoint(2000,10.0))
  assertEquals(0.0,DuckingMix.manualAt(pts,50),1e-9);assertEquals(5.0,DuckingMix.manualAt(pts,150),0.1);assertEquals(0.0,DuckingMix.manualAt(pts,250),1e-9);assertEquals(0.0,DuckingMix.manualAt(emptyList(),3),0.0)
  var p=DuckRules.addManual(fastRule(),"r1",2000,10.0);p=DuckRules.addManual(p,"r1",1000,0.0);p=DuckRules.addManual(p,"r1",2000,8.0)
  assertEquals(listOf(ManualPoint(1000,0.0),ManualPoint(2000,8.0)),p.duckRules[0].manual);assertTrue(DuckRules.clearManual(p,"r1").duckRules[0].manual.isEmpty())
  assertTrue(runCatching{DuckRules.addManual(p,"r1",5,31.0)}.isFailure)
 }
 @Test fun ruleOrderCombineModeAndAutoFade(){
  var p=fastRule();p=DuckRules.create(p,"Second",setOf("tv"),setOf("tm"),DuckingEngine.GENTLE,"r2")
  assertEquals(listOf("r2","r1"),DuckRules.move(p,"r2",-1).duckRules.map{it.id});assertEquals(listOf("r1","r2"),DuckRules.move(p,"r1",-1).duckRules.map{it.id})
  val at=(1.5*48000).toInt()*2
  val mul=mixAll(p,0,48000*4,reader)[at];val deep=mixAll(DuckRules.setCombine(p,DuckCombine.DEEPEST),0,48000*4,reader)[at]
  assertTrue(deep>mul)
  val q=DuckRules.setAutoFade(fastRule(),500,500);assertEquals(0.0,DuckRules.autoFadeGain(q,0),1e-9);assertEquals(0.5,DuckRules.autoFadeGain(q,12000),1e-6);assertEquals(1.0,DuckRules.autoFadeGain(q,48000*2),1e-9)
  assertTrue(runCatching{DuckRules.setAutoFade(q,30001,0)}.isFailure)
  val fadedStart=mixAll(q,0,48000*4,reader);assertTrue(Math.abs(fadedStart[2*100])<0.05f)
 }
 @Test fun perTargetShapeVoiceBandAndFileRoundTrip(){
  var p=DuckRules.setTargetShape(fastRule(),"r1","tm",40,60,6.0,-30.0);p=DuckRules.setVoiceFocus(DuckRules.setBandLimited(DuckRules.setWet(p,"r1",70.0),"r1",true),"r1",true)
  p=DuckRules.setAutoFade(DuckRules.setCombine(DuckRules.addManual(p,"r1",500,6.0),DuckCombine.FIRST),300,400)
  val back=MultitrackProjectFile.decode(java.io.ByteArrayInputStream(MultitrackProjectFile.encode(p)));assertEquals(p,back)
  assertEquals(40,back.duckRules[0].targets[0].attackMs);assertNull(DuckRules.setTargetShape(p,"r1","tm",null,null,null,null).duckRules[0].targets[0].ratio)
  assertTrue(runCatching{DuckRules.setTargetShape(p,"r1","tm",0,null,null,null).let{it.validate()}}.isFailure)
  val vb=VoiceBand(48000);var low=0.0;var mid=0.0
  for(i in 0 until 48000){val t=i/48000.0;val a=vb.passD(Math.sin(2*Math.PI*30*t),0);val b=VoiceBand(48000).let{null as Double?}; if(i>24000)low=maxOf(low,Math.abs(a))}
  val vb2=VoiceBand(48000);for(i in 0 until 48000){val t=i/48000.0;val a=vb2.passD(Math.sin(2*Math.PI*1000*t),0);if(i>24000)mid=maxOf(mid,Math.abs(a))}
  assertTrue(low<0.05);assertTrue(mid>0.9)
 }
}
