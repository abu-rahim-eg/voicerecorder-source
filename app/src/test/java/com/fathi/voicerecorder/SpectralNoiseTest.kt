package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.*
class SpectralNoiseTest {
 private fun fixture(): Pair<File,File> {
  val dir=Files.createTempDirectory("spectral-noise").toFile();val input=File(dir,"in.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {i ->val bits=(.1*sin(2*PI*500*i/16000)+if(i>=8000).2*sin(2*PI*2000*i/16000) else 0.0).toFloat().toBits();repeat(4) {out.write(bits ushr(it*8))}};WavIO.header(out,64000,16000,1,32)}
  return input to dir
 }
 private fun samples(f:File): FloatArray =RandomAccessFile(f,"r").use {r ->val info=WavIO.read(f);r.seek(info.dataOffset);FloatArray((info.dataSize/4).toInt()) {Float.fromBits(Integer.reverseBytes(r.readInt()))}}
 @Test fun shortOddFrameStereoIdentityAndCancellationAreSafe() {
  val root=Files.createTempDirectory("spectral-short").toFile();val input=File(root,"in.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(137) {i ->for(c in 0..1) {val b=((i%17-8)*.01f*(c+1)).toBits();repeat(4) {out.write(b ushr(it*8))}}};WavIO.header(out,137*8L,16000,2,32)}
  val output=File(root,"out.wav");SpectralNoise.render(input,output,SpectralNoise.Parameters(mix=0));assertEquals(WavIO.read(input),WavIO.read(output));assertArrayEquals(samples(input),samples(output),1e-6f)
  val cancelled=File(root,"cancel.wav");try {SpectralNoise.render(input,cancelled,SpectralNoise.Parameters()) {true};fail()} catch(_:java.util.concurrent.CancellationException) {};assertFalse(cancelled.exists())
 }
 @Test fun explicitFrequencyMuteZerosTargetBinsAndPreservesDistantTone() {
  val (input,dir)=fixture();val out=File(dir,"muted.wav")
  SpectralNoise.render(input,out,SpectralNoise.Parameters(subtraction=0.0,muteRanges=listOf(400 to 600)))
  val before=samples(input);val after=samples(out)
  fun magnitude(a:FloatArray,f:Int):Double {var re=0.0;var im=0.0;for(i in 10000 until 15000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  assertTrue(magnitude(after,500)<magnitude(before,500)*.01);assertTrue(magnitude(after,2000)>magnitude(before,2000)*.99)
 }
 @Test fun multipleMuteRegionsApplyTogetherAndOverlapDoesNotStack() {
  val (input,dir)=fixture();val out=File(dir,"two-muted.wav");val overlap=File(dir,"overlap.wav")
  SpectralNoise.render(input,out,SpectralNoise.Parameters(subtraction=0.0,muteRanges=listOf(400 to 600,1900 to 2100)))
  SpectralNoise.render(input,overlap,SpectralNoise.Parameters(subtraction=0.0,muteRanges=listOf(400 to 600,450 to 550,1900 to 2100)))
  val a=samples(out);assertArrayEquals(a,samples(overlap),0f)
  assertTrue(a.sliceArray(10000 until 15000).map {abs(it)}.average()<.003)
 }
 @Test fun perRegionLowerAndCompressionChangeOnlyTheirFrequencyRanges() {
  val (input,dir)=fixture();val lower=File(dir,"lower.wav");val compress=File(dir,"compress.wav")
  SpectralNoise.render(input,lower,SpectralNoise.Parameters(subtraction=0.0,processingRegions=listOf(SpectralRegion.Settings(400,600,mode=SpectralRegion.Mode.LOWER,lowerDb=-12.0))))
  SpectralNoise.render(input,compress,SpectralNoise.Parameters(subtraction=0.0,processingRegions=listOf(SpectralRegion.Settings(400,600,mode=SpectralRegion.Mode.COMPRESS,thresholdDb=-40.0,ratio=4.0,attackMs=0.0))))
  val before=samples(input)
  fun magnitude(a:FloatArray,f:Int):Double {var re=0.0;var im=0.0;for(i in 10000 until 15000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  assertEquals(.2512,magnitude(samples(lower),500)/magnitude(before,500),.01)
  assertTrue(magnitude(samples(compress),500)<magnitude(before,500)*.4)
  assertTrue(magnitude(samples(compress),2000)>magnitude(before,2000)*.99)
 }
 @Test fun zeroMixPreservesLengthAndSamplesWithinFloatPrecision() {
  val (input,dir)=fixture();val out=File(dir,"out.wav");SpectralNoise.render(input,out,SpectralNoise.Parameters(mix=0))
  assertEquals(WavIO.read(input),WavIO.read(out));assertArrayEquals(samples(input),samples(out),1e-6f)
 }
 @Test fun knownProfileReducesMatchingToneAndLeavesDistantNewTone() {
  val (input,dir)=fixture();val out=File(dir,"out.wav");SpectralNoise.render(input,out,SpectralNoise.Parameters(profileDurationMs=400,subtraction=2.0))
  val before=samples(input);val after=samples(out)
  fun magnitude(a:FloatArray,f:Int):Double {var re=0.0;var im=0.0;for(i in 10000 until 15000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  assertTrue(magnitude(after,500)<magnitude(before,500)*.3);assertTrue(magnitude(after,2000)>magnitude(before,2000)*.9)
 }
 @Test fun zeroStrengthRegionIsNeutralAndInvalidProfileRejected() {
  val (input,dir)=fixture();val out=File(dir,"region.wav");SpectralNoise.render(input,out,SpectralNoise.Parameters(regions=listOf(SpectralNoise.Region(100,1000,0))))
  assertArrayEquals(samples(input),samples(out),1e-6f)
  try {SpectralNoise.render(input,File(dir,"bad.wav"),SpectralNoise.Parameters(profileStartMs=5000));fail()} catch(_:IllegalArgumentException) {}
 }

 @Test fun noiseRegionMuteIsIndependentOfRemovalAndDisabledOrZeroMixIsNeutral() {
  val (input,dir)=fixture();val before=samples(input)
  val muted=SpectralNoise.Region(400,600,0,true,true)
  fun render(name:String,p:SpectralNoise.Parameters):FloatArray {val f=File(dir,name);SpectralNoise.render(input,f,p);return samples(f)}
  val out=render("mute-region.wav",SpectralNoise.Parameters(subtraction=0.0,regions=listOf(muted)))
  fun magnitude(a:FloatArray,f:Int):Double {var re=0.0;var im=0.0;for(i in 10000 until 15000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  assertTrue(magnitude(out,500)<magnitude(before,500)*.01)
  assertTrue(magnitude(out,2000)>magnitude(before,2000)*.99)
  assertArrayEquals(before,render("disabled.wav",SpectralNoise.Parameters(subtraction=0.0,regions=listOf(muted.copy(enabled=false)))),1e-6f)
  assertArrayEquals(before,render("dry.wav",SpectralNoise.Parameters(mix=0,regions=listOf(muted))),1e-6f)
  assertArrayEquals(out,render("overlap-mute.wav",SpectralNoise.Parameters(subtraction=0.0,regions=listOf(muted,muted.copy(amount=100)))),0f)
 }
 @Test fun soloIsSeparateOriginalBandAuditionAndCannotAlterNormalRender() {
  val (input,dir)=fixture();val output=File(dir,"solo.wav");val region=SpectralNoise.Region(1900,2100,0,false,true)
  SpectralNoise.renderRegionAudition(input,output,region)
  assertEquals(WavIO.read(input),WavIO.read(output))
  val a=samples(output)
  fun magnitude(f:Int):Double {var re=0.0;var im=0.0;for(i in 10000 until 15000) {re+=a[i]*cos(2*PI*f*i/16000);im+=a[i]*sin(2*PI*f*i/16000)};return hypot(re,im)}
  assertTrue(magnitude(500)<magnitude(2000)*.01)
  val normal=File(dir,"normal.wav");SpectralNoise.render(input,normal,SpectralNoise.Parameters(subtraction=0.0))
  assertArrayEquals(samples(input),samples(normal),1e-6f)
  val cancelled=File(dir,"solo-cancel.wav")
  try {SpectralNoise.renderRegionAudition(input,cancelled,region) {true};fail()} catch(_:java.util.concurrent.CancellationException) {}
  assertFalse(cancelled.exists())
 }
}
