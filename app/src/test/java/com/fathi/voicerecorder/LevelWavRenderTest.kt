package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class LevelWavRenderTest {
 private fun fixture(): Pair<File,File> {
  val dir=Files.createTempDirectory("level").toFile();val f=File(dir,"source.wav")
  RandomAccessFile(f,"rw").use { o ->o.write(ByteArray(44));for(x in listOf(.25f,-.125f,.1f,-.05f)) { val b=x.toBits();repeat(4) { o.write(b ushr(it*8)) } };WavIO.header(o,16,16000,2,32) };return f to dir
 }
 @Test fun gainPreservesSourceFormatLengthAndOverrange() {
  val (f,d)=fixture();val before=f.readBytes();val out=File(d,"out.wav");LevelWavRender.render(f,out,LevelWavRender.factor(20.0))
  assertEquals(2.5,WavAnalysis.measure(out).channels[0].samplePeak,1e-7);assertEquals(WavIO.read(f),WavIO.read(out));assertArrayEquals(before,f.readBytes())
 }
 @Test fun peakMatchingRestoresGlobalPeakAfterGain() {
  val (f,d)=fixture();val before=f.readBytes()
  EnhancementDraft(f,d).use { draft ->draft.renderGain(6.0);val factor=draft.renderPeakMatch();assertEquals(1/LevelWavRender.factor(6.0),factor,1e-7);assertEquals(.25,WavAnalysis.measure(draft.latest()).channels.maxOf { it.samplePeak },1e-7) }
  assertArrayEquals(before,f.readBytes())
 }
 @Test fun silenceAndInvalidGainAreExplicit() {
  assertEquals(1.0,LevelWavRender.matchFactor(0.0,0.0),0.0);assertEquals(0.0,LevelWavRender.matchFactor(0.0,.5),0.0)
  try { LevelWavRender.matchFactor(.5,0.0);fail() } catch(_: IllegalArgumentException) {}
  for(value in listOf(Double.NaN,Double.POSITIVE_INFINITY,10000.0,-10000.0)) { try { LevelWavRender.factor(value);fail() } catch(_: IllegalArgumentException) {} }
 }
 @Test fun cancelledOrOccupiedOutputIsNotPublishedOver() {
  val (f,d)=fixture();val out=File(d,"out.wav")
  try { LevelWavRender.render(f,out,2.0) { true };fail() } catch(_: java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());out.writeText("older")
  try { LevelWavRender.render(f,out,2.0);fail() } catch(_:IllegalArgumentException) {}
  assertEquals("older",out.readText())
 }
 @Test fun destinationAppearingDuringGainIsNotTruncatedOrDeleted() {
  val(f,d)=fixture();val before=f.readBytes();val out=File(d,"out.wav");var created=false
  try {LevelWavRender.render(f,out,2.0) {
   if(!created&&d.list()!!.any {it.startsWith(".level_render_")}) {out.writeText("external destination");created=true};false
  };fail()} catch(_:java.nio.file.FileAlreadyExistsException) {}
  assertTrue(created);assertEquals("external destination",out.readText());assertArrayEquals(before,f.readBytes())
  assertFalse(d.list()!!.any {it.startsWith(".level_render_")})
 }
}
