package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class RecordingLibraryFilesTest {
 @Test fun emptyReadableDirectoryIsEmpty(){val root=Files.createTempDirectory("library-empty").toFile();try{assertTrue(RecordingLibraryFiles.list(root).isEmpty())}finally{root.deleteRecursively()}}
 @Test fun unavailableListingIsNotReportedAsEmpty(){val root=Files.createTempDirectory("library-unavailable").toFile();try{try{RecordingLibraryFiles.list(root){null};fail()}catch(_:IOException){}}finally{root.deleteRecursively()}}
 @Test fun missingFolderIsNotReportedAsEmpty(){val root=Files.createTempDirectory("library-missing").toFile();try{var read=false;try{RecordingLibraryFiles.list(File(root,"missing")){read=true;emptyArray()};fail()}catch(_:IOException){};assertFalse(read)}finally{root.deleteRecursively()}}
 @Test fun reservedTempsAndDirectoriesStayHiddenButUnicodeAndUppercaseRemain(){
  val root=Files.createTempDirectory("library-filter").toFile()
  try{
   for(name in listOf("record.WAV","\u062a\u0633\u062c\u064a\u0644.mp3","temp_capture.wav","note.txt"))File(root,name).writeText("keep")
   File(root,"folder.wav").mkdir()
   val files=RecordingLibraryFiles.list(root)
   assertEquals(setOf("record.WAV","\u062a\u0633\u062c\u064a\u0644.mp3"),files.map{it.name}.toSet())
   assertTrue(root.list()!!.contains("temp_capture.wav"))
  }finally{root.deleteRecursively()}
 }
}
