package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class SpeexAudioTest {
 private fun source(root: File,rate: Int,channels: Int,count: Int): File {
  val file=File(root,"source")
  RandomAccessFile(file,"rw").use { out -> out.write(ByteArray(44));repeat(count) { i -> repeat(channels) { c -> val v=if(c==0) i%10000 else -(i%10000);out.write(v);out.write(v ushr 8) } };WavIO.header(out,count*channels*2L,rate,channels,16) };return file
 }
 private fun delayed(n: Int): SpeexAudio.Processor {
  var previous=ShortArray(n)
  return SpeexAudio.Processor { samples -> val next=samples.copyOf();previous.copyInto(samples);previous=next }
 }
 @Test fun allRatesFlushDelayAndPreserveFullStereoFrameCount() {
  for(rate in SpeexAudio.rates) {
   val root=Files.createTempDirectory("speex").toFile();val count=rate/50*3+17;val a=source(root,rate,2,count);val before=a.readBytes();val out=File(root,"out")
   SpeexAudio.render(a,out,List(2) { delayed(rate/50) })
   val info=WavIO.read(out);assertEquals(count*8L,info.dataSize);assertEquals(rate,info.sampleRate);assertEquals(2,info.channels)
   RandomAccessFile(out,"r").use { input -> input.seek(info.dataOffset);repeat(count) { i -> repeat(2) { c -> val b=input.readUnsignedByte() or (input.readUnsignedByte() shl 8) or (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 24);assertEquals((if(c==0) i%10000 else -(i%10000))/32768f,Float.fromBits(b),0f) } } }
   assertArrayEquals(before,a.readBytes())
  }
 }
 @Test fun singleSampleAndExactBlockLengthsAreNotTruncated() {
  for(count in listOf(1,320,640)) {
   val root=Files.createTempDirectory("speex-short").toFile();val a=source(root,16000,1,count);val out=File(root,"out")
   SpeexAudio.render(a,out,listOf(delayed(320)));assertEquals(count*4L,WavIO.read(out).dataSize)
  }
 }
 @Test fun cancellationPreservesInputAndDeletesIncompleteOutput() {
  val root=Files.createTempDirectory("speex-cancel").toFile();val a=source(root,44100,1,20000);val out=File(root,"out");val before=a.readBytes();var checks=0
  try { SpeexAudio.render(a,out,listOf(delayed(882))) { ++checks>=5 };fail() } catch(_: java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());assertArrayEquals(before,a.readBytes())
 }
 @Test fun rejectsUnqualifiedInputWithoutOutput() {
  val root=Files.createTempDirectory("speex-refuse").toFile();val a=source(root,22050,1,500);val out=File(root,"out")
  try { SpeexAudio.render(a,out,listOf(delayed(441)));fail() } catch(_: IllegalArgumentException) {}
  assertFalse(out.exists())
 }
}
