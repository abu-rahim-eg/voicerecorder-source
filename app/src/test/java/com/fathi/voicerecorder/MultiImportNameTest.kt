package com.fathi.voicerecorder
import com.fathi.voicerecorder.ui.safeName
import org.junit.Assert.*
import org.junit.Test

/** A batch of mixed formats keeps each name and each format; anything the library cannot hold is refused with words. */
class MultiImportNameTest {
 @Test fun everyFormatTheLibraryHoldsKeepsItsOwnName(){
  assertEquals("take 1.wav",safeName("take 1.wav",0))
  assertEquals("voice.mp3",safeName("voice.mp3",1))
  assertEquals("room.flac",safeName("room.flac",2))
  assertEquals("memo.m4a",safeName("memo.m4a",3))
  assertEquals("old.amr",safeName("old.amr",4))
  assertTrue(AudioImport.accepts("UPPER.WAV"))
  assertTrue(AudioImport.accepts("x.opus"))
 }
 @Test fun aPathFromTheProviderIsReducedToTheFileName(){
  assertEquals("song.ogg",safeName("/storage/emulated/0/Download/song.ogg",0))
 }
 @Test fun aFormatTheLibraryCannotHoldIsRefusedWithTheReason(){
  try{safeName("movie.mp4",0);fail()}catch(e:IllegalArgumentException){
   assertTrue(e.message!!,e.message!!.contains("FLAC"))
  }
 }
 @Test fun aFileWithNoReadableNameIsRefusedRatherThanGuessed(){
  try{safeName("",3);fail()}catch(e:IllegalArgumentException){
   assertTrue(e.message!!,e.message!!.contains("name could not be read"))
  }
 }
}
