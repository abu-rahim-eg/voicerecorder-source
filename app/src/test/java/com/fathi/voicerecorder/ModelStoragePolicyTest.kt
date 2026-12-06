package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
class ModelStoragePolicyTest {
 @Test fun eachInstalledArtifactHasExactlyOneAuthoritativePlacement() {
  val all=ModelStoragePolicy.installed
  assertEquals(3,all.size);assertEquals(all.size,all.map{it.name}.distinct().size)
  assertEquals(setOf("silero_vad.onnx","gtcrn_simple.onnx"),all.filter{it.location==ModelStoragePolicy.Location.BUNDLED}.map{it.name}.toSet())
  assertEquals(listOf(RoomModel.NAME),all.filter{it.location==ModelStoragePolicy.Location.REUSABLE}.map{it.name})
  assertFalse(listOf(File("src/main/assets"),File("app/src/main/assets")).first{it.isDirectory}.resolve(RoomModel.NAME).exists())
 }
 @Test fun bundledReadNeverOpensReusableDuplicateAndVerifiesExactPin() {
  val root=listOf(File("src/main/assets"),File("app/src/main/assets")).first{it.isDirectory};val pin=InstalledModelCatalog.gtcrn
  val bytes=ModelStoragePolicy.read(ModelStoragePolicy.bundled(pin.asset,pin.bytes,pin.sha),{File(root,it).inputStream()},{fail("No duplicate fallback");throw AssertionError()})
  assertEquals(pin.bytes,bytes.size)
 }
 @Test fun authoritativeFailureDoesNotFallBackAndOverridesAreRejectedBeforeAccess() {
  val pin=InstalledModelCatalog.gtcrn;var other=0;val failure=FileNotFoundException("Missing authoritative asset")
  try{ModelStoragePolicy.read(ModelStoragePolicy.bundled(pin.asset,pin.bytes,pin.sha),{throw failure},{other++;ByteArrayInputStream(ByteArray(0))});fail()}catch(e:FileNotFoundException){assertSame(failure,e)}
  assertEquals(0,other)
  try{ModelStoragePolicy.read(ModelStoragePolicy.bundled(pin.asset,pin.bytes,pin.sha).copy(location=ModelStoragePolicy.Location.REUSABLE),{fail();throw AssertionError()},{fail();throw AssertionError()});fail()}catch(_:IllegalArgumentException){}
  try{ModelStoragePolicy.bundled(pin.asset,pin.bytes,"a".repeat(64));fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun missingReusableModelCannotOpenBundledRecovery() {
  var bundled=0
  try{ModelStoragePolicy.read(ModelStoragePolicy.room,{bundled++;ByteArrayInputStream(ByteArray(0))},{throw FileNotFoundException()});fail()}catch(_:FileNotFoundException){}
  assertEquals(0,bundled)
 }
}
