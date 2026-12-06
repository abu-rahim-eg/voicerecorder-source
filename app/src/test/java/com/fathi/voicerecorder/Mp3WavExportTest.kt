package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class Mp3WavExportTest {
 private fun source(root: File,rate: Int=44100): File {
  val f=File(root,"source");RandomAccessFile(f,"rw").use { out -> out.write(ByteArray(44));repeat(5001) { out.write(0);out.write(16) };WavIO.header(out,10002,rate,1,16) };return f
 }
 private open class Stub: Mp3WavExport.Encoder {
  override val sampleRate=44100;override val channelCount=1
  var frames=0;var flushed=false;var tagged=false
  override fun encode(samples: ShortArray,frames: Int,channels: Int,output: ByteArray): Int { this.frames+=frames;output.fill(1,0,12);return 12 }
  override fun flush(output: ByteArray): Int { flushed=true;output.fill(2,0,8);return 8 }
  override fun tag(output: ByteArray): Int { check(flushed);tagged=true;output[0]=255.toByte();output[1]=251.toByte();output[2]=3;output[3]=4;return 4 }
 }
 @Test fun boundedFrameCountsFlushAndTagBeforePublication() {
  val root=Files.createTempDirectory("mp3").toFile();val a=source(root);val before=a.readBytes();val out=File(root,"out.mp3");val encoder=Stub()
  Mp3WavExport.render(a,out,encoder);assertEquals(5001,encoder.frames);assertTrue(encoder.flushed&&encoder.tagged);assertEquals(32L,out.length());assertEquals(255,out.readBytes()[0].toInt() and 255);assertArrayEquals(before,a.readBytes())
 }
 @Test fun badEncoderCannotPublishPartialOutput() {
  val root=Files.createTempDirectory("mp3-fail").toFile();val a=source(root);val out=File(root,"out.mp3")
  val bad=object: Mp3WavExport.Encoder { override val sampleRate=44100;override val channelCount=1;override fun encode(samples: ShortArray,frames: Int,channels: Int,output: ByteArray)=-1;override fun flush(output: ByteArray)=0;override fun tag(output: ByteArray)=0 }
  try { Mp3WavExport.render(a,out,bad);fail() } catch(_: IllegalStateException) {}
  assertFalse(out.exists());assertEquals(listOf("source"),root.listFiles()!!.map { it.name })
 }
 @Test fun cancelledOrOccupiedOutputDoesNotReplaceSource() {
  val root=Files.createTempDirectory("mp3-cancel").toFile();val a=source(root);val before=a.readBytes();val out=File(root,"out.mp3");var checks=0
  try { Mp3WavExport.render(a,out,Stub()) { ++checks>=4 };fail() } catch(_: java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());assertArrayEquals(before,a.readBytes());out.writeText("keep")
  try { Mp3WavExport.render(a,out,Stub());fail() } catch(_: IllegalArgumentException) {}
  assertEquals("keep",out.readText())
 }
 @Test fun unsupportedRateCannotSilentlyResample() {
  val root=Files.createTempDirectory("mp3-rate").toFile();val a=source(root,32000);val out=File(root,"out.mp3")
  try { Mp3WavExport.render(a,out,Stub());fail() } catch(_: IllegalArgumentException) {}
  assertFalse(out.exists());assertEquals(listOf(128),Mp3WavExport.bitrates(16000));assertEquals(listOf(128,192,256,320),Mp3WavExport.bitrates(48000))
 }
 @Test fun cancelAfterLastEncodeSkipsFlushAndPublication(){
  val root=Files.createTempDirectory("mp3-final-cancel").toFile();val a=source(root);val output=File(root,"out.mp3");var stop=false
  val encoder=object:Stub(){override fun encode(samples:ShortArray,frames:Int,channels:Int,output:ByteArray):Int{val n=super.encode(samples,frames,channels,output);if(this.frames==5001)stop=true;return n}}
  try{Mp3WavExport.render(a,output,encoder){stop};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertFalse(encoder.flushed);assertFalse(output.exists());assertEquals(listOf("source"),root.list()!!.toList())
 }
 @Test fun cancelAfterFlushSkipsTagAndPublication(){
  val root=Files.createTempDirectory("mp3-tag-cancel").toFile();val a=source(root);val output=File(root,"out.mp3");var stop=false
  val encoder=object:Stub(){override fun flush(output:ByteArray):Int{val n=super.flush(output);stop=true;return n}}
  try{Mp3WavExport.render(a,output,encoder){stop};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertTrue(encoder.flushed);assertFalse(encoder.tagged);assertFalse(output.exists());assertEquals(listOf("source"),root.list()!!.toList())
 }
 @Test fun flushAndTagFailuresNeverPublishOrLeaveStage(){
  for(stage in listOf("flush","tag")){
   val root=Files.createTempDirectory("mp3-final-fail").toFile();val a=source(root);val before=a.readBytes();val output=File(root,"out.mp3")
   val encoder=object:Stub(){
    override fun flush(output:ByteArray):Int=if(stage=="flush")throw java.io.IOException("flush failure")else super.flush(output)
    override fun tag(output:ByteArray):Int=if(stage=="tag")throw java.io.IOException("tag failure")else super.tag(output)
   }
   try{Mp3WavExport.render(a,output,encoder);fail()}catch(_:java.io.IOException){}
   assertFalse(output.exists());assertArrayEquals(before,a.readBytes());assertEquals(listOf("source"),root.list()!!.toList())
  }
 }
 @Test fun sourceMutationInEncoderPreventsPublication(){
  val root=Files.createTempDirectory("mp3-source-mutation").toFile();val a=source(root);val output=File(root,"out.mp3")
  val encoder=object:Stub(){override fun tag(output:ByteArray):Int{val n=super.tag(output);RandomAccessFile(a,"rw").use{it.seek(44);it.write(1)};return n}}
  try{Mp3WavExport.render(a,output,encoder);fail()}catch(_:IllegalStateException){}
  assertFalse(output.exists());assertEquals(listOf("source"),root.list()!!.toList())
 }
 @Test fun lateDestinationCollisionPreservesConcurrentFile(){
  val root=Files.createTempDirectory("mp3-late-output").toFile();val a=source(root);val before=a.readBytes();val output=File(root,"out.mp3")
  val encoder=object:Stub(){override fun tag(buffer:ByteArray):Int{val n=super.tag(buffer);output.writeText("concurrent");return n}}
  try{Mp3WavExport.render(a,output,encoder);fail()}catch(_:java.nio.file.FileAlreadyExistsException){}
  assertEquals("concurrent",output.readText());assertArrayEquals(before,a.readBytes());assertEquals(setOf("source","out.mp3"),root.list()!!.toSet())
 }
 @Test fun mismatchedEncoderRateOrChannelsRefusedBeforeEncoding(){
  val root=Files.createTempDirectory("mp3-config-mismatch").toFile();val a=source(root);val before=a.readBytes();val output=File(root,"out.mp3")
  for(config in listOf(48000 to 1,44100 to 2)){
   var called=false
   val encoder=object:Stub(){override val sampleRate=config.first;override val channelCount=config.second
    override fun encode(samples:ShortArray,frames:Int,channels:Int,output:ByteArray):Int{called=true;return super.encode(samples,frames,channels,output)}}
   try{Mp3WavExport.render(a,output,encoder);fail()}catch(_:IllegalArgumentException){}
   assertFalse(called);assertFalse(output.exists());assertArrayEquals(before,a.readBytes());assertEquals(listOf("source"),root.list()!!.toList())
  }
 }
}
