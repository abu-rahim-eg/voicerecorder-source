package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class TempoPitchEditTest {
 @Test fun setGetAndIdentity(){
  assertEquals(TempoPitchEdit.State(),TempoPitchEdit.get(null))
  val e=TempoPitchEdit.set(null,TempoPitchEdit.State(150,6,false))
  assertEquals(1,e.items.size);assertEquals(TempoPitchEdit.State(150,6,false),TempoPitchEdit.get(e))
  val linked=TempoPitchEdit.set(e,TempoPitchEdit.State(150,6,true))
  assertEquals(1,linked.items.size);assertEquals(TempoPitchEdit.State(150,0,true),TempoPitchEdit.get(linked));assertFalse(linked.items[0].keepPitch)
  assertTrue(TempoPitchEdit.set(linked,TempoPitchEdit.State()).items.isEmpty())
  assertTrue(TempoPitchEdit.set(null,TempoPitchEdit.State(100,0,true)).items.isEmpty())
 }
 @Test fun limitsAndLengths(){
  assertTrue(runCatching{TempoPitchEdit.set(null,TempoPitchEdit.State(49,0,false))}.isFailure)
  assertTrue(runCatching{TempoPitchEdit.set(null,TempoPitchEdit.State(201,0,false))}.isFailure)
  assertTrue(runCatching{TempoPitchEdit.semitonesToQuarters(12.5)}.isFailure)
  assertEquals(10,TempoPitchEdit.semitonesToQuarters(2.5));assertEquals(-2,TempoPitchEdit.semitonesToQuarters(-0.5))
  assertEquals(4000L,TempoPitchEdit.renderedFrames(8000,200));assertEquals(16000L,TempoPitchEdit.renderedFrames(8000,50))
  assertEquals(8000L,TempoPitchEdit.roomDelta(0,16000,8000));assertEquals(-4000L,TempoPitchEdit.roomDelta(0,4000,8000))
  assertTrue(TempoPitchEdit.describe(TempoPitchEdit.State(200,0,true),8000,8000).contains("Rendered length 50 hundredths"))
  assertTrue(TempoPitchEdit.describe(TempoPitchEdit.State(100,-10,false),8000,8000).contains("pitch minus 2 and a half semitones (separate)"))
 }
}
