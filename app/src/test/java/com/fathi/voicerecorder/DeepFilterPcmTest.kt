package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.CancellationException
class DeepFilterPcmTest {
 private fun fixture():File {
  val file=File(Files.createTempDirectory("df-pcm").toFile(),"in.wav")
  RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(1001) {i ->out.write(i and 255);out.write(i ushr 8)};WavIO.header(out,2002,48000,1,16)};return file
 }
 private class Delayed(private val delay:Int):DeepFilterSession.Native {
  override val frameBytes=960;private val ring=ShortArray(delay.coerceAtLeast(1));private var cursor=0
  override fun process(buffer:ByteBuffer):Float {repeat(480) {i ->val x=buffer.getShort(i*2);val y=if(delay==0)x else ring[cursor].also {ring[cursor]=x;cursor=(cursor+1)%ring.size};buffer.putShort(i*2,y)};return -5f}
  override fun close() {}
 }
 @Test fun partialFinalFrameAndArbitraryQualifiedDelayPreserveTailExactly() {
  for(delay in listOf(0,480,1440,527)) {
   val input=fixture();val before=input.readBytes();val out=File(input.parentFile,"out.wav")
   DeepFilterSession {Delayed(delay)}.use {session ->session.initialize();val report=DeepFilterPcm.render(input,out,session,DeepFilterPcm.QualifiedDelay(delay,"synthetic exact delay fixture"));assertEquals(1001L,report.outputFrames);assertTrue(report.paddedFrames>=delay)}
   assertArrayEquals(before,out.readBytes());assertArrayEquals(before,input.readBytes())
  }
 }
 @Test fun cancellationLeavesNoPartialResult() {
  val input=fixture();val out=File(input.parentFile,"out.wav")
  DeepFilterSession {Delayed(480)}.use {session ->session.initialize();try {DeepFilterPcm.render(input,out,session,DeepFilterPcm.QualifiedDelay(480,"fixture")) {true};fail()} catch(_:CancellationException) {}}
  assertFalse(out.exists())
 }
 @Test fun destinationCreatedDuringInferenceIsPreserved() {
  val input=fixture();val before=input.readBytes();val out=File(input.parentFile,"out.wav");val sentinel=byteArrayOf(9,8,7)
  var created=false
  val native=object:DeepFilterSession.Native {
   override val frameBytes=960
   override fun process(buffer:ByteBuffer):Float {if(!created){out.writeBytes(sentinel);created=true};return 0f}
   override fun close() {}
  }
  DeepFilterSession {native}.use {session ->session.initialize()
   try {DeepFilterPcm.render(input,out,session,DeepFilterPcm.QualifiedDelay(0,"fixture"));fail()} catch(_:java.nio.file.FileAlreadyExistsException) {}
  }
  assertArrayEquals(sentinel,out.readBytes());assertArrayEquals(before,input.readBytes())
  assertFalse(input.parentFile.listFiles()!!.any {it.name.startsWith(".deepfilter_")})
 }
 @Test fun nativeFailureNeverPublishesOrLeavesTemporary() {
  val input=fixture();val before=input.readBytes();val out=File(input.parentFile,"out.wav");var calls=0;var closed=0
  val native=object:DeepFilterSession.Native {
   override val frameBytes=960
   override fun process(buffer:ByteBuffer):Float {calls++;if(calls==2)error("synthetic frame failure");return 0f}
   override fun close() {closed++}
  }
  DeepFilterSession {native}.use {session ->session.initialize()
   try {DeepFilterPcm.render(input,out,session,DeepFilterPcm.QualifiedDelay(0,"fixture"));fail()} catch(e:IllegalStateException) {assertEquals("synthetic frame failure",e.message)}
   assertEquals(DeepFilterSession.State.FAILED,session.state)
  }
  assertEquals(2,calls);assertEquals(1,closed);assertFalse(out.exists());assertArrayEquals(before,input.readBytes())
  assertFalse(input.parentFile.listFiles()!!.any {it.name.startsWith(".deepfilter_")})
 }
 @Test fun existingDestinationIsNeverOpenedOrDeleted() {
  val input=fixture();val out=File(input.parentFile,"out.wav");val sentinel=byteArrayOf(1,2,3);out.writeBytes(sentinel)
  DeepFilterSession {error("must not initialize")}.use {session ->
   try {DeepFilterPcm.render(input,out,session,DeepFilterPcm.QualifiedDelay(0,"fixture"));fail()} catch(_:IllegalArgumentException) {}
  }
  assertArrayEquals(sentinel,out.readBytes())
 }
}
