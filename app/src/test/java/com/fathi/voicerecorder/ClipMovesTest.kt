package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ClipMovesTest {
 private fun project():MultitrackProject{
  val src=MultitrackProject.Source("s","/s.wav",1000000,8000,1,MultitrackProject.ContentIdentity(1000,"a".repeat(64)))
  val t=MultitrackProject.Track("t","T",listOf(MultitrackProject.Clip("a","s",0,16000,0),MultitrackProject.Clip("b","s",0,64000,40000)))
  return MultitrackProject("P",8000,listOf(src),listOf(t))
 }
 @Test fun amountsInTimeAndPercent(){
  assertEquals(4000L,ClipMoves.amountFrames("0.5s",false,64000,8000))
  assertEquals(80L,ClipMoves.amountFrames("10ms",false,64000,8000))
  assertEquals(16000L,ClipMoves.amountFrames("25",true,64000,8000))
  assertEquals(16000L,ClipMoves.amountFrames(" 25 % ",true,64000,8000))
  for(bad in listOf("0","-5","abc","2000"))assertTrue(bad,runCatching{ClipMoves.amountFrames(bad,true,64000,8000)}.isFailure)
  assertTrue(runCatching{ClipMoves.amountFrames("0ms",false,64000,8000)}.isFailure)
 }
 @Test fun afterPreviousAndFirst(){
  val p=project();assertEquals(16000L,ClipMoves.afterPreviousStart(p,"b"));assertEquals(0L,ClipMoves.afterPreviousStart(p,"a"))
 }
 @Test fun movesThroughExistingEditsAndDescribes(){
  val p=project();val d=16000L-40000L
  val m=MultitrackEdits.move(p,MultitrackEdits.Selection(clips=setOf("b")),d,MultitrackEdits.Ripple.OFF,emptySet()).project
  assertEquals(16000L,m.tracks[0].clips[1].position)
  assertTrue(ClipMoves.describe(p,"b").contains("start 5 seconds, length 8 seconds, end 13 seconds"))
  assertTrue(ClipMoves.describe(p,"b").contains("6 percent of its source"))
  assertTrue(ClipMoves.describeMove(-24000,16000,8000).startsWith("Earlier by 3 seconds. Start 2 seconds"))
 }
 @Test fun osaraTrackLineClipCursorAndRegion(){
  val p=project()
  assertEquals("Track T, volume 0 decibels, pan center, not muted, solo off",ClipMoves.trackLine(p.tracks[0]))
  assertTrue(ClipMoves.trackLine(p.tracks[0].copy(pan=-0.25,muted=true,solo=true,gainDb=-3.0)).contains("pan left 25 percent, muted, solo on"))
  val none=MultitrackEdits.Selection()
  assertEquals("T",ClipMoves.neighborTrack(p,none,1)?.name)
  assertNull(ClipMoves.neighborTrack(p,MultitrackEdits.Selection(tracks=setOf("t")),1))
  assertNull(ClipMoves.neighborTrack(p,MultitrackEdits.Selection(clips=setOf("b")),-1))
  val t=p.tracks[0]
  assertEquals(40000L,ClipMoves.nextClipStart(t,0)); assertNull(ClipMoves.nextClipStart(t,40000))
  assertNull(ClipMoves.prevClipStart(t,0)); assertEquals(0L,ClipMoves.prevClipStart(t,100))
  assertEquals(900L to 2000L,ClipMoves.adjustRegion(1000,2000,-100,0,5000))
  assertTrue(runCatching{ClipMoves.adjustRegion(1000,2000,1000,0,5000)}.isFailure)
  assertTrue(runCatching{ClipMoves.adjustRegion(0,2000,-1,0,5000)}.isFailure)
  val props=ClipMoves.properties(p,"b")
  assertTrue(props.contains("Start: 5 seconds"));assertTrue(props.contains("Muted: no"));assertTrue(props.any{it.startsWith("Fade curve")})
 }
 @Test fun placementDeltas(){
  val p=project();val a=p.tracks[0].clips[0];val b=p.tracks[0].clips[1]
  assertEquals(1000L-16000L,ClipMoves.endAtCursorDelta(a,1000))
  assertEquals(p.durationFrames-104000L,ClipMoves.toProjectEndDelta(p,b))
  assertEquals(40000L-16000L,ClipMoves.beforeNextDelta(p,"a"));assertNull(ClipMoves.beforeNextDelta(p,"b"))
  assertEquals(104000L,ClipMoves.afterNextDelta(p,"a")!!+0);assertNull(ClipMoves.afterNextDelta(p,"b"))
 }

 @Test
 fun aMuteToggleSaysTheStateItLeftTheClipIn(){
  assertEquals("Clip 1 muted",ClipMoves.muteLine("Clip 1",true))
  assertEquals("Clip 1 unmuted",ClipMoves.muteLine("Clip 1",false))
 }

 @Test
 fun nothingInTheClipSentencesCarriesADecimal(){
  val p=project()
  val lines=ClipMoves.properties(p,"a")+listOf(ClipMoves.describe(p,"a"),ClipMoves.trackLine(p.tracks.first()))
  for(line in lines) assertFalse(line,Regex("[0-9]\\.[0-9]").containsMatchIn(line))
 }
}
