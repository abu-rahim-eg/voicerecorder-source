package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
class NoiseProfileSearchTest {
 private fun fixture(level:(Int,Int)->Float):File {
  val file=File(Files.createTempDirectory("noise-search").toFile(),"in.wav")
  RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(32000) {i ->repeat(2) {c ->val b=level(i,c).toBits();repeat(4) {out.write(b ushr(it*8))}}};WavIO.header(out,32000*8L,16000,2,32)}
  return file
 }
 @Test fun findsQuietWindowWithoutChangingInput() {
  val input=fixture {i,c ->if(i in 16000 until 24000).001f else if(c==0).2f else -.2f};val before=input.readBytes()
  val candidate=NoiseProfileSearch.search(input,NoiseProfileSearch.Settings())!!
  assertEquals(1000L,candidate.startMs);assertEquals(500,candidate.durationMs);assertTrue(candidate.rmsDb< -50);assertArrayEquals(before,input.readBytes())
 }
 @Test fun doesNotHideAntiphaseOrLoudSecondChannel() {
  assertNull(NoiseProfileSearch.search(fixture {_,c ->if(c==0).2f else -.2f},NoiseProfileSearch.Settings()))
  assertNull(NoiseProfileSearch.search(fixture {_,c ->if(c==0)0f else .2f},NoiseProfileSearch.Settings()))
 }
 @Test fun supportsPcm16And24Originals() {
  for(bits in listOf(16,24)) {
   val file=File(Files.createTempDirectory("noise-pcm").toFile(),"in.wav")
   RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {i ->val value=if(i in 8000 until 16000)0 else if(bits==16)8000 else 2000000;repeat(bits/8) {out.write(value ushr(it*8))}};WavIO.header(out,16000L*(bits/8),16000,1,bits)}
   assertEquals(500L,NoiseProfileSearch.search(file,NoiseProfileSearch.Settings())!!.startMs)
  }
 }
 @Test fun refusesTooLongCandidateAndCancels() {
  val input=fixture {_,_ ->0f};assertNull(NoiseProfileSearch.search(input,NoiseProfileSearch.Settings(3000)))
  try {NoiseProfileSearch.search(input,NoiseProfileSearch.Settings()) {true};fail()} catch(_:CancellationException) {}
 }
 @Test fun intervalShiftAndEndpointsStayBounded() {
  val s=NoiseInterval.Selection(500,500)
  assertEquals(NoiseInterval.Selection(1500,500),NoiseInterval.shift(s,9999,2000))
  assertEquals(NoiseInterval.Selection(0,500),NoiseInterval.shift(s,-9999,2000))
  assertEquals(NoiseInterval.Selection(1000,500),NoiseInterval.startHere(s,1000,2000))
  assertEquals(NoiseInterval.Selection(500,800),NoiseInterval.endHere(s,1300,2000))
  assertEquals(NoiseInterval.Selection(500,20),NoiseInterval.endHere(s,0,2000))
 }
}
