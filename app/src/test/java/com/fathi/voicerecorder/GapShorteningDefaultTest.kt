package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

/** Gap removal defaults to the minus 60 dB he asked for, which treats only near silence as a gap. */
class GapShorteningDefaultTest {
 private fun fixture():Pair<File,File>{
  val directory=Files.createTempDirectory("gap-default").toFile()
  val file=File(directory,"original.wav")
  RandomAccessFile(file,"rw").use{out->
   out.write(ByteArray(44))
   repeat(48000){i->
    // Speech, then two seconds of room tone at about minus 50 dBFS, then speech again.
    val roomTone=i>=8000 && i<40000
    val level=if(roomTone)0.00316 else 0.2
    val bits=(level*kotlin.math.sin(2*Math.PI*400*i/16000)).toFloat().toBits()
    repeat(4){out.write(bits ushr (it*8))}
   }
   WavIO.header(out,48000L*4,16000,1,32)
  }
  return file to directory
 }

 @Test fun defaultThresholdIsTheValueHeAskedFor(){
  assertEquals(-60.0,GapShortening.Parameters().thresholdDb,0.0)
 }
 @Test fun theStrongerMinusFortyIsStillAvailable(){
  assertEquals(-40.0,GapShortening.Parameters.GENTLE.thresholdDb,0.0)
 }
 @Test fun describeSaysWhatItWillDoToTheFile(){
  assertEquals("I will treat sound below minus 60 decibels as silence, then remove gaps longer than 80 hundredths, keep 30 hundredths of each",GapShortening.describe(GapShortening.Parameters()))
  assertEquals("I will treat sound below minus 40 decibels as silence, then remove gaps longer than 1 second, remove all of it",GapShortening.describe(GapShortening.Parameters(thresholdDb=-40.0,minimumMs=1000,retainedMs=0)))
  assertTrue(GapShortening.describe(GapShortening.Parameters(amount=50)).endsWith("and remove only 50 percent of that cut from each gap"))
 }

 @Test fun theDefaultLeavesRoomToneAloneAndMinusFortyCutsIt(){
  val (input,directory)=fixture()
  val before=input.readBytes()
  val defaultOut=File(directory,"default.wav")
  val untouched=GapShortening.render(input,defaultOut,GapShortening.Parameters(fadeMs=0))
  assertEquals(0,untouched.shortenedGaps.toInt())
  assertArrayEquals(before,defaultOut.readBytes())

  val strongerOut=File(directory,"minus40.wav")
  val edited=GapShortening.render(input,strongerOut,GapShortening.Parameters.GENTLE.copy(fadeMs=0))
  assertEquals(1,edited.shortenedGaps.toInt())
  assertTrue("nothing was removed",edited.removedFrames>0)
  assertEquals(48000L-edited.removedFrames,WavIO.read(strongerOut).let{it.dataSize/4})
  assertArrayEquals(before,input.readBytes())
 }
}
