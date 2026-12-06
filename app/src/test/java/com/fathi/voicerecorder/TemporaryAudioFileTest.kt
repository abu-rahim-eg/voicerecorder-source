package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
class TemporaryAudioFileTest {
 @Test fun acquisitionFailureCannotLeakStageOrDeleteOtherFiles() {
  val root=Files.createTempDirectory("export-acquire").toFile();val other=File(root,"saved.flac").apply{writeText("existing")}
  val failure=java.io.IOException("Codec acquisition failed");var stage:File?=null
  try {TemporaryAudioFile.withFile(".flac_export_",".tmp",root) {stage=it;throw failure};fail()} catch(e:java.io.IOException){assertSame(failure,e)}
  assertNotNull(stage);assertFalse(stage!!.exists());assertEquals("existing",other.readText());assertEquals(1,root.list()!!.size)
 }
 @Test fun resourceReleaseFailureStillRemovesStageAndSuccessfulMoveKeepsOutput() {
  val root=Files.createTempDirectory("export-release").toFile();val failure=java.io.IOException("Codec release failed")
  try {TemporaryAudioFile.withFile(".flac_export_",".tmp",root) {it.writeText("partial");try {Unit} finally {throw failure}};fail()} catch(e:java.io.IOException){assertSame(failure,e)}
  assertEquals(0,root.list()!!.size)
  val out=File(root,"saved.flac")
  val result=TemporaryAudioFile.withFile(".flac_export_",".tmp",root) {it.writeText("complete");Files.move(it.toPath(),out.toPath());42}
  assertEquals(42,result);assertEquals("complete",out.readText());assertEquals(1,root.list()!!.size)
 }
}
