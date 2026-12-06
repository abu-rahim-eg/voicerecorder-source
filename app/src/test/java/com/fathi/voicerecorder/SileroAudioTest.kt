package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class SileroAudioTest {
 private fun fixture(): Pair<File,File> {
  val dir=Files.createTempDirectory("silero-gate").toFile();val input=File(dir,"input.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(5120) {val b=.2f.toBits();repeat(4) {out.write(b ushr(it*8))}};WavIO.header(out,5120*4L,16000,1,32)}
  return input to dir
 }
 @Test fun zeroMixKeepsExactSamplesAndDuration() {
  val (input,dir)=fixture();val out=File(dir,"out.wav")
  val report=SileroAudio.render(input,out,SileroAudio.Parameters(mix=0),object:SileroAudio.Detector {override fun probability(samples:FloatArray)=0f})
  assertEquals(0,report.speechWindows.toInt());assertArrayEquals(input.readBytes(),out.readBytes())
 }
 @Test fun speechPaddingAndThresholdsAreAppliedWithoutChangingTimeline() {
  val (input,dir)=fixture();val out=File(dir,"out.wav");var window=0
  val report=SileroAudio.render(input,out,SileroAudio.Parameters(minimumSpeechMs=0,minimumSilenceMs=0,paddingMs=32,attenuationDb=-20.0,attackMs=0,releaseMs=0),object:SileroAudio.Detector {override fun probability(samples:FloatArray)=if(window++==4)1f else 0f})
  assertEquals(3,report.speechWindows.toInt());assertEquals(WavIO.read(input),WavIO.read(out))
  RandomAccessFile(out,"r").use {r ->r.seek(44);assertEquals(.02f,Float.fromBits(Integer.reverseBytes(r.readInt())),1e-6f);r.seek(44+4*512*4);assertEquals(.2f,Float.fromBits(Integer.reverseBytes(r.readInt())),0f)}
 }
 @Test fun cancellationCleansDecisionFilesAndLeavesSource() {
  val (input,dir)=fixture();val before=input.readBytes();val out=File(dir,"out.wav")
  try {SileroAudio.render(input,out,SileroAudio.Parameters(),object:SileroAudio.Detector {override fun probability(samples:FloatArray)=0f}) {true};fail()} catch(_:java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());assertEquals(listOf("input.wav"),dir.list()!!.toList());assertArrayEquals(before,input.readBytes())
 }
 @Test fun partialFinalWindowIsZeroPaddedWithoutChangingOutputFrames() {
  val root=Files.createTempDirectory("vad-partial").toFile();val input=File(root,"in.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(513) {val b=.1f.toBits();repeat(4) {out.write(b ushr(it*8))}};WavIO.header(out,513*4L,16000,1,32)}
  var calls=0
  val out=File(root,"out.wav");SileroAudio.render(input,out,SileroAudio.Parameters(mix=0),object:SileroAudio.Detector {override fun probability(samples:FloatArray):Float {assertEquals(512,samples.size);if(calls++==1)assertTrue(samples.drop(1).all {it==0f});return 1f}})
  assertEquals(2,calls);assertArrayEquals(input.readBytes(),out.readBytes())
 }
 @Test fun inconsistentThresholdsAreRejected() {try {SileroAudio.Parameters(threshold=.2f,releaseThreshold=.5f).validate();fail()} catch(_:IllegalArgumentException) {}}
}
