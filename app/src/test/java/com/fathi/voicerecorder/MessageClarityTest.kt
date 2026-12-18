package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/** A refusal he can act on: it names the file, or the number, or what to change. Never a bare "not valid". */
class MessageClarityTest {
 @Test fun aFileRepeatedInABatchIsNamed(){
  val file=Files.createTempFile("batch",".wav").toFile()
  try{AudioBatch.freeze(listOf(file,file));fail()}catch(e:IllegalArgumentException){
   assertTrue(e.message!!,e.message!!.contains(file.name))
  }
 }
 @Test fun anImpossibleClipLengthGivesTheNumbers(){
  try{ClipEdges(length=0,rate=48000);fail()}catch(e:IllegalArgumentException){
   assertTrue(e.message!!,e.message!!.contains("length 0")&&e.message!!.contains("48000"))
  }
 }
 @Test fun aKeptPartEndingAfterTheClipSaysHowLongTheClipIs(){
  try{ClipEdges(length=48000,rate=48000,end=48001);fail()}catch(e:IllegalArgumentException){
   assertTrue(e.message!!,e.message!!.contains("which is 1 second long"))
  }
 }
}
