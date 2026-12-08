package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** A refused rename says which thing is wrong, so he knows what to change. */
class RecordingRenameReasonTest {
 private fun dir():File=Files.createTempDirectory("rename-reason").toFile()
 @Test fun aNameThatIsNotAllowedSaysSo(){
  val d=dir(); val f=File(d,"take.wav").apply{writeBytes(ByteArray(4))}
  assertTrue(RecordingNames.renameProblem(f,"")!!.contains("not allowed"))
  assertTrue(RecordingNames.renameProblem(f,"..")!!.contains("not allowed"))
  assertTrue(RecordingNames.renameProblem(f,"temp_copy")!!.contains("not allowed"))
  assertTrue(RecordingNames.renameProblem(f,"a/b")!!.contains("not allowed"))
 }
 @Test fun aNameAlreadyUsedSaysThatInstead(){
  val d=dir(); val f=File(d,"take.wav").apply{writeBytes(ByteArray(4))}
  File(d,"other.wav").writeBytes(ByteArray(4))
  assertTrue(RecordingNames.renameProblem(f,"other")!!.contains("already used"))
 }
 @Test fun aFreeNameHasNoProblem(){
  val d=dir(); val f=File(d,"take.wav").apply{writeBytes(ByteArray(4))}
  assertNull(RecordingNames.renameProblem(f,"new name"))
  assertNull(RecordingNames.renameProblem(f,"take"))
 }
}
