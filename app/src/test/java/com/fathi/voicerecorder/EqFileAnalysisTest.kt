package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class EqFileAnalysisTest {
 @Test fun toneDetectionDoesNotMoveOrMutateBandsAndHandlesAntiphaseStereo() {
  val root=Files.createTempDirectory("eq-analysis").toFile();val input=File(root,"tone.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {i ->val x=(.5*kotlin.math.sin(2*Math.PI*1000*i/16000)).toFloat();for(v in listOf(x,-x)) {val b=v.toBits();repeat(4) {out.write(b ushr(it*8))}}};WavIO.header(out,16000*8L,16000,2,32)}
  val bands=listOf(EqBand(1,100f),EqBand(2,1000f),EqBand(3,6000f));val before=bands.map {it.copy()};val bytes=input.readBytes()
  val report=EqFileAnalysis.analyze(input,bands,-40.0)
  assertTrue(report.bands.first {it.id==2}.detected);assertFalse(report.bands.first {it.id==1}.detected)
  assertEquals(before,bands);assertArrayEquals(bytes,input.readBytes())
 }
}
