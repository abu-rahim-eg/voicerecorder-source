package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class ClickRepairTest {
 private fun file(root:File,name:String,spike:Boolean):File {
  val file=File(root,name);RandomAccessFile(file,"rw").use {r ->r.write(ByteArray(44));repeat(2048) {i ->val x=if(spike && i==1000).9f else .1f;val b=x.toBits();repeat(4) {r.write(b ushr(it*8))}};WavIO.header(r,8192,16000,1,32)};return file
 }
 @Test fun isolatedImpulseIsRepairedButSteadySignalUnchanged() {
  val root=Files.createTempDirectory("clickrepair").toFile();val input=file(root,"spike.wav",true);val original=input.readBytes();val out=File(root,"result.wav")
  val report=ClickRepair.render(input,out,ClickRepair.Parameters());assertEquals(1,report.repairedSamples.toInt())
  RandomAccessFile(out,"r").use {r ->r.seek(44+1000*4L);assertEquals(.1f,Float.fromBits(Integer.reverseBytes(r.readInt())),1e-6f)}
  assertArrayEquals(original,input.readBytes());val neutral=file(root,"neutral.wav",false);val copy=File(root,"copy.wav");ClickRepair.render(neutral,copy,ClickRepair.Parameters());assertArrayEquals(neutral.readBytes(),copy.readBytes())
 }
 @Test fun zeroAmountPreservesSpikeExactlyAndCancellationLeavesNoOutput() {
  val root=Files.createTempDirectory("clickzero").toFile();val input=file(root,"input.wav",true);val out=File(root,"out.wav");ClickRepair.render(input,out,ClickRepair.Parameters(amount=0));assertArrayEquals(input.readBytes(),out.readBytes())
  val cancelled=File(root,"cancel.wav");try {ClickRepair.render(input,cancelled,ClickRepair.Parameters()) {true};fail()} catch(_:java.util.concurrent.CancellationException) {};assertFalse(cancelled.exists())
 }
 @Test fun medianOfLargeFiniteNeighborsDoesNotOverflowAndHideImpulse() {
  val root=Files.createTempDirectory("click-headroom").toFile();val input=File(root,"in.wav");val out=File(root,"out.wav");val level=Float.MAX_VALUE*.75f
  RandomAccessFile(input,"rw").use {target->target.write(ByteArray(44));repeat(33){i->val b=(if(i==16)-level else level).toBits();repeat(4){target.write(b ushr(it*8))}};WavIO.header(target,132,16000,1,32)}
  val before=input.readBytes();val report=ClickRepair.render(input,out,ClickRepair.Parameters())
  assertEquals(1L,report.repairedSamples)
  RandomAccessFile(out,"r").use {source->source.seek(44);repeat(33){assertEquals(level,Float.fromBits(Integer.reverseBytes(source.readInt())),0f)}}
  assertArrayEquals(before,input.readBytes())
 }
}
