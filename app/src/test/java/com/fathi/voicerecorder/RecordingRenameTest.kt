package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class RecordingRenameTest {
 private fun inRoot(block:(File)->Unit) { val root=Files.createTempDirectory("recording-rename").toFile();try{block(root)}finally{root.deleteRecursively()} }
 private fun refused(block:()->Unit) { try{block();fail("Expected refusal")}catch(_:IllegalStateException){} }
 @Test fun unchangedRecordingCanBeRenamedWithoutContentChanges()=inRoot{root->
  val f=File(root,"original.wav").apply{writeText("keep audio")}
  val result=RecordingNames.rename(f,"new name",f.length(),f.lastModified())!!
  assertEquals("new name.wav",result.name);assertEquals("keep audio",result.readText());assertFalse(f.exists())
 }
 @Test fun changedSizeAndTimestampRefuseRename()=inRoot{root->
  val f=File(root,"original.wav").apply{writeText("keep")};val size=f.length();val time=f.lastModified()
  f.appendText(" changed");refused{RecordingNames.rename(f,"new",size,time)}
  refused{RecordingNames.rename(f,"new",f.length(),time-1)}
  assertEquals("keep changed",f.readText());assertFalse(File(root,"new.wav").exists())
 }
 @Test fun directoryAndSymlinkSourcesRefuseRename()=inRoot{root->
  val dir=File(root,"dir.wav").apply{mkdir()};refused{RecordingNames.rename(dir,"new",0,dir.lastModified())}
  val target=File(root,"original.wav").apply{writeText("keep")};val link=File(root,"link.wav")
  Files.createSymbolicLink(link.toPath(),target.toPath());refused{RecordingNames.rename(link,"new",target.length(),target.lastModified())}
  assertTrue(dir.isDirectory);assertTrue(Files.isSymbolicLink(link.toPath()));assertEquals("keep",target.readText());assertFalse(File(root,"new.wav").exists())
 }
 @Test fun occupiedDestinationIsNotReplaced()=inRoot{root->
  val f=File(root,"original.wav").apply{writeText("original")};val target=File(root,"new.wav").apply{writeText("existing")}
  try{RecordingNames.rename(f,"new",f.length(),f.lastModified());fail()}catch(_:java.nio.file.FileAlreadyExistsException){}
  assertEquals("original",f.readText());assertEquals("existing",target.readText())
 }
}
