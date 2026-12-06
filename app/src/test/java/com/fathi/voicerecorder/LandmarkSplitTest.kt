package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import com.fathi.voicerecorder.WaveformLandmarkList as L
class LandmarkSplitTest {
 private fun file(samples:List<Pair<Float,Float>>):File{val f=File(Files.createTempDirectory("split").toFile(),"in.wav");RandomAccessFile(f,"rw").use{r->r.write(ByteArray(44));val b=ByteBuffer.allocate(samples.size*8).order(ByteOrder.LITTLE_ENDIAN);samples.forEach{b.putFloat(it.first);b.putFloat(it.second)};r.write(b.array());WavIO.header(r,samples.size*8L,8000,2,32)};return f}
 private val sig=List(16000){if(it in 4000..5999 || it in 10000..11999)0f to 0f else (it/16000f) to .5f}
 private val settings=L.Settings(types=setOf(L.Type.SILENCE))
 @Test fun segmentsAreSoundBetweenSilences(){val i=L.scan(file(sig),settings);assertEquals(listOf(0L to 4000L,6000L to 10000L,12000L to 16000L),LandmarkSplit.segments(i).map{it.startFrame to it.endFrame})}
 @Test fun splitWritesNumberedSeparateFilesWithExactAudioAndLeavesSource(){val f=file(sig);val before=f.readBytes();val i=L.scan(f,settings);val out=File(f.parentFile,"out");val r=LandmarkSplit.split(f,i,out,"take")
  assertEquals(listOf("take-001.wav","take-002.wav","take-003.wav"),r.map{it.name});assertArrayEquals(before,f.readBytes())
  val a=WavIO.read(r[1]);assertEquals(8000,a.sampleRate);assertEquals(2,a.channels);assertEquals(4000L*8,a.dataSize)
  val got=r[1].readBytes().copyOfRange(a.dataOffset.toInt(),a.dataOffset.toInt()+a.dataSize.toInt());val want=before.copyOfRange(44+6000*8,44+10000*8);assertArrayEquals(want,got);assertTrue(out.listFiles()!!.none{it.name.endsWith(".part")})}
 @Test fun existingNameRefusesAndWritesNothing(){val f=file(sig);val i=L.scan(f,settings);val out=File(f.parentFile,"out2").also{it.mkdirs()};File(out,"take-002.wav").writeText("keep")
  try{LandmarkSplit.split(f,i,out,"take");fail()}catch(_:IllegalStateException){};assertEquals(listOf("take-002.wav"),out.list()!!.toList());assertEquals("keep",File(out,"take-002.wav").readText())}
 @Test fun noSilenceOrBadNameOrMismatchRefused(){val f=file(List(8000){.5f to .5f});val i=L.scan(f,settings);try{LandmarkSplit.split(f,i,File(f.parentFile,"o"),"x");fail()}catch(_:IllegalStateException){}
  val g=file(sig);val gi=L.scan(g,settings);try{LandmarkSplit.split(g,gi,File(g.parentFile,"o"),"a/b");fail()}catch(_:IllegalArgumentException){};try{LandmarkSplit.split(f,gi,File(f.parentFile,"o"),"x");fail()}catch(_:IllegalArgumentException){}}
 @Test fun cancelCleansEverything(){val f=file(sig);val i=L.scan(f,settings);val out=File(f.parentFile,"o3");try{LandmarkSplit.split(f,i,out,"t"){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertTrue(!out.exists() || out.list()!!.isEmpty())}
}
