package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecordingDeleteTest {
 @Test fun unchangedConfirmedFileCanBeRemoved(){val root=Files.createTempDirectory("recording-delete").toFile();try{val f=File(root,"audio.wav").apply{writeText("audio")};assertTrue(RecordingDelete.remove(f,f.length(),f.lastModified()));assertFalse(f.exists())}finally{root.deleteRecursively()}}
 @Test fun staleSizeOrTimestampRefusesDeletion(){
  val root=Files.createTempDirectory("recording-delete-stale").toFile()
  try{val f=File(root,"audio.wav").apply{writeText("audio")};val size=f.length();val time=f.lastModified();f.appendText("changed");try{RecordingDelete.remove(f,size,time);fail()}catch(_:IllegalStateException){};assertEquals("audiochanged",f.readText());try{RecordingDelete.remove(f,f.length(),time-1);fail()}catch(_:IllegalStateException){};assertTrue(f.exists())}finally{root.deleteRecursively()}
 }
 @Test fun replacementDirectoryAndSymlinkAreNeverDeleted(){
  val root=Files.createTempDirectory("recording-delete-shape").toFile()
  try{
   val dir=File(root,"audio.wav").apply{mkdir()};try{RecordingDelete.remove(dir,0,dir.lastModified());fail()}catch(_:IllegalStateException){};assertTrue(dir.isDirectory)
   val target=File(root,"original.wav").apply{writeText("keep")};val link=File(root,"linked.wav");Files.createSymbolicLink(link.toPath(),target.toPath())
   try{RecordingDelete.remove(link,target.length(),target.lastModified());fail()}catch(_:IllegalStateException){};assertTrue(Files.isSymbolicLink(link.toPath()));assertEquals("keep",target.readText())
  }finally{root.deleteRecursively()}
 }
}
