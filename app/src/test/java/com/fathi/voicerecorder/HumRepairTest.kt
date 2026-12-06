package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.*
class HumRepairTest {
 private fun fixture(): Pair<File,File> {
  val dir=Files.createTempDirectory("hum-repair").toFile();val file=File(dir,"in.wav")
  RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(48000) {i ->val x=(.2*sin(2*PI*50*i/48000)+.2*sin(2*PI*1000*i/48000)).toFloat().toBits();repeat(4) {out.write(x ushr(it*8))}};WavIO.header(out,48000*4L,48000,1,32)}
  return file to dir
 }
 private fun magnitude(file: File,freq: Int): Double {
  var re=0.0;var im=0.0
  RandomAccessFile(file,"r").use {r ->r.seek(WavIO.read(file).dataOffset);repeat(48000) {i ->val x=Float.fromBits(Integer.reverseBytes(r.readInt())).toDouble();if(i>=24000) {re+=x*cos(2*PI*freq*i/48000);im+=x*sin(2*PI*freq*i/48000)}}}
  return sqrt(re*re+im*im)
 }
 @Test fun attenuatesSelectedMainsButRetainsDistantVoiceTone() {
  val (input,dir)=fixture();val out=File(dir,"out.wav");val before=input.readBytes();HumRepair.render(input,out,HumRepair.Parameters(harmonics=1,q=20.0))
  assertTrue(magnitude(out,50)<magnitude(input,50)*.05);assertTrue(magnitude(out,1000)>magnitude(input,1000)*.98)
  assertEquals(WavIO.read(input),WavIO.read(out));assertArrayEquals(before,input.readBytes())
 }
 @Test fun zeroMixExactAndCancellationCleansOutput() {
  val (input,dir)=fixture();val out=File(dir,"out.wav");HumRepair.render(input,out,HumRepair.Parameters(amount=0));assertArrayEquals(input.readBytes(),out.readBytes())
  val cancelled=File(dir,"cancel.wav");try {HumRepair.render(input,cancelled,HumRepair.Parameters()) {true};fail()} catch(_:java.util.concurrent.CancellationException) {};assertFalse(cancelled.exists())
 }
}
