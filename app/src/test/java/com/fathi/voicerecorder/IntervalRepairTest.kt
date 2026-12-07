package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.*
import java.util.concurrent.CancellationException
class IntervalRepairTest {
 private fun fixture():File {
  val f=File(Files.createTempDirectory("interval-repair").toFile(),"in.wav")
  RandomAccessFile(f,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {i ->val b=(.1*sin(2*PI*40*i/16000)+.1*sin(2*PI*2000*i/16000)).toFloat().toBits();repeat(4) {out.write(b ushr(it*8))}};WavIO.header(out,64000,16000,1,32)};return f
 }
 private fun samples(f:File):FloatArray=RandomAccessFile(f,"r").use {source ->source.seek(WavIO.read(f).dataOffset);FloatArray(16000) {Float.fromBits(Integer.reverseBytes(source.readInt()))}}
 @Test fun breathReductionChangesOnlySelectionAndZeroAmountIsExact() {
  val f=fixture();val before=f.readBytes();val out=File(f.parentFile,"out.wav");val zero=File(f.parentFile,"zero.wav")
  IntervalRepair.render(f,out,IntervalRepair.Parameters(250,750,reductionDb=-12,fadeMs=0));val a=samples(f);val b=samples(out)
  for(i in a.indices)assertEquals(if(i in 4000 until 12000)(a[i]*10.0.pow(-12.0/20)).toFloat() else a[i],b[i],1e-7f)
  IntervalRepair.render(f,zero,IntervalRepair.Parameters(250,750,amount=0));assertArrayEquals(before,zero.readBytes());assertArrayEquals(before,f.readBytes())
 }
 @Test fun plosiveHighPassReducesLowToneKeepsHighToneAndDuration() {
  val f=fixture();val out=File(f.parentFile,"plosive.wav");IntervalRepair.render(f,out,IntervalRepair.Parameters(0,1000,mode=IntervalRepair.Mode.PLOSIVE,cutoffHz=150,fadeMs=0))
  fun mag(a:FloatArray,f:Int):Double {var re=0.0;var im=0.0;for(i in 4000 until 12000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  val a=samples(f);val b=samples(out);assertTrue(mag(b,40)<mag(a,40)*.1);assertTrue(mag(b,2000)>mag(a,2000)*.99);assertEquals(WavIO.read(f),WavIO.read(out))
 }
 @Test fun cancellationAndInvalidRangeLeaveNoOutput() {
  val f=fixture();val out=File(f.parentFile,"out.wav")
  try {IntervalRepair.render(f,out,IntervalRepair.Parameters()) {true};fail()} catch(_:CancellationException) {};assertFalse(out.exists())
  try {IntervalRepair.render(f,out,IntervalRepair.Parameters(endMs=2000));fail()} catch(_:IllegalArgumentException) {};assertFalse(out.exists())
 }
 @Test fun finiteInputThatOverflowsHighPassCannotPublishNonFiniteAudio() {
  val root=Files.createTempDirectory("interval-overflow").toFile();val input=File(root,"in.wav");val out=File(root,"out.wav")
  RandomAccessFile(input,"rw").use {target->target.write(ByteArray(44));repeat(16000) {i->val b=(if(i<8000)Float.MAX_VALUE else -Float.MAX_VALUE).toBits();repeat(4){target.write(b ushr(it*8))}};WavIO.header(target,64000,16000,1,32)}
  val before=input.readBytes()
  try {IntervalRepair.render(input,out,IntervalRepair.Parameters(0,1000,mode=IntervalRepair.Mode.PLOSIVE,fadeMs=0));fail()} catch(_:IllegalArgumentException) {}
  assertFalse(out.exists());assertArrayEquals(before,input.readBytes());assertFalse(root.list()!!.any{it.startsWith(".interval_render_")})
 }
 @Test fun anImpossibleIntervalNamesTheFileLength() {
  val f=fixture();val out=File(f.parentFile,"out.wav")
  try {IntervalRepair.render(f,out,IntervalRepair.Parameters(endMs=2000));fail()} catch(e:IllegalArgumentException) {
   assertTrue(e.message!!,e.message!!.contains("1000 milliseconds"))
  }
  assertFalse(out.exists())
 }
}
