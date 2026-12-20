package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class DuckHelpTest {
 @Test fun strengthPercentAndSteps(){
  assertEquals(12.0,DuckHelp.strengthDb("medium"),0.0);assertEquals(18.0,DuckHelp.strengthDb("strong"),0.0)
  assertTrue(runCatching{DuckHelp.strengthDb("huge")}.isFailure)
  assertEquals(14.0,DuckHelp.percentToDb(20.0),0.1);assertEquals(3.0,DuckHelp.percentToDb(90.0),0.0);assertEquals(30.0,DuckHelp.percentToDb(0.1),0.0)
  assertTrue(runCatching{DuckHelp.percentToDb(0.0)}.isFailure);assertTrue(runCatching{DuckHelp.percentToDb(100.0)}.isFailure)
  assertEquals("13.0",DuckHelp.step("amount","12",1));assertEquals("30.0",DuckHelp.step("amount","30",1));assertEquals("160",DuckHelp.step("attack","150",1));assertEquals("1",DuckHelp.step("attack","1",-1))
  assertEquals("4.5",DuckHelp.step("ratio","4",1));assertEquals("-41.0",DuckHelp.step("threshold","-40",-1))
 }
 @Test fun placesAndAuto(){
  val r=DoubleArray(1000){if(it in 100..299 || it in 500..549)10.0 else 0.0}
  val p=DuckHelp.places(r,10)
  assertEquals(2,p.size);assertEquals(1.0,p[0].first,1e-9);assertEquals(2.0,p[0].second,1e-9);assertEquals(5.0,p[1].first,1e-9)
  assertTrue(DuckHelp.placesText(r,10).contains("at 0:01 for 2 seconds"))
  assertTrue(DuckHelp.placesText(DoubleArray(10),10).contains("never"));assertEquals(1.0,DuckHelp.firstSpeech(r,10)!!,1e-9);assertNull(DuckHelp.firstSpeech(DoubleArray(5),10))
  val a=DuckHelp.auto(-38.0,DuckingEngine.Params());assertEquals(-38.0,a.thresholdDb,0.0);assertEquals(14.0,a.amountDb,0.0);assertEquals(4.0,a.ratio,0.0)
 }
 @Test fun presetsRoundTripAndFiles(){
  val p=DuckingEngine.Params(amountDb=15.0,thresholdDb=-35.0,attackMs=100,holdMs=300,releaseMs=900,sentenceHoldMs=1200,ratioMode=true,ratio=6.0,curve=DuckingEngine.Curve.LINEAR)
  assertEquals(p,DuckHelp.decode(DuckHelp.encode(p)));assertEquals(DuckingEngine.Params(),DuckHelp.decode(""))
  val dir=java.nio.file.Files.createTempDirectory("duck").toFile()
  try{
   DuckHelp.save(dir,"My podcast",p);DuckHelp.save(dir,"a/b:c",DuckingEngine.Params())
   assertEquals(listOf("My podcast","a_b_c"),DuckHelp.list(dir));assertEquals(p,DuckHelp.load(dir,"My podcast"))
   assertTrue(java.io.File(dir,"Filter/My podcast.duck.txt").isFile)
   assertTrue(DuckHelp.delete(dir,"a/b:c"));assertTrue(runCatching{DuckHelp.load(dir,"nope")}.isFailure);assertTrue(runCatching{DuckHelp.safeName("  ")}.isFailure)
  }finally{dir.deleteRecursively()}
 }

 @Test fun aFieldValueIsSaidInWordsWhileTheFieldKeepsItsNumber(){
  assertEquals("11 decibels",DuckHelp.spokenField("amount","11.0"))
  assertEquals("minus 41 decibels",DuckHelp.spokenField("threshold","-41.0"))
  assertEquals("minus 3 and a half decibels",DuckHelp.spokenField("floor","-3.5"))
  assertEquals("1 hundredth",DuckHelp.spokenField("attack","10"))
  assertEquals("40 hundredths",DuckHelp.spokenField("hold","400"))
  assertEquals("4 and a half to 1",DuckHelp.spokenField("ratio","4.5"))
  assertEquals("not a number",DuckHelp.spokenField("amount",""))
 }
}
