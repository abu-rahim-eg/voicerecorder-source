package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class GapShorteningTest {
 private fun fixture(stereo: Boolean=false,secondChannelSpeech: Boolean=false): Pair<File,File> {
  val directory=Files.createTempDirectory("gap-render").toFile();val file=File(directory,"original.wav");val channels=if(stereo)2 else 1
  RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(48000) {i ->repeat(channels) {c ->
   val x=if(i<8000 || i>=40000 || (c==1 && secondChannelSpeech))(.2*kotlin.math.sin(2*Math.PI*400*i/16000)).toFloat() else 0f
   val bits=x.toBits();repeat(4) {out.write(bits ushr(it*8))}
  }};WavIO.header(out,48000L*channels*4,16000,channels,32)}
  return file to directory
 }
 @Test fun qualifyingGapKeepsRequestedDurationAndOriginalIsUnchanged() {
  val (input,dir)=fixture();val before=input.readBytes();val output=File(dir,"short.wav")
  val report=GapShortening.render(input,output,GapShortening.Parameters(thresholdDb=-50.0,minimumMs=800,retainedMs=400,fadeMs=0))
  assertEquals(1,report.shortenedGaps.toInt());assertEquals(25600,report.removedFrames.toInt());assertEquals(22400,report.outputFrames.toInt())
  assertArrayEquals(before,input.readBytes());assertEquals(16000,WavIO.read(output).sampleRate)
 }
 @Test fun halfAmountRemovesHalfEligibleFramesAndZeroIsExactIdentity() {
  val (input,dir)=fixture()
  val report=GapShortening.render(input,File(dir,"half.wav"),GapShortening.Parameters(retainedMs=400,amount=50,fadeMs=0));assertEquals(12800,report.removedFrames.toInt())
  val dry=File(dir,"dry.wav");GapShortening.render(input,dry,GapShortening.Parameters(amount=0));assertArrayEquals(input.readBytes(),dry.readBytes())
 }
 @Test fun anyChannelCanProtectStereoSpeech() {
  val (input,dir)=fixture(stereo=true,secondChannelSpeech=true);val out=File(dir,"stereo.wav")
  val report=GapShortening.render(input,out,GapShortening.Parameters());assertEquals(0,report.removedFrames.toInt());assertArrayEquals(input.readBytes(),out.readBytes())
 }
 @Test fun cancellationAndCollisionNeverPublishOrOverwrite() {
  val (input,dir)=fixture();val out=File(dir,"out.wav")
  try {GapShortening.render(input,out,GapShortening.Parameters()) {true};fail()} catch(_: java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());out.writeText("existing")
  try {GapShortening.render(input,out,GapShortening.Parameters());fail()} catch(_: IllegalArgumentException) {}
  assertEquals("existing",out.readText())
 }
 @Test fun invalidRetentionIsRejected() {
  try {GapShortening.Parameters(minimumMs=100,retainedMs=200).validate();fail()} catch(_:IllegalArgumentException) {}
 }
 @Test fun longGapDurationsAtHighRatesDoNotOverflowIntoShortEdits() {
  for(rate in listOf(44100,48000,96000,192000)) {
   val root=Files.createTempDirectory("gap-duration").toFile();val input=File(root,"in.wav")
   RandomAccessFile(input,"rw").use {target->target.write(ByteArray(44));target.write(ByteArray(rate*4));WavIO.header(target,rate*4L,rate,1,32)}
   val before=input.readBytes()
   for(retained in listOf(0,60000)) {
    val out=File(root,"out-$retained.wav")
    val report=GapShortening.render(input,out,GapShortening.Parameters(minimumMs=60000,retainedMs=retained,fadeMs=0))
    assertEquals(0L,report.shortenedGaps);assertEquals(rate.toLong(),report.outputFrames);assertArrayEquals(before,out.readBytes())
   }
   assertArrayEquals(before,input.readBytes())
  }
 }
}
