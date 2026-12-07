package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.io.File
import java.security.MessageDigest
class PersistentModelStoreTest {
 private val data=byteArrayOf(1,2,3,4)
 private val hash=MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
 @Test fun startupInspectionDetectsMissingValidAndTamperedWithoutWriting() {
  val root=Files.createTempDirectory("model-open").resolve("recorder").toFile()
  val store=PersistentModelStore(root)
  assertEquals(PersistentModelStore.Status.MISSING,store.inspect("test.onnx",4,hash));assertFalse(root.exists())
  store.load("test.onnx",4,hash,{data.inputStream()})
  assertEquals(PersistentModelStore.Status.VERIFIED,store.inspect("test.onnx",4,hash))
  val file=File(root,"models/test.onnx");file.writeText("bad")
  assertEquals(PersistentModelStore.Status.INVALID,store.inspect("test.onnx",4,hash));assertEquals("bad",file.readText())
 }
 @Test fun seedOnceThenReuseAcrossStoreInstances() {
  val root=Files.createTempDirectory("models").resolve("recorder").toFile();var seeds=0
  repeat(2) { assertArrayEquals(data,PersistentModelStore(root).load("test.onnx",4,hash,{ seeds++;data.inputStream() })) }
  assertEquals(1,seeds);assertTrue(File(root,"tools").isDirectory)
 }
 @Test fun corruptExistingModelIsPreservedAndNotSilentlyReplaced() {
  val root=Files.createTempDirectory("models").toFile();val folder=File(root,"models").apply { mkdir() };val file=File(folder,"test.onnx").apply { writeText("older") }
  try { PersistentModelStore(root).load("test.onnx",4,hash,{ fail("must not seed over existing");data.inputStream() });fail() } catch(_:IllegalStateException) {}
  assertEquals("older",file.readText())
 }
 @Test fun badSeedAndCancelledSeedNeverPublishOrLeavePartFile() {
  val root=Files.createTempDirectory("models").toFile();val store=PersistentModelStore(root)
  try { store.load("test.onnx",4,hash,{ byteArrayOf(9).inputStream() });fail() } catch(_:IllegalStateException) {}
  assertFalse(File(root,"models/test.onnx").exists())
  try { store.load("test.onnx",4,hash,{ data.inputStream() },{true});fail() } catch(_:java.util.concurrent.CancellationException) {}
  assertTrue(File(root,"models").listFiles()!!.isEmpty())
 }
 @Test fun symlinkFolderCannotRedirectModelWrites() {
  val root=Files.createTempDirectory("models").toFile();val outside=Files.createTempDirectory("outside")
  Files.createSymbolicLink(File(root,"models").toPath(),outside)
  try { PersistentModelStore(root).load("test.onnx",4,hash,{ data.inputStream() });fail() } catch(_:IllegalStateException) {}
  assertEquals(0,outside.toFile().listFiles()!!.size)
 }
 @Test fun aModelFromTheEarlierArabicFolderIsStillReadAndNoFolderIsCreatedForIt() {
  val root=Files.createTempDirectory("models-legacy").toFile()
  val legacy=File(root,"النمازج").apply { mkdir() }
  val file=File(legacy,"test.onnx").apply { writeBytes(data) }
  val store=PersistentModelStore(root)
  assertEquals(PersistentModelStore.Status.VERIFIED,store.inspect("test.onnx",4,hash))
  assertArrayEquals(data,store.load("test.onnx",4,hash,{ fail("the earlier copy must be reused");data.inputStream() }))
  assertArrayEquals(data,file.readBytes())
  assertFalse(File(root,"models").exists())
 }
 @Test fun invalidMetadataAndPriorCancellationDoNotCreateDirectoriesOrOpenSeed() {
  val root=Files.createTempDirectory("model-preflight").resolve("not-created").toFile()
  val store=PersistentModelStore(root);var opens=0
  for(pair in listOf(0 to hash,67_108_865 to hash,4 to "invalid")) {
   try {store.load("test.onnx",pair.first,pair.second,{opens++;data.inputStream()});fail()}catch(_:IllegalArgumentException){}
   try {store.inspect("test.onnx",pair.first,pair.second);fail()}catch(_:IllegalArgumentException){}
   assertFalse(root.exists())
  }
  try {store.load("test.onnx",4,hash,{opens++;data.inputStream()},{true});fail()}catch(_:java.util.concurrent.CancellationException){}
  try {store.inspect("test.onnx",4,hash,{true});fail()}catch(_:java.util.concurrent.CancellationException){}
  assertEquals(0,opens);assertFalse(root.exists())
 }

}
