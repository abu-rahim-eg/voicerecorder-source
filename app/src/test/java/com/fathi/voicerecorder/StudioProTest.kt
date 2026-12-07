package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The Studio Pro root must never move or delete anything, and must say why it fell back. */
class StudioProTest {
 @Test fun aWritableFolderIsUsableAndLeavesNoTestFile(){
  val dir=Files.createTempDirectory("studio-pro").toFile()
  assertNull(StudioPro.whyUnusable(dir))
  assertTrue(dir.listFiles()!!.none{it.name==".studio_pro_write_check"})
 }
 @Test fun aPathThatCannotBeAFolderSaysWhy(){
  val file=Files.createTempFile("studio-pro-blocker",".bin").toFile()
  val impossible=File(file,"Recordings")
  assertNotNull(StudioPro.whyUnusable(impossible))
  assertFalse(impossible.isDirectory)
 }
 @Test fun theRootNameIsEnglish(){
  assertEquals("Studio Pro",StudioPro.ROOT)
 }
}
