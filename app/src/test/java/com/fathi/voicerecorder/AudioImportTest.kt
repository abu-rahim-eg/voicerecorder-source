package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
class AudioImportTest {
 private fun root()=Files.createTempDirectory("audio-import").toFile()
 @Test fun copiesBytesWithoutChangingSource() {
  val dir=root();val source=File(root(),"source.mp3").apply { writeBytes(byteArrayOf(1,2,3)) }
  val out=AudioImport.copy(dir,"arbitrary name.MP3",AudioImport.Choice.NEW) { source.inputStream() }
  assertArrayEquals(source.readBytes(),out.readBytes());assertTrue(source.exists())
 }
 @Test fun noSilentOverwriteAndNumberedKeepsOlderFiles() {
  val dir=root();File(dir,"clip.wav").writeText("older");File(dir,"clip (1).wav").writeText("one")
  try { AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NEW) { "new".byteInputStream() };fail() } catch(_: IllegalArgumentException) {}
  val out=AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NUMBERED) { "new".byteInputStream() }
  assertEquals("clip (2).wav",out.name);assertEquals("older",File(dir,"clip.wav").readText())
 }
 @Test fun replacementRequiresExactExistingIdentity() {
  val dir=root();val old=File(dir,"clip.wav").apply { writeText("older") };val id=DraftJournal.identity(old)
  old.writeText("changed")
  try { AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,id) { "new".byteInputStream() };fail() } catch(_: IllegalArgumentException) {}
  assertEquals("changed",old.readText())
  AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,DraftJournal.identity(old)) { "new".byteInputStream() }
  assertEquals("new",old.readText())
 }
 @Test fun failedReadAndCancellationRetainDestination() {
  val dir=root();val old=File(dir,"clip.wav").apply { writeText("older") }
  try { AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,DraftJournal.identity(old)) { error("read failure") };fail() } catch(_: IllegalStateException) {}
  try { AudioImport.copy(dir,"other.wav",AudioImport.Choice.NEW,cancelled={true}) { "new".byteInputStream() };fail() } catch(_: CancellationException) {}
  assertEquals("older",old.readText());assertEquals(listOf("clip.wav"),dir.listFiles()!!.map { it.name })
 }
 @Test fun rejectsHiddenReservedUnsupportedAndPathNames() {
  val dir=root();for(name in listOf("temp_x.wav","../x.wav","x.aiff","x/clip.wav","")) {
   try { AudioImport.target(dir,name);fail(name) } catch(_: IllegalArgumentException) {}
  }
 }
 @Test fun identicalImportCannotHideDestinationMutationDuringRead() {
  val dir=root();val old=File(dir,"clip.wav").apply {writeText("older")};val expected=DraftJournal.identity(old)
  try {AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,expected) {
   old.writeText("changed independently");"older".byteInputStream()
  };fail()}catch(e:IllegalStateException){assertTrue(e.message!!.contains("changed"))}
  assertEquals("changed independently",old.readText());assertEquals(listOf("clip.wav"),dir.list()!!.toList())
 }
 @Test fun identicalImportStillIsNoOpWhenDestinationUnchanged() {
  val dir=root();val old=File(dir,"clip.wav").apply {writeText("older")};val expected=DraftJournal.identity(old)
  val out=AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,expected) {"older".byteInputStream()}
  assertEquals(old,out);assertEquals(expected,DraftJournal.identity(old));assertEquals(listOf("clip.wav"),dir.list()!!.toList())
 }
 @Test fun preCancellationDoesNotOpenSourceOrStageOutput() {
  val dir=root();var opened=false
  try{AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NEW,cancelled={true}){opened=true;"audio".byteInputStream()};fail()}catch(_:CancellationException){}
  assertFalse(opened);assertTrue(dir.listFiles()!!.isEmpty())
 }
 @Test fun sourceCloseFailurePreventsPublicationAndCleansStage() {
  val dir=root();var closed=false
  val source=object:java.io.ByteArrayInputStream("audio".toByteArray()){
   override fun close(){closed=true;throw java.io.IOException("source close failed")}
  }
  try{AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NEW){source};fail()}catch(_:java.io.IOException){}
  assertTrue(closed);assertTrue(dir.listFiles()!!.isEmpty())
 }
 @Test fun cancellationAfterReadRetainsExistingDestinationAndClosesSource() {
  val dir=root();val old=File(dir,"clip.wav").apply{writeText("existing")};val expected=DraftJournal.identity(old)
  var read=false;var closed=false
  val source=object:java.io.ByteArrayInputStream("replacement".toByteArray()){
   override fun read(b:ByteArray,off:Int,len:Int):Int{read=true;return super.read(b,off,len)}
   override fun close(){closed=true;super.close()}
  }
  try{AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,expected,cancelled={read}){source};fail()}catch(_:CancellationException){}
  assertTrue(closed);assertEquals("existing",old.readText());assertEquals(listOf("clip.wav"),dir.list()!!.toList())
 }
 @Test fun lateNewCollisionIsNotOverwritten() {
  val dir=root()
  try{AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NEW){File(dir,"clip.wav").writeText("created concurrently");"incoming".byteInputStream()};fail()}catch(_:java.nio.file.FileAlreadyExistsException){}
  assertEquals("created concurrently",File(dir,"clip.wav").readText());assertEquals(listOf("clip.wav"),dir.list()!!.toList())
 }
 @Test fun changedReplacementDuringCopyIsPreserved() {
  val dir=root();val old=File(dir,"clip.wav").apply{writeText("old")};val expected=DraftJournal.identity(old)
  try{AudioImport.copy(dir,"clip.wav",AudioImport.Choice.REPLACE,expected){old.writeText("changed independently");"different incoming".byteInputStream()};fail()}catch(_:IllegalStateException){}
  assertEquals("changed independently",old.readText());assertEquals(listOf("clip.wav"),dir.list()!!.toList())
 }
 @Test fun zeroProgressInputStillCopiesExactBytes() {
  val dir=root();val data=byteArrayOf(0,1,-1,127,-128)
  val source=object:java.io.ByteArrayInputStream(data){override fun read(b:ByteArray,off:Int,len:Int)=0}
  val out=AudioImport.copy(dir,"clip.wav",AudioImport.Choice.NEW){source}
  assertArrayEquals(data,out.readBytes())
 }
 @Test fun unicodeFilenameAndNumberedCollisionPreserveNames() {
  val dir=root();val name="\u062a\u0633\u062c\u064a\u0644.wav"
  File(dir,name).writeText("original")
  val out=AudioImport.copy(dir,name,AudioImport.Choice.NUMBERED){"new".byteInputStream()}
  assertEquals(name.removeSuffix(".wav")+" (1).wav",out.name);assertEquals("original",File(dir,name).readText())
 }
 @Test fun aacAndOpusAliasesImportExactBytesAndRemainInLibrary(){
  val dir=root();try{for(ext in listOf("aac","opus")){val data=byteArrayOf(0,1,-1,42);val f=AudioImport.copy(dir,"name.$ext",AudioImport.Choice.NEW){data.inputStream()};assertArrayEquals(data,f.readBytes())};assertEquals(setOf("aac","opus"),RecordingLibraryFiles.list(dir).map{it.extension}.toSet())}finally{dir.deleteRecursively()}
 }
}
