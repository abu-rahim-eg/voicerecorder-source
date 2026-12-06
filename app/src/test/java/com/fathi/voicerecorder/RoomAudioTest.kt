package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class RoomAudioTest {
 private fun wav(root: File,name: String,frames: Int,channels: Int=1): File {
  val file=File(root,name);RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));val b=ByteBuffer.allocate(frames*channels*4).order(ByteOrder.LITTLE_ENDIAN);repeat(frames*channels) {b.putFloat((kotlin.math.sin(it*.013)*.2).toFloat())};out.write(b.array());WavIO.header(out,b.capacity().toLong(),44100,channels,32)};return file
 }
 @Test fun reflectionAndMixHaveExactEndpoints() {
  assertEquals(1L,RoomAudio.reflect(-1,4));assertEquals(2L,RoomAudio.reflect(4,4));assertEquals(0L,RoomAudio.reflect(999,1))
  assertEquals(.2f,RoomAudio.blend(.2f,-.4f,0),0f);assertEquals(-.4f,RoomAudio.blend(.2f,-.4f,100),0f);assertEquals(-.1f,RoomAudio.blend(.2f,-.4f,50),1e-7f)
 }
 @Test fun fixedGeometryStftRoundTripsWholeWindow() {
  val x=FloatArray(RoomAudio.SEGMENT) {(kotlin.math.sin(it*.031)*.3).toFloat()};val y=RoomAudio.synthesize(RoomAudio.analyze(x))
  assertEquals(x.size,y.size);assertTrue(x.indices.maxOf {kotlin.math.abs(x[it]-y[it])}<1e-5f)
 }
 @Test fun zeroAmountNeverRunsEngineAndKeepsAudio() {
  val root=Files.createTempDirectory("room-zero").toFile();try {val input=wav(root,"in.wav",31,2);val output=File(root,"out.wav");RoomAudio.render(input,output,0,RoomAudio.Engine {error("Must bypass")});assertArrayEquals(input.readBytes(),output.readBytes())}finally{root.deleteRecursively()}
 }
 @Test fun shortStereoIdentityIsDurationPreservingAndDoesNotTouchOriginal() {
  val root=Files.createTempDirectory("room-id").toFile();try {val input=wav(root,"in.wav",173,2);val before=input.readBytes();val output=File(root,"out.wav");var calls=0;RoomAudio.render(input,output,100,RoomAudio.Engine {calls++;it});assertEquals(4,calls);assertArrayEquals(before,input.readBytes());assertEquals(WavIO.read(input).dataSize,WavIO.read(output).dataSize)
   val a=ByteBuffer.wrap(before,44,before.size-44).order(ByteOrder.LITTLE_ENDIAN);val b=ByteBuffer.wrap(output.readBytes(),44,before.size-44).order(ByteOrder.LITTLE_ENDIAN);while(a.remaining()>0)assertEquals(a.float,b.float,1e-5f)
   assertFalse(root.listFiles()!!.any {it.extension=="tmp"})
  }finally{root.deleteRecursively()}
 }
 @Test fun multiWindowPartialTailIdentityRemainsAligned() {
  val root=Files.createTempDirectory("room-multi").toFile();try {val input=wav(root,"in.wav",RoomAudio.SEGMENT+173);val output=File(root,"out.wav");RoomAudio.render(input,output,50,RoomAudio.Engine {it});val a=ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN);val b=ByteBuffer.wrap(output.readBytes()).order(ByteOrder.LITTLE_ENDIAN);a.position(44);b.position(44);assertEquals(a.remaining(),b.remaining());while(a.remaining()>0)assertEquals(a.float,b.float,1e-5f)}finally{root.deleteRecursively()}
 }
 @Test fun cancellationDeletesUnpublishedOutput() {
  val root=Files.createTempDirectory("room-cancel").toFile();try {val input=wav(root,"in.wav",100);val output=File(root,"out.wav");try {RoomAudio.render(input,output,100,RoomAudio.Engine {it},{true});fail()}catch(_:java.util.concurrent.CancellationException){};assertFalse(output.exists());assertEquals(1,root.listFiles()!!.size)}finally{root.deleteRecursively()}
 }
 @Test fun engineFailureCleansDraftAndScratch() {
  val root=Files.createTempDirectory("room-fail").toFile();try {val input=wav(root,"in.wav",20);val before=input.readBytes();val output=File(root,"out.wav");try {RoomAudio.render(input,output,100,RoomAudio.Engine {error("Injected model failure")});fail()}catch(_:IllegalStateException){};assertFalse(output.exists());assertArrayEquals(before,input.readBytes());assertEquals(1,root.listFiles()!!.size)}finally{root.deleteRecursively()}
 }
 @Test fun lateDestinationSurvivesEngineRenderAndScratchCleans() {
  val root=Files.createTempDirectory("room-race").toFile()
  try {
   val input=wav(root,"in.wav",173);val before=input.readBytes();val output=File(root,"out.wav");var created=false
   try {RoomAudio.render(input,output,100,RoomAudio.Engine {spectrum ->if(!created){output.writeText("external destination");created=true};spectrum});fail()}catch(_:java.nio.file.FileAlreadyExistsException){}
   assertTrue(created);assertEquals("external destination",output.readText());assertArrayEquals(before,input.readBytes())
   assertEquals(setOf("in.wav","out.wav"),root.list()!!.toSet())
  }finally{root.deleteRecursively()}
 }
}
