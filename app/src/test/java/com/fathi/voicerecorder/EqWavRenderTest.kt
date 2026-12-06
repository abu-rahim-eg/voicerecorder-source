package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class EqWavRenderTest {
 private fun source(root: File,bits: Int=32,channels: Int=2,count: Int=5001): File {
  val f=File(root,"source")
  RandomAccessFile(f,"rw").use { out -> out.write(ByteArray(44));repeat(count) { repeat(channels) { c ->
   val v=if(c==0) .25f else -.5f
   if(bits==32) { val b=v.toBits();repeat(4) { out.write(b ushr (it*8)) } } else { val b=(v*32768).toInt();out.write(b);out.write(b ushr 8) }
  } };WavIO.header(out,count*channels*(bits/8).toLong(),44100,channels,bits) };return f
 }
 @Test fun neutralRetainsEverySampleAndChannelAcrossBlocks() {
  val root=Files.createTempDirectory("eq-export").toFile();val a=source(root);val before=a.readBytes();val out=File(root,"out")
  val result=EqWavRender.render(a,out,EqSnapshot.capture(EqEngine()))
  assertEquals(5001L,result.frames);assertEquals(.5f,result.samplePeak,0f)
  AlignedPreviewPcm(a,out).use { pair -> assertTrue(pair.read(0,5001,AlignedPreviewPcm.Side.REMOVED,100).all { it==0f }) };assertArrayEquals(before,a.readBytes())
 }
 @Test fun fixedGainIsUnclippedAndPeakIsMeasured() {
  val root=Files.createTempDirectory("eq-gain").toFile();val a=source(root,16);val out=File(root,"out");val engine=EqEngine();engine.outputGainDb=12f
  val result=EqWavRender.render(a,out,EqSnapshot.capture(engine));assertTrue(result.samplePeak>1.9f)
  AlignedPreviewPcm(a,out).use { pair -> val v=pair.read(0,1,AlignedPreviewPcm.Side.PROCESSED,100);assertEquals(.99527f,v[0],.0001f);assertEquals(-1.99054f,v[1],.0001f) }
 }
 @Test fun bypassIgnoresOutputGainWithoutChangingSavedSettings() {
  val root=Files.createTempDirectory("eq-bypass").toFile();val a=source(root);val out=File(root,"out");val engine=EqEngine();engine.outputGainDb=24f;engine.bypass=true
  val snap=EqSnapshot.capture(engine);val result=EqWavRender.render(a,out,snap);assertEquals(.5f,result.samplePeak,0f);assertEquals(24f,snap.outputGainDb,0f)
 }
 @Test fun cancelledExportAndOccupiedPathPreserveSource() {
  val root=Files.createTempDirectory("eq-cancel").toFile();val a=source(root);val before=a.readBytes();val out=File(root,"out");var checks=0
  try { EqWavRender.render(a,out,EqSnapshot.capture(EqEngine()),cancelled={ ++checks>=5 });fail() } catch(_: java.util.concurrent.CancellationException) {}
  assertFalse(out.exists());assertArrayEquals(before,a.readBytes());out.writeText("keep")
  try { EqWavRender.render(a,out,EqSnapshot.capture(EqEngine()));fail() } catch(_: IllegalArgumentException) {}
  assertEquals("keep",out.readText())
 }
 @Test fun sourceMutationAfterSnapshotRefusesPublicationAndCleansStage(){
  val root=Files.createTempDirectory("eq-source-change").toFile()
  try{
   val input=source(root);val output=File(root,"out.wav");var changed=false
   try{EqWavRender.render(input,output,EqSnapshot.capture(EqEngine()),cancelled={
    if(!changed && root.listFiles()!!.any{it.name.startsWith(".eq_render_")}){
     RandomAccessFile(input,"rw").use{it.seek(44);it.write(1)};changed=true
    }
    false
   });fail()}catch(_:IllegalStateException){}
   assertTrue(changed);assertFalse(output.exists());assertEquals(listOf("source"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }

}
