package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class PauseSplitTest {
 /** Each pair is (milliseconds, loud). */
 private fun levels(vararg parts:Pair<Int,Boolean>):DoubleArray{
  val l=ArrayList<Double>();for((ms,loud) in parts)repeat(ms/10){l.add(if(loud)-20.0 else -80.0)};return l.toDoubleArray()
 }
 private val keep=PauseSplit.Params()
 private val remove=PauseSplit.Params(keepPauses=false)
 @Test fun keepModeCutsInTheMiddleOfEachLongPause(){
  val segs=PauseSplit.plan(levels(1000 to true,1000 to false,1000 to true,1200 to false,1000 to true),keep)
  assertEquals(3,PauseSplit.pieces(segs));assertEquals(0,PauseSplit.pauseCount(segs))
  assertEquals(listOf(0L,1500L,3600L),segs.map{it.startMs});assertEquals(5200L,segs.last().endMs)
 }
 @Test fun shortPausesDoNotCut(){
  val segs=PauseSplit.plan(levels(1000 to true,500 to false,1000 to true),keep)
  assertEquals(1,PauseSplit.pieces(segs))
 }
 @Test fun pausesAtTheEdgesDoNotMakeCutsInKeepMode(){
  val segs=PauseSplit.plan(levels(1000 to false,1000 to true,1000 to false),keep)
  assertEquals(1,PauseSplit.pieces(segs));assertEquals(3000L,segs[0].endMs)
 }
 @Test fun removeModeKeepsPaddingAndMarksThePause(){
  val segs=PauseSplit.plan(levels(1000 to true,1000 to false,1000 to true),remove)
  assertEquals(listOf(false,true,false),segs.map{it.pause})
  assertEquals(0L,segs[0].startMs);assertEquals(1100L,segs[0].endMs);assertEquals(1100L,segs[1].startMs);assertEquals(1900L,segs[1].endMs);assertEquals(3000L,segs[2].endMs)
  assertEquals(1,PauseSplit.pauseCount(segs))
 }
 @Test fun removeModeTrimsLeadingAndTrailingSilence(){
  val segs=PauseSplit.plan(levels(1000 to false,1000 to true,1000 to false),remove)
  assertEquals(listOf(true,false,true),segs.map{it.pause});assertEquals(900L,segs[0].endMs);assertEquals(2100L,segs[1].endMs)
 }
 @Test fun shortPiecesAreJoinedToTheShorterNeighbour(){
  val segs=PauseSplit.plan(levels(2000 to true,1000 to false,300 to true,1000 to false,1000 to true),keep.copy(minPieceMs=1400))
  assertEquals(2,PauseSplit.pieces(segs))
  val whole=PauseSplit.plan(levels(300 to true,1000 to false,300 to true),keep.copy(minPieceMs=1000))
  assertEquals(1,PauseSplit.pieces(whole))
 }
 @Test fun thresholdDecidesWhatIsQuiet(){
  val l=DoubleArray(300){-50.0}
  assertEquals(0,PauseSplit.pauseCount(PauseSplit.plan(l,remove.copy(thresholdDb=-60.0))))
  assertEquals(1,PauseSplit.pauseCount(PauseSplit.plan(l,remove.copy(thresholdDb=-40.0))))
 }
 @Test fun parametersAreChecked(){
  for(bad in listOf(keep.copy(pauseMs=10),keep.copy(thresholdDb=0.0),keep.copy(minPieceMs=1),keep.copy(paddingMs=-1)))assertTrue(runCatching{PauseSplit.plan(DoubleArray(10),bad)}.isFailure)
 }
 private fun f(ms:Long)=ms*8
 private fun project(fade:Long=0):MultitrackProject{
  val src=MultitrackProject.Source("s","content://x",f(100000),8000,2)
  val a=MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("a1","s",f(100),f(3000),f(500),fadeInFrames=fade)))
  return MultitrackProject("p",8000,listOf(src),listOf(a))
 }
 private var n=0
 private fun id()="n"+(n++)
 @Test fun applyKeepSplitsIntoContiguousPieces(){
  val segs=PauseSplit.plan(levels(1000 to true,1000 to false,1000 to true),keep)
  val r=PauseSplit.apply(project(),"a1",segs,{id()})
  val c=r.project.tracks[0].clips;assertEquals(2,c.size);assertEquals(r.pieceIds,c.map{it.id})
  assertEquals(f(500),c[0].position);assertEquals(f(1500),c[0].frames);assertEquals(c[0].position+c[0].frames,c[1].position);assertEquals(f(3000),c.sumOf{it.frames})
  assertEquals(f(100)+f(1500),c[1].sourceStart)
 }
 @Test fun applyRemoveDropsThePauseClip(){
  val segs=PauseSplit.plan(levels(1000 to true,1000 to false,1000 to true),remove)
  val r=PauseSplit.apply(project(),"a1",segs,{id()})
  val c=r.project.tracks[0].clips;assertEquals(2,c.size);assertEquals(1,r.removedPauses)
  assertEquals(f(1100),c[0].frames);assertEquals(f(500)+f(1900),c[1].position);assertEquals(f(1100),c[1].frames)
 }
 @Test fun applyRefusesFadesAndEmptyPlans(){
  val segs=PauseSplit.plan(levels(1000 to true,1000 to false,1000 to true),keep)
  assertTrue(runCatching{PauseSplit.apply(project(fade=f(10)),"a1",segs,{id()})}.isFailure)
  assertTrue(runCatching{PauseSplit.apply(project(),"a1",emptyList(),{id()})}.isFailure)
 }
 @Test fun namesUsePatternNumberingAndStaySafe(){
  val nm=PieceNames.Naming("Interview")
  assertEquals("Interview-001",PieceNames.name(nm,"Voice",0,12,0));assertEquals("Interview-012",PieceNames.name(nm,"Voice",11,12,0))
  val custom=PieceNames.Naming("Talk","{track} part {n} of {count} at {start}",firstNumber=5,digits=2)
  assertEquals("Voice part 05 of 3 at 1.500",PieceNames.name(custom,"Voice",0,3,1500))
  assertEquals("Voice part 07 of 3 at 9.000",PieceNames.name(custom,"Voice",2,3,9000))
  assertEquals("Piece",PieceNames.name(PieceNames.Naming("x","{track}"),"///",0,1,0))
  assertTrue(runCatching{PieceNames.validate(PieceNames.Naming("x","  "))}.isFailure)
 }
 @Test fun levelFromMeanSquare(){
  assertEquals(-120.0,PauseSplit.levelDb(0.0),0.0);assertEquals(-20.0,PauseSplit.levelDb(0.01),1e-9);assertEquals(-14.0,PauseSplit.levelDb(0.01,6.0),1e-9)
 }
}
